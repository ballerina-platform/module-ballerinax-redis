/*
 * Copyright (c) 2026, WSO2 LLC. (http://www.wso2.org)
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.ballerina.lib.redis.listener;

import io.ballerina.lib.redis.exceptions.RedisConnectorException;
import io.ballerina.lib.redis.observability.RedisEventObserver;
import io.ballerina.lib.redis.observability.RedisMetricsUtil;
import io.ballerina.lib.redis.observability.RedisStreamEntry;
import io.ballerina.lib.redis.observability.RedisTracingUtil;
import io.ballerina.lib.redis.utils.Constants;
import io.ballerina.runtime.api.Runtime;
import io.ballerina.runtime.api.concurrent.StrandMetadata;
import io.ballerina.runtime.api.types.ArrayType;
import io.ballerina.runtime.api.types.IntersectionType;
import io.ballerina.runtime.api.types.MethodType;
import io.ballerina.runtime.api.types.ObjectType;
import io.ballerina.runtime.api.types.Parameter;
import io.ballerina.runtime.api.types.Type;
import io.ballerina.runtime.api.types.TypeTags;
import io.ballerina.runtime.api.utils.TypeUtils;
import io.ballerina.runtime.api.values.BArray;
import io.ballerina.runtime.api.values.BError;
import io.ballerina.runtime.api.values.BObject;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

import static io.ballerina.lib.redis.utils.ConversionUtils.createBError;
import static io.ballerina.lib.redis.utils.ConversionUtils.createStreamEntryArray;

/**
 * The service attached to a listener, and how to call it.
 *
 * @since 3.6.0
 */
final class StreamService {

    private static final String ON_STREAM_ENTRIES = RedisMetricsUtil.HANDLER_ON_STREAM_ENTRIES;
    private static final String ON_ERROR = "onError";

    private final Runtime runtime;
    private final BObject service;
    private final ObjectType serviceType;
    private final boolean readonlyEntries;
    private final boolean callerParameter;
    private final boolean errorHandler;

    StreamService(Runtime runtime, BObject service) throws RedisConnectorException {
        this.runtime = runtime;
        this.service = service;
        this.serviceType = (ObjectType) TypeUtils.getReferredType(TypeUtils.getType(service));
        MethodType method = findMethod(ON_STREAM_ENTRIES);
        if (method == null) {
            throw new RedisConnectorException("The service must have the remote function 'onStreamEntries'");
        }
        Parameter[] parameters = method.getParameters();
        if (parameters.length == 0 || parameters.length > 2 || !isStreamEntryArray(parameters[0].type)
                || (parameters.length == 2 && !isNamed(parameters[1].type, Constants.CALLER))) {
            throw new RedisConnectorException("The parameters of 'onStreamEntries' must be 'redis:StreamEntry[]' and, "
                    + "optionally, 'redis:Caller'");
        }
        this.readonlyEntries = TypeUtils.getReferredType(parameters[0].type).getTag() == TypeTags.INTERSECTION_TAG;
        this.callerParameter = parameters.length == 2;
        MethodType onError = findMethod(ON_ERROR);
        if (onError != null && onError.getParameters().length != 1) {
            throw new RedisConnectorException("The parameter of 'onError' must be 'redis:Error'");
        }
        this.errorHandler = onError != null;
    }

    boolean isFor(BObject other) {
        return service == other;
    }

    /**
     * Gives entries to the service and waits for it. Throws what the service throws or returns as an error.
     */
    void onStreamEntries(StreamListener listener, String stream, List<RedisStreamEntry> entries, List<String> ids)
            throws Throwable {
        RedisEventObserver observer = listener.getObserver();
        // The entries leave the buffer here, whether or not the call below gets as far as the service
        observer.delivered(stream, listener.getGroupName(), ids);
        BArray entryArray = createStreamEntryArray(entries);
        if (readonlyEntries) {
            entryArray.freezeDirect();
        }
        Object[] arguments = callerParameter
                ? new Object[]{entryArray, StreamCaller.create(listener, stream, ids)} : new Object[]{entryArray};
        Map<String, Object> properties = RedisTracingUtil.createStrandProperties(observer, stream,
                listener.getGroupName(), entries);
        call(ON_STREAM_ENTRIES, properties, arguments);
    }

    /**
     * Tells the service about an error, or prints it when the service has no {@code onError}.
     */
    void onError(RedisEventObserver observer, String stream, Throwable error) {
        BError bError = error instanceof BError ballerinaError ? ballerinaError : createBError(error);
        if (!errorHandler) {
            bError.printStackTrace();
            return;
        }
        try {
            call(ON_ERROR, RedisTracingUtil.createStrandProperties(observer, stream, null, List.of()),
                    new Object[]{redisError(bError)});
        } catch (Throwable t) {
            (t instanceof BError failure ? failure : createBError(t)).printStackTrace();
        }
    }

    // An error the service returned or panicked with need not be a redis:Error, which is what onError takes.
    private static BError redisError(BError error) {
        return Constants.REDIS_ERROR_TYPE.equals(TypeUtils.getType(error).getName()) ? error
                : createBError(new RedisConnectorException(error.getMessage(), error));
    }

    private void call(String method, Map<String, Object> properties, Object[] arguments) throws Throwable {
        boolean isolated = serviceType.isIsolated() && serviceType.isIsolated(method);
        Object result = callOnNewThread(() ->
                runtime.callMethod(service, method, new StrandMetadata(isolated, properties), arguments));
        if (result instanceof BError error) {
            throw error;
        }
    }

    /**
     * Runs a call on a new virtual thread, waits for it and returns or throws exactly what it does. The runtime reads
     * the observer context of a call only on a thread that has none yet, so calls made one after the other on the
     * thread of the poller would lose it after the first.
     */
    static Object callOnNewThread(Callable<Object> callable) throws Throwable {
        FutureTask<Object> task = new FutureTask<>(callable);
        Thread.startVirtualThread(task);
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    return task.get();
                } catch (InterruptedException e) {
                    // The handler is not interrupted: that would abort whatever input or output it is waiting for
                    interrupted = true;
                } catch (ExecutionException e) {
                    throw e.getCause();
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private MethodType findMethod(String name) {
        for (MethodType method : serviceType.getMethods()) {
            if (name.equals(method.getName())) {
                return method;
            }
        }
        return null;
    }

    private static boolean isStreamEntryArray(Type type) {
        Type referredType = TypeUtils.getReferredType(type);
        if (referredType instanceof IntersectionType intersection) {
            return intersection.getConstituentTypes().stream().anyMatch(StreamService::isStreamEntryArray);
        }
        return referredType instanceof ArrayType array && isNamed(array.getElementType(), Constants.STREAM_ENTRY);
    }

    private static boolean isNamed(Type type, String name) {
        return name.equals(TypeUtils.getReferredType(type).getName());
    }
}

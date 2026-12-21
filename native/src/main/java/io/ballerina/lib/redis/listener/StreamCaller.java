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

import io.ballerina.lib.redis.StreamCommands;
import io.ballerina.lib.redis.connection.RedisStreamCommandExecutor;
import io.ballerina.lib.redis.observability.RedisEventObserver;
import io.ballerina.lib.redis.utils.Constants;
import io.ballerina.runtime.api.Environment;
import io.ballerina.runtime.api.creators.ValueCreator;
import io.ballerina.runtime.api.values.BArray;
import io.ballerina.runtime.api.values.BObject;

import java.util.Arrays;
import java.util.List;

import static io.ballerina.lib.redis.utils.ConversionUtils.createStringArrayFromBArray;
import static io.ballerina.lib.redis.utils.ModuleUtils.getModule;

/**
 * Native part of the Ballerina `redis:Caller`, which acknowledges the entries of one dispatch.
 *
 * @since 3.6.0
 */
public final class StreamCaller {

    private static final String NATIVE_DISPATCH = "REDIS_STREAM_DISPATCH";

    static BObject create(StreamListener listener, String stream, List<String> ids) {
        BObject caller = ValueCreator.createObjectValue(getModule(), Constants.CALLER);
        caller.addNativeData(NATIVE_DISPATCH, new Dispatch(listener.getExecutor(), stream, listener.getGroupName(),
                ids));
        caller.addNativeData(RedisEventObserver.NATIVE_DATA_KEY, listener.getObserver());
        return caller;
    }

    /**
     * Acknowledges entries of the dispatch.
     *
     * @param env    the environment of the call
     * @param caller the Ballerina caller
     * @param ids    the IDs of the entries, or nil for all of them
     * @return the number of entries acknowledged, or an error
     */
    public static Object ack(Environment env, BObject caller, Object ids) {
        Dispatch dispatch = (Dispatch) caller.getNativeData(NATIVE_DISPATCH);
        List<String> entryIds = ids == null ? dispatch.ids()
                : Arrays.asList(createStringArrayFromBArray((BArray) ids));
        return StreamCommands.acknowledge(env, caller, dispatch.executor(), dispatch.stream(), dispatch.group(),
                entryIds);
    }

    private record Dispatch(RedisStreamCommandExecutor executor, String stream, String group, List<String> ids) {
    }

    private StreamCaller() {
    }
}

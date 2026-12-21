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

package io.ballerina.lib.redis;

import io.ballerina.lib.redis.connection.RedisStreamCommandExecutor;
import io.ballerina.lib.redis.connection.RedisStreamCommandExecutor.Claimed;
import io.ballerina.lib.redis.exceptions.RedisConnectorException;
import io.ballerina.lib.redis.observability.RedisEventObserver;
import io.ballerina.lib.redis.observability.RedisStreamEntry;
import io.ballerina.lib.redis.observability.RedisTracingUtil;
import io.ballerina.runtime.api.Environment;
import io.ballerina.runtime.api.creators.ValueCreator;
import io.ballerina.runtime.api.utils.StringUtils;
import io.ballerina.runtime.api.values.BArray;
import io.ballerina.runtime.api.values.BDecimal;
import io.ballerina.runtime.api.values.BMap;
import io.ballerina.runtime.api.values.BObject;
import io.ballerina.runtime.api.values.BString;
import io.ballerina.runtime.observability.ObserverContext;
import io.lettuce.core.XAddArgs;
import io.lettuce.core.XReadArgs;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static io.ballerina.lib.redis.utils.ConversionUtils.createBError;
import static io.ballerina.lib.redis.utils.ConversionUtils.createStreamEntryArray;
import static io.ballerina.lib.redis.utils.ConversionUtils.createStringArrayFromBArray;
import static io.ballerina.lib.redis.utils.ConversionUtils.toDuration;
import static io.ballerina.lib.redis.utils.ModuleUtils.getModule;
import static io.ballerina.lib.redis.utils.RedisUtils.getConnection;

/**
 * Ballerina native util implementation for redis stream commands.
 *
 * @since 3.6.0
 */
@SuppressWarnings("unused")
public class StreamCommands {

    private static final BString ID = StringUtils.fromString("id");
    private static final BString MAX_LENGTH = StringUtils.fromString("maxLength");
    private static final BString APPROXIMATE_TRIMMING = StringUtils.fromString("approximateTrimming");
    private static final BString COUNT = StringUtils.fromString("count");
    private static final BString BLOCK_TIME = StringUtils.fromString("blockTime");
    private static final BString NO_ACK = StringUtils.fromString("noAck");
    private static final BString PENDING = StringUtils.fromString("pending");
    private static final String CLAIM_RESULT = "StreamClaimResult";

    /**
     * Add an entry to a stream.
     *
     * @param env         The environment of the call
     * @param redisClient Client from the Ballerina redis client
     * @param key         The key of the stream
     * @param fields      The fields of the entry
     * @param options     The ID of the entry and how to trim the stream
     * @return The ID of the entry
     */
    public static Object xAdd(Environment env, BObject redisClient, BString key, BMap<BString, Object> fields,
                              BMap<BString, Object> options) {
        String stream = key.getValue();
        RedisEventObserver observer = RedisEventObserver.of(redisClient);
        observer.tagRuntimeCall(env, stream);
        ObserverContext context = RedisTracingUtil.observedContext(env);
        return run(env, () -> {
            Map<String, String> entry = new LinkedHashMap<>();
            fields.entrySet().forEach(field -> entry.put(field.getKey().getValue(), field.getValue().toString()));
            int size = RedisStreamEntry.sizeOf(entry);
            String id;
            try {
                if (entry.isEmpty()) {
                    throw new RedisConnectorException("A stream entry must have at least one field");
                }
                RedisTracingUtil.traceAdd(context, observer, stream, entry);
                XAddArgs args = new XAddArgs().id(options.getStringValue(ID).getValue());
                Long maxLength = options.getIntValue(MAX_LENGTH);
                if (maxLength != null) {
                    args.maxlen(maxLength).approximateTrimming(options.getBooleanValue(APPROXIMATE_TRIMMING));
                }
                id = executorOf(redisClient).xAdd(stream, entry, args);
            } catch (Throwable t) {
                observer.published(stream, size, false);
                throw t;
            }
            RedisTracingUtil.tagAdded(context, id);
            observer.published(stream, size, true);
            return StringUtils.fromString(id);
        });
    }

    /**
     * Get the number of entries in a stream.
     *
     * @param env         The environment of the call
     * @param redisClient Client from the Ballerina redis client
     * @param key         The key of the stream
     * @return The number of entries
     */
    public static Object xLen(Environment env, BObject redisClient, BString key) {
        RedisEventObserver.of(redisClient).tagRuntimeCall(env, key.getValue());
        return run(env, () -> executorOf(redisClient).xLen(key.getValue()));
    }

    /**
     * Get the entries of a stream between two IDs. This looks entries up; it does not consume them.
     *
     * @param env         The environment of the call
     * @param redisClient Client from the Ballerina redis client
     * @param key         The key of the stream
     * @param startId     The first ID
     * @param endId       The last ID
     * @param count       The maximum number of entries, or nil
     * @return The entries
     */
    public static Object xRange(Environment env, BObject redisClient, BString key, BString startId, BString endId,
                                Object count) {
        RedisEventObserver.of(redisClient).tagRuntimeCall(env, key.getValue());
        return run(env, () -> createStreamEntryArray(executorOf(redisClient).xRange(key.getValue(),
                startId.getValue(), endId.getValue(), (Long) count)));
    }

    /**
     * Delete entries from a stream.
     *
     * @param env         The environment of the call
     * @param redisClient Client from the Ballerina redis client
     * @param key         The key of the stream
     * @param ids         The IDs of the entries
     * @return The number of entries deleted
     */
    public static Object xDel(Environment env, BObject redisClient, BString key, BArray ids) {
        RedisEventObserver.of(redisClient).tagRuntimeCall(env, key.getValue());
        return run(env, () -> executorOf(redisClient).xDel(key.getValue(), createStringArrayFromBArray(ids)));
    }

    /**
     * Read entries from streams without a consumer group.
     *
     * @param env         The environment of the call
     * @param redisClient Client from the Ballerina redis client
     * @param streams     The key of each stream and the ID to read after
     * @param options     The options of the read
     * @return The entries
     */
    public static Object xRead(Environment env, BObject redisClient, BMap<BString, Object> streams,
                               BMap<BString, Object> options) {
        Map<String, String> offsets = new LinkedHashMap<>();
        streams.entrySet().forEach(stream -> offsets.put(stream.getKey().getValue(), stream.getValue().toString()));
        RedisEventObserver observer = RedisEventObserver.of(redisClient);
        observer.tagRuntimeCall(env, RedisEventObserver.destinationOf(offsets.keySet()));
        ObserverContext context = RedisTracingUtil.observedContext(env);
        return run(env, () -> {
            RedisStreamCommandExecutor executor = executorOf(redisClient);
            List<RedisStreamEntry> entries = executor.xRead(offsets, readArgs(executor, options, false));
            observer.received(null, entries);
            RedisTracingUtil.traceClientReceive(context, observer, null, entries);
            return createStreamEntryArray(entries);
        });
    }

    /**
     * Read entries from streams as a consumer of a group.
     *
     * @param env          The environment of the call
     * @param redisClient  Client from the Ballerina redis client
     * @param groupName    The name of the group
     * @param consumerName The name of the consumer
     * @param streams      The keys of the streams
     * @param options      The options of the read
     * @return The entries
     */
    public static Object xReadGroup(Environment env, BObject redisClient, BString groupName, BString consumerName,
                                    BArray streams, BMap<BString, Object> options) {
        String group = groupName.getValue();
        boolean pending = options.getBooleanValue(PENDING);
        Map<String, String> offsets = new LinkedHashMap<>();
        for (String stream : createStringArrayFromBArray(streams)) {
            offsets.put(stream, pending ? RedisStreamCommandExecutor.FIRST_ENTRY
                    : RedisStreamCommandExecutor.NEW_ENTRIES);
        }
        RedisEventObserver observer = RedisEventObserver.of(redisClient);
        observer.tagRuntimeCall(env, RedisEventObserver.destinationOf(offsets.keySet()));
        ObserverContext context = RedisTracingUtil.observedContext(env);
        return run(env, () -> {
            // Entries read again from the pending list are pending already, whatever the option says
            boolean noAck = options.getBooleanValue(NO_ACK) && !pending;
            RedisStreamCommandExecutor executor = executorOf(redisClient);
            List<RedisStreamEntry> entries = executor.xReadGroup(group, consumerName.getValue(), offsets,
                    readArgs(executor, options, noAck));
            received(observer, context, group, entries, noAck);
            return createStreamEntryArray(entries);
        });
    }

    /**
     * Acknowledge entries read by a consumer of a group.
     *
     * @param env         The environment of the call
     * @param redisClient Client from the Ballerina redis client
     * @param key         The key of the stream
     * @param groupName   The name of the group
     * @param ids         The IDs of the entries
     * @return The number of entries acknowledged
     */
    public static Object xAck(Environment env, BObject redisClient, BString key, BString groupName, BArray ids) {
        return acknowledge(env, redisClient, executorOf(redisClient), key.getValue(), groupName.getValue(),
                Arrays.asList(createStringArrayFromBArray(ids)));
    }

    /**
     * Take over entries that another consumer of the group has left unacknowledged.
     *
     * @param env          The environment of the call
     * @param redisClient  Client from the Ballerina redis client
     * @param key          The key of the stream
     * @param groupName    The name of the group
     * @param consumerName The name of the consumer that takes the entries over
     * @param minIdleTime  The time, in seconds, since the entries were last delivered
     * @param startId      The ID to start from
     * @param count        The maximum number of entries, or nil
     * @return The entries and the ID to continue from
     */
    public static Object xAutoClaim(Environment env, BObject redisClient, BString key, BString groupName,
                                    BString consumerName, BDecimal minIdleTime, BString startId, Object count) {
        String group = groupName.getValue();
        RedisEventObserver observer = RedisEventObserver.of(redisClient);
        observer.tagRuntimeCall(env, key.getValue());
        ObserverContext context = RedisTracingUtil.observedContext(env);
        return run(env, () -> {
            Claimed claimed = executorOf(redisClient).xAutoClaim(key.getValue(), group, consumerName.getValue(),
                    toDuration(minIdleTime), startId.getValue(), (Long) count);
            received(observer, context, group, claimed.entries(), false);
            Map<String, Object> result = new HashMap<>();
            result.put("nextId", StringUtils.fromString(claimed.nextId()));
            result.put("entries", createStreamEntryArray(claimed.entries()));
            return ValueCreator.createRecordValue(getModule(), CLAIM_RESULT, result);
        });
    }

    /**
     * Create a consumer group.
     *
     * @param env         The environment of the call
     * @param redisClient Client from the Ballerina redis client
     * @param key         The key of the stream
     * @param groupName   The name of the group
     * @param id          The ID after which the group starts to read
     * @param makeStream  Whether to create the stream when there is none
     * @return An error, or nil
     */
    public static Object xGroupCreate(Environment env, BObject redisClient, BString key, BString groupName,
                                      BString id, boolean makeStream) {
        RedisEventObserver.of(redisClient).tagRuntimeCall(env, key.getValue());
        return run(env, () -> {
            executorOf(redisClient).xGroupCreate(key.getValue(), groupName.getValue(), id.getValue(), makeStream);
            return null;
        });
    }

    /**
     * Delete a consumer group and its pending entries.
     *
     * @param env         The environment of the call
     * @param redisClient Client from the Ballerina redis client
     * @param key         The key of the stream
     * @param groupName   The name of the group
     * @return Whether there was such a group
     */
    public static Object xGroupDestroy(Environment env, BObject redisClient, BString key, BString groupName) {
        RedisEventObserver.of(redisClient).tagRuntimeCall(env, key.getValue());
        return run(env, () -> executorOf(redisClient).xGroupDestroy(key.getValue(), groupName.getValue()));
    }

    /**
     * Acknowledges entries for the client or for the caller of a listener.
     *
     * @param env      The environment of the call
     * @param observed The object the call is made on, which carries the observer
     * @param executor The executor of the connection
     * @param stream   The key of the stream
     * @param group    The name of the group
     * @param ids      The IDs of the entries
     * @return The number of entries acknowledged
     */
    public static Object acknowledge(Environment env, BObject observed, RedisStreamCommandExecutor executor,
                                     String stream, String group, List<String> ids) {
        RedisEventObserver observer = RedisEventObserver.of(observed);
        observer.tagRuntimeCall(env, stream);
        ObserverContext context = RedisTracingUtil.observedContext(env);
        return run(env, () -> {
            // A failure is not recorded: the entries stay pending, and the application can acknowledge them again
            long acknowledged = ids.isEmpty() ? 0 : executor.xAck(stream, group, ids);
            RedisTracingUtil.traceAcknowledge(context, observer, stream, group, acknowledged,
                    observer.acknowledged(stream, group, ids, acknowledged));
            return acknowledged;
        });
    }

    private static void received(RedisEventObserver observer, ObserverContext context, String group,
                                 List<RedisStreamEntry> entries, boolean noAck) {
        observer.received(group, entries);
        Map<String, List<String>> idsPerStream = RedisStreamEntry.idsPerStream(entries);
        if (noAck) {
            idsPerStream.forEach((stream, ids) -> observer.deliveredWithoutAck(stream, group, ids.size()));
        } else {
            idsPerStream.forEach((stream, ids) -> observer.delivered(stream, group, ids));
        }
        RedisTracingUtil.traceClientReceive(context, observer, group, entries);
    }

    private static XReadArgs readArgs(RedisStreamCommandExecutor executor, BMap<BString, Object> options,
                                      boolean noAck) throws RedisConnectorException {
        Object blockTime = options.get(BLOCK_TIME);
        Duration block = blockTime == null ? null : toDuration((BDecimal) blockTime);
        return executor.readArgs(options.getIntValue(COUNT), block, noAck);
    }

    private static RedisStreamCommandExecutor executorOf(BObject redisClient) {
        return getConnection(redisClient).getStreamCommandExecutor();
    }

    // Leaves the strand while the command runs, so a read that blocks does not hold up other strands.
    private static Object run(Environment env, Callable<Object> command) {
        return env.yieldAndRun(() -> {
            try {
                return command.call();
            } catch (Throwable e) {
                return createBError(e);
            }
        });
    }
}

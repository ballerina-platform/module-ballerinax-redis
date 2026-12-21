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

package io.ballerina.lib.redis.connection;

import io.ballerina.lib.redis.exceptions.RedisConnectorException;
import io.ballerina.lib.redis.observability.RedisStreamEntry;
import io.lettuce.core.Consumer;
import io.lettuce.core.Limit;
import io.lettuce.core.Range;
import io.lettuce.core.RedisException;
import io.lettuce.core.StreamMessage;
import io.lettuce.core.XAddArgs;
import io.lettuce.core.XAutoClaimArgs;
import io.lettuce.core.XGroupCreateArgs;
import io.lettuce.core.XReadArgs;
import io.lettuce.core.api.sync.RedisStreamCommands;
import io.lettuce.core.models.stream.ClaimedMessages;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static io.ballerina.lib.redis.utils.Constants.REDIS_SERVER_ERROR;

/**
 * Executor implementation for Redis stream commands.
 *
 * @since 3.6.0
 */
public class RedisStreamCommandExecutor {

    // The ID that asks for entries never delivered to any consumer of the group
    public static final String NEW_ENTRIES = ">";
    // The ID every entry comes after
    public static final String FIRST_ENTRY = "0-0";

    private static final String GROUP_EXISTS = "BUSYGROUP";

    private final RedisConnectionManager<?, ?> connManager;

    public RedisStreamCommandExecutor(RedisConnectionManager<?, ?> connManager) {
        this.connManager = connManager;
    }

    public String xAdd(String stream, Map<String, String> fields, XAddArgs args) throws RedisConnectorException {
        return execute(commands -> commands.xadd(stream, args, fields));
    }

    public long xLen(String stream) throws RedisConnectorException {
        return execute(commands -> commands.xlen(stream));
    }

    public List<RedisStreamEntry> xRange(String stream, String start, String end, Long count)
            throws RedisConnectorException {
        Limit limit = count == null ? Limit.unlimited() : Limit.from(count);
        return execute(commands -> entriesOf(commands.xrange(stream, Range.create(start, end), limit)));
    }

    public long xDel(String stream, String[] ids) throws RedisConnectorException {
        return execute(commands -> commands.xdel(stream, ids));
    }

    public List<RedisStreamEntry> xRead(Map<String, String> streams, XReadArgs args)
            throws RedisConnectorException {
        return execute(commands -> entriesOf(commands.xread(args, offsetsOf(streams))));
    }

    public List<RedisStreamEntry> xReadGroup(String group, String consumer, Map<String, String> streams,
                                             XReadArgs args) throws RedisConnectorException {
        return execute(commands -> readGroup(commands, group, consumer, streams, args));
    }

    public long xAck(String stream, String group, List<String> ids) throws RedisConnectorException {
        return execute(commands -> commands.xack(stream, group, ids.toArray(new String[0])));
    }

    public void xGroupCreate(String stream, String group, String id, boolean makeStream)
            throws RedisConnectorException {
        execute(commands -> commands.xgroupCreate(XReadArgs.StreamOffset.from(stream, id), group,
                XGroupCreateArgs.Builder.mkstream(makeStream)));
    }

    /**
     * Creates a consumer group, and the stream when there is none. Leaves a group that exists as it is.
     */
    public void createGroupIfAbsent(String stream, String group, String id) throws RedisConnectorException {
        try {
            xGroupCreate(stream, group, id, true);
        } catch (RedisConnectorException e) {
            if (e.getCause() == null || e.getCause().getMessage() == null
                    || !e.getCause().getMessage().startsWith(GROUP_EXISTS)) {
                throw e;
            }
        }
    }

    public boolean xGroupDestroy(String stream, String group) throws RedisConnectorException {
        return execute(commands -> commands.xgroupDestroy(stream, group));
    }

    public Claimed xAutoClaim(String stream, String group, String consumer, Duration minIdleTime, String startId,
                              Long count) throws RedisConnectorException {
        XAutoClaimArgs<String> args = new XAutoClaimArgs<String>().consumer(Consumer.from(group, consumer))
                .minIdleTime(minIdleTime).startId(startId);
        if (count != null) {
            args.count(count);
        }
        return execute(commands -> {
            ClaimedMessages<String, String> claimed = commands.xautoclaim(stream, args);
            return new Claimed(claimed.getId(), entriesOf(claimed.getMessages()));
        });
    }

    /**
     * Opens a connection of its own for the reads of a listener, which block.
     */
    public RedisStreamCommands<String, String> openConnection() throws RedisConnectorException {
        try {
            return (RedisStreamCommands<String, String>) connManager.openStreamCommandConnection();
        } catch (RedisException e) {
            throw new RedisConnectorException(REDIS_SERVER_ERROR + e.getMessage(), e);
        }
    }

    /**
     * Reads entries through a given connection.
     */
    public static List<RedisStreamEntry> readGroup(RedisStreamCommands<String, String> commands, String group,
                                                   String consumer, Map<String, String> streams, XReadArgs args) {
        return entriesOf(commands.xreadgroup(Consumer.from(group, consumer), args, offsetsOf(streams)));
    }

    /**
     * Creates the options of a read; a {@code null} count or block leaves the option out.
     */
    public XReadArgs readArgs(Long count, Duration block, boolean noAck) throws RedisConnectorException {
        XReadArgs args = new XReadArgs().noack(noAck);
        if (count != null) {
            args.count(count);
        }
        if (block != null) {
            Duration commandTimeout = connManager.getCommandTimeout();
            if (!commandTimeout.isZero() && block.compareTo(commandTimeout) >= 0) {
                throw new RedisConnectorException("The time a read waits for entries (" + block.toMillis()
                        + " ms) must be shorter than the connection timeout (" + commandTimeout.toMillis() + " ms)");
            }
            args.block(block);
        }
        return args;
    }

    private <T> T execute(Function<RedisStreamCommands<String, String>, T> command) throws RedisConnectorException {
        RedisStreamCommands<String, String> streamCommands = null;
        try {
            streamCommands = (RedisStreamCommands<String, String>) connManager.getStreamCommandConnection();
            return command.apply(streamCommands);
        } catch (RedisException e) {
            throw new RedisConnectorException(REDIS_SERVER_ERROR + e.getMessage(), e);
        } finally {
            connManager.releaseResources(streamCommands);
        }
    }

    private static List<RedisStreamEntry> entriesOf(List<StreamMessage<String, String>> messages) {
        return messages == null ? List.of() : messages.stream().map(RedisStreamEntry::from).toList();
    }

    @SuppressWarnings("unchecked")
    private static XReadArgs.StreamOffset<String>[] offsetsOf(Map<String, String> streams) {
        return streams.entrySet().stream()
                .map(stream -> XReadArgs.StreamOffset.from(stream.getKey(), stream.getValue()))
                .toArray(XReadArgs.StreamOffset[]::new);
    }

    /**
     * Entries claimed from other consumers.
     *
     * @param nextId  ID to continue from; {@link #FIRST_ENTRY} when every pending entry has been looked at
     * @param entries claimed entries
     */
    public record Claimed(String nextId, List<RedisStreamEntry> entries) {
    }
}

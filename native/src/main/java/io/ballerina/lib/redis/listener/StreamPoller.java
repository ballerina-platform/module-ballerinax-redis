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

import io.ballerina.lib.redis.connection.RedisStreamCommandExecutor;
import io.ballerina.lib.redis.connection.RedisStreamCommandExecutor.Claimed;
import io.ballerina.lib.redis.exceptions.RedisConnectorException;
import io.ballerina.lib.redis.observability.RedisEventObserver;
import io.ballerina.lib.redis.observability.RedisMetricsUtil;
import io.ballerina.lib.redis.observability.RedisStreamEntry;
import io.lettuce.core.RedisException;
import io.lettuce.core.XReadArgs;
import io.lettuce.core.api.sync.RedisStreamCommands;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static io.ballerina.lib.redis.connection.RedisStreamCommandExecutor.FIRST_ENTRY;
import static io.ballerina.lib.redis.connection.RedisStreamCommandExecutor.NEW_ENTRIES;
import static io.ballerina.lib.redis.utils.Constants.REDIS_SERVER_ERROR;

/**
 * Reads one stream of a listener until the listener stops, and gives the entries to the service one batch at a time.
 * It first reads the entries this consumer had not acknowledged when it last stopped, then the new ones.
 *
 * @since 3.6.0
 */
final class StreamPoller implements Runnable {

    private static final Duration RETRY_DELAY = Duration.ofSeconds(1);
    private static final Duration NO_SERVICE_DELAY = Duration.ofMillis(100);

    private final StreamListener listener;
    private final RedisEventObserver observer;
    private final RedisStreamCommandExecutor executor;
    // Its own connection, because a read blocks it
    private final RedisStreamCommands<String, String> commands;
    private final String stream;
    private final String group;

    // The last entry read again from the pending list; null once all of them have been
    private String lastPendingId = FIRST_ENTRY;
    private long nextClaimNanos = System.nanoTime();

    StreamPoller(StreamListener listener, String stream, RedisStreamCommands<String, String> commands) {
        this.listener = listener;
        this.observer = listener.getObserver();
        this.executor = listener.getExecutor();
        this.stream = stream;
        this.group = listener.getGroupName();
        this.commands = commands;
    }

    @Override
    public void run() {
        while (!listener.isStopped()) {
            StreamService service = listener.getService();
            if (service == null) {
                listener.pause(NO_SERVICE_DELAY);
                continue;
            }
            try {
                if (lastPendingId != null) {
                    readPending(service);
                } else {
                    claimIdle(service);
                    dispatch(service, read(NEW_ENTRIES, listener.getPollingTimeout()));
                }
            } catch (Throwable t) {
                // Closing the connection ends the read that is waiting on it
                if (!listener.isStopped()) {
                    service.onError(observer, stream, t);
                    listener.pause(RETRY_DELAY);
                }
            }
        }
    }

    private void readPending(StreamService service) throws RedisConnectorException {
        List<RedisStreamEntry> entries = read(lastPendingId, null);
        // Moves on before the dispatch, so an entry that keeps failing is not read again and again
        lastPendingId = entries.isEmpty() ? null : entries.get(entries.size() - 1).id();
        dispatch(service, entries);
    }

    private List<RedisStreamEntry> read(String afterId, Duration block) throws RedisConnectorException {
        XReadArgs args = executor.readArgs(listener.getBatchSize(), block, false);
        long start = System.nanoTime();
        try {
            List<RedisStreamEntry> entries = RedisStreamCommandExecutor.readGroup(commands, group,
                    listener.getConsumerName(), Map.of(stream, afterId), args);
            observer.internalOperation(RedisMetricsUtil.OPERATION_POLL, stream, start, null);
            return entries;
        } catch (RedisException e) {
            recordFailure(RedisMetricsUtil.OPERATION_POLL, start, e);
            throw new RedisConnectorException(REDIS_SERVER_ERROR + e.getMessage(), e);
        }
    }

    // Takes over the entries that have been pending for too long, whichever consumer of the group they belong to.
    private void claimIdle(StreamService service) throws RedisConnectorException {
        Duration minIdleTime = listener.getClaimMinIdleTime();
        if (minIdleTime == null || System.nanoTime() - nextClaimNanos < 0) {
            return;
        }
        String nextId = FIRST_ENTRY;
        do {
            long start = System.nanoTime();
            Claimed claimed;
            try {
                claimed = executor.xAutoClaim(stream, group, listener.getConsumerName(), minIdleTime, nextId,
                        listener.getBatchSize());
            } catch (RedisConnectorException e) {
                recordFailure(RedisMetricsUtil.OPERATION_CLAIM, start, e);
                throw e;
            }
            observer.internalOperation(RedisMetricsUtil.OPERATION_CLAIM, stream, start, null);
            dispatch(service, claimed.entries());
            nextId = claimed.nextId();
        } while (!FIRST_ENTRY.equals(nextId) && !listener.isStopped());
        nextClaimNanos = System.nanoTime() + minIdleTime.toNanos();
    }

    private void dispatch(StreamService service, List<RedisStreamEntry> entries) {
        if (entries.isEmpty()) {
            return;
        }
        observer.received(group, entries);
        List<String> deleted = entries.stream().filter(RedisStreamEntry::deleted).map(RedisStreamEntry::id).toList();
        if (!deleted.isEmpty()) {
            // Nothing is left of these but the ID, so the service cannot handle them
            observer.skipped(stream, group, deleted.size());
            discard(service, deleted);
        }
        List<RedisStreamEntry> remaining = entries.stream().filter(entry -> !entry.deleted()).toList();
        if (remaining.isEmpty()) {
            return;
        }
        observer.buffered(stream, group, remaining.size());
        List<String> ids = remaining.stream().map(RedisStreamEntry::id).toList();
        try {
            service.onStreamEntries(listener, stream, remaining, ids);
        } catch (Throwable t) {
            if (listener.isAutoAck()) {
                observer.released(stream, group, ids, RedisMetricsUtil.NONE);
            }
            service.onError(observer, stream, t);
            return;
        }
        if (listener.isAutoAck()) {
            acknowledge(service, ids);
        }
    }

    private void acknowledge(StreamService service, List<String> ids) {
        long start = System.nanoTime();
        try {
            long acknowledged = executor.xAck(stream, group, ids);
            observer.internalOperation(RedisMetricsUtil.OPERATION_ACK, stream, start, null);
            observer.acknowledged(stream, group, ids, acknowledged);
        } catch (Throwable t) {
            recordFailure(RedisMetricsUtil.OPERATION_ACK, start, t);
            observer.released(stream, group, ids, RedisMetricsUtil.REASON_ACK_FAILED);
            reportUnlessStopped(service, t);
        }
    }

    private void discard(StreamService service, List<String> ids) {
        long start = System.nanoTime();
        try {
            executor.xAck(stream, group, ids);
            observer.internalOperation(RedisMetricsUtil.OPERATION_ACK, stream, start, null);
        } catch (Throwable t) {
            recordFailure(RedisMetricsUtil.OPERATION_ACK, start, t);
            reportUnlessStopped(service, t);
        }
    }

    // A call cut off because the listener is closing its connections has not failed.
    private void recordFailure(String operation, long start, Throwable error) {
        if (!listener.isStopped()) {
            observer.internalOperation(operation, stream, start, error);
        }
    }

    private void reportUnlessStopped(StreamService service, Throwable error) {
        if (!listener.isStopped()) {
            service.onError(observer, stream, error);
        }
    }
}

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

import io.ballerina.lib.redis.config.ConfigMapper;
import io.ballerina.lib.redis.config.ConnectionConfig;
import io.ballerina.lib.redis.connection.RedisConnectionManager;
import io.ballerina.lib.redis.connection.RedisStreamCommandExecutor;
import io.ballerina.lib.redis.exceptions.RedisConnectorException;
import io.ballerina.lib.redis.observability.RedisEventObserver;
import io.ballerina.runtime.api.Environment;
import io.ballerina.runtime.api.utils.StringUtils;
import io.ballerina.runtime.api.values.BArray;
import io.ballerina.runtime.api.values.BDecimal;
import io.ballerina.runtime.api.values.BMap;
import io.ballerina.runtime.api.values.BObject;
import io.ballerina.runtime.api.values.BString;
import io.lettuce.core.codec.StringCodec;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static io.ballerina.lib.redis.utils.ConversionUtils.createBError;
import static io.ballerina.lib.redis.utils.ConversionUtils.toDuration;

/**
 * Native part of the Ballerina `redis:Listener`: reads streams as a consumer of a group and gives the entries to the
 * attached service. Each stream has its own poller, because a cluster may keep the streams on different nodes.
 *
 * @since 3.6.0
 */
public final class StreamListener {

    private static final String NATIVE_LISTENER = "REDIS_STREAM_LISTENER";
    private static final BString GROUP_NAME = StringUtils.fromString("groupName");
    private static final BString CONSUMER_NAME = StringUtils.fromString("consumerName");
    private static final BString GROUP_START_ID = StringUtils.fromString("groupStartId");
    private static final BString BATCH_SIZE = StringUtils.fromString("batchSize");
    private static final BString POLLING_TIMEOUT = StringUtils.fromString("pollingTimeout");
    private static final BString AUTO_ACK = StringUtils.fromString("autoAck");
    private static final BString CLAIM_MIN_IDLE_TIME = StringUtils.fromString("claimMinIdleTime");
    // How long a graceful stop waits for the running handlers
    private static final long STOP_TIMEOUT_SECONDS = 30;

    private final RedisConnectionManager<String, String> connectionManager;
    private final RedisEventObserver observer;
    private final BObject listener;
    private final List<String> streams;
    private final String groupName;
    private final String consumerName;
    private final String groupStartId;
    private final long batchSize;
    private final Duration pollingTimeout;
    private final boolean autoAck;
    private final Duration claimMinIdleTime;

    private final CountDownLatch stopped = new CountDownLatch(1);
    private final List<Thread> pollers = new ArrayList<>();
    private volatile StreamService service;

    private StreamListener(BObject listener, List<String> streams, BMap<BString, Object> config,
                           RedisConnectionManager<String, String> connectionManager, RedisEventObserver observer)
            throws RedisConnectorException {
        this.listener = listener;
        this.streams = streams;
        this.connectionManager = connectionManager;
        this.observer = observer;
        this.groupName = config.getStringValue(GROUP_NAME).getValue();
        this.consumerName = config.getStringValue(CONSUMER_NAME).getValue();
        this.groupStartId = config.getStringValue(GROUP_START_ID).getValue();
        this.batchSize = config.getIntValue(BATCH_SIZE);
        this.pollingTimeout = toDuration((BDecimal) config.get(POLLING_TIMEOUT));
        this.autoAck = config.getBooleanValue(AUTO_ACK);
        Object idleTime = config.get(CLAIM_MIN_IDLE_TIME);
        this.claimMinIdleTime = idleTime == null ? null : toDuration((BDecimal) idleTime);
    }

    /**
     * Connects the listener to Redis.
     *
     * @param listener         the Ballerina listener
     * @param connectionConfig the connection configuration
     * @param streams          the keys of the streams
     * @param config           the listener configuration
     * @return an error, or nil
     */
    public static Object init(BObject listener, BMap<BString, Object> connectionConfig, BArray streams,
                              BMap<BString, Object> config) {
        RedisEventObserver observer = null;
        RedisConnectionManager<String, String> manager = new RedisConnectionManager<>(new StringCodec());
        try {
            ConnectionConfig connection = ConfigMapper.from(connectionConfig);
            observer = RedisEventObserver.forListener(RedisConnectionManager.resolveUri(connection));
            StreamListener streamListener = new StreamListener(listener, List.of(streams.getStringArray()), config,
                    manager, observer);
            streamListener.validate();
            manager.init(connection, observer);
            // Fails when a poll would outlast the command timeout
            manager.getStreamCommandExecutor().readArgs(streamListener.batchSize, streamListener.pollingTimeout, false);
            listener.addNativeData(RedisEventObserver.NATIVE_DATA_KEY, observer);
            listener.addNativeData(NATIVE_LISTENER, streamListener);
            return null;
        } catch (Throwable t) {
            manager.shutdown();
            if (observer != null) {
                observer.closed();
            }
            return createBError(new RedisConnectorException("Error while initializing the redis listener: "
                    + t.getMessage(), t.getCause()));
        }
    }

    /**
     * Attaches the service that handles the entries.
     *
     * @param env      the environment of the call
     * @param listener the Ballerina listener
     * @param service  the service
     * @return an error, or nil
     */
    public static Object attach(Environment env, BObject listener, BObject service) {
        try {
            StreamListener streamListener = of(listener);
            if (streamListener.service != null) {
                throw new RedisConnectorException("A redis listener can have only one service");
            }
            streamListener.service = new StreamService(env.getRuntime(), service);
            return null;
        } catch (Throwable t) {
            return createBError(t);
        }
    }

    /**
     * Detaches the service. The listener reads nothing until another one is attached.
     *
     * @param listener the Ballerina listener
     * @param service  the service
     * @return an error, or nil
     */
    public static Object detach(BObject listener, BObject service) {
        StreamListener streamListener = of(listener);
        StreamService attached = streamListener.service;
        if (attached == null || !attached.isFor(service)) {
            return createBError(new RedisConnectorException("The service is not attached to the redis listener"));
        }
        streamListener.service = null;
        return null;
    }

    /**
     * Creates the consumer groups that do not exist, and starts to read.
     *
     * @param env      the environment of the call
     * @param listener the Ballerina listener
     * @return an error, or nil
     */
    public static Object start(Environment env, BObject listener) {
        StreamListener streamListener = of(listener);
        return env.yieldAndRun(() -> {
            try {
                streamListener.start();
                return null;
            } catch (Throwable t) {
                return createBError(t);
            }
        });
    }

    /**
     * Stops reading, waits for the running handlers and closes the connections.
     *
     * @param env      the environment of the call
     * @param listener the Ballerina listener
     * @return an error, or nil
     */
    public static Object gracefulStop(Environment env, BObject listener) {
        return stop(env, listener, true);
    }

    /**
     * Stops reading and closes the connections without waiting for the running handlers.
     *
     * @param env      the environment of the call
     * @param listener the Ballerina listener
     * @return an error, or nil
     */
    public static Object immediateStop(Environment env, BObject listener) {
        return stop(env, listener, false);
    }

    private static Object stop(Environment env, BObject listener, boolean graceful) {
        StreamListener streamListener = of(listener);
        // Leaves the strand, so that a handler that shares its lock can finish
        return env.yieldAndRun(() -> {
            try {
                streamListener.stop(graceful);
                return null;
            } catch (Throwable t) {
                return createBError(t);
            }
        });
    }

    private static StreamListener of(BObject listener) {
        return (StreamListener) listener.getNativeData(NATIVE_LISTENER);
    }

    private void validate() throws RedisConnectorException {
        if (streams.isEmpty() || streams.stream().anyMatch(String::isBlank)) {
            throw new RedisConnectorException("The listener needs the key of at least one stream");
        }
        if (streams.stream().distinct().count() != streams.size()) {
            throw new RedisConnectorException("The listener has the same stream more than once");
        }
        if (groupName.isBlank() || consumerName.isBlank()) {
            throw new RedisConnectorException("The names of the group and the consumer must not be empty");
        }
        if (batchSize <= 0) {
            throw new RedisConnectorException("The batch size must be at least 1");
        }
    }

    private synchronized void start() throws RedisConnectorException {
        if (isStopped()) {
            throw new RedisConnectorException("The redis listener has been stopped");
        }
        if (!pollers.isEmpty()) {
            throw new RedisConnectorException("The redis listener has already been started");
        }
        RedisStreamCommandExecutor executor = connectionManager.getStreamCommandExecutor();
        List<StreamPoller> created = new ArrayList<>();
        for (String stream : streams) {
            executor.createGroupIfAbsent(stream, groupName, groupStartId);
            created.add(new StreamPoller(this, stream, executor.openConnection()));
        }
        created.forEach(poller -> pollers.add(Thread.ofVirtual().name("redis-stream-poller").start(poller)));
    }

    private void stop(boolean graceful) throws InterruptedException {
        List<Thread> running;
        synchronized (this) {
            if (isStopped()) {
                return;
            }
            stopped.countDown();
            running = List.copyOf(pollers);
        }
        try {
            if (graceful) {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(STOP_TIMEOUT_SECONDS);
                for (Thread poller : running) {
                    poller.join(Duration.ofNanos(Math.max(1, deadline - System.nanoTime())));
                }
            }
        } finally {
            // Entries that are not acknowledged stay pending in Redis, whether or not the close succeeds
            try {
                connectionManager.shutdown();
            } finally {
                observer.closed();
            }
        }
    }

    boolean isStopped() {
        return stopped.getCount() == 0;
    }

    // Waits for the given time, or until the listener is stopped.
    void pause(Duration time) {
        try {
            stopped.await(time.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    BObject getListener() {
        return listener;
    }

    StreamService getService() {
        return service;
    }

    RedisStreamCommandExecutor getExecutor() {
        return connectionManager.getStreamCommandExecutor();
    }

    RedisEventObserver getObserver() {
        return observer;
    }

    String getGroupName() {
        return groupName;
    }

    String getConsumerName() {
        return consumerName;
    }

    long getBatchSize() {
        return batchSize;
    }

    Duration getPollingTimeout() {
        return pollingTimeout;
    }

    boolean isAutoAck() {
        return autoAck;
    }

    Duration getClaimMinIdleTime() {
        return claimMinIdleTime;
    }
}

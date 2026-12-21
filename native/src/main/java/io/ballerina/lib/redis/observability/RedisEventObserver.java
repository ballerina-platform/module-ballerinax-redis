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

package io.ballerina.lib.redis.observability;

import io.ballerina.lib.redis.observability.RedisInflightEntries.Removed;
import io.ballerina.lib.redis.observability.RedisInflightEntries.Source;
import io.ballerina.runtime.api.Environment;
import io.ballerina.runtime.api.utils.TypeUtils;
import io.ballerina.runtime.api.values.BError;
import io.ballerina.runtime.api.values.BObject;
import io.ballerina.runtime.observability.ObserveUtils;
import io.ballerina.runtime.observability.ObserverContext;
import io.ballerina.runtime.observability.tracer.BSpan;
import io.lettuce.core.RedisChannelHandler;
import io.lettuce.core.RedisConnectionStateListener;
import io.lettuce.core.RedisURI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static io.ballerina.lib.redis.observability.RedisMetricsUtil.DIRECTION_INBOUND;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.DIRECTION_OUTBOUND;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.HANDLER_ON_STREAM_ENTRIES;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.INPROGRESS_BUFFERED;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.INPROGRESS_INFLIGHT;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.MODULE_REDIS;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.NONE;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.OTHER_ERROR;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.OUTCOME_ACCEPTED;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.OUTCOME_FAILURE;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.OUTCOME_RELEASED;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.OUTCOME_SKIPPED;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.OUTCOME_SUCCESS;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.PROTOCOL_REDIS;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.REASON_LOCK_LOST;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.STAGE_PUBLISHED;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.STAGE_RECEIVED;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.STAGE_SETTLED;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.TYPE_CLIENT;
import static io.ballerina.lib.redis.observability.RedisMetricsUtil.TYPE_LISTENER;

/**
 * State the {@code event_*} metrics of one Redis client or listener are derived from: the link state and the stream
 * entries taken from Redis that are not yet finished. No method of this class throws.
 *
 * @since 3.6.0
 */
public class RedisEventObserver implements RedisConnectionStateListener {

    public static final String NATIVE_DATA_KEY = "RedisEventObserver";

    private static final Logger log = LoggerFactory.getLogger(RedisEventObserver.class);
    private static final RedisEventObserver DISABLED = new RedisEventObserver(false, TYPE_CLIENT, null);

    private enum LinkState { NEW, UP, DOWN, CLOSED }

    private final boolean enabled;
    private final String type;
    private final String serverAddress;
    private final String serverPort;
    private final String database;

    private LinkState linkState = LinkState.NEW;
    // A pooled or cluster client has several connections; its link is up while any of them is
    private final Set<RedisChannelHandler<?, ?>> connections = new HashSet<>();
    // Entries a listener has read and not yet given to its handler
    private final Map<Source, Integer> buffered = new HashMap<>();
    // Entries handed to the application and not yet acknowledged
    private final RedisInflightEntries inflight = new RedisInflightEntries();

    RedisEventObserver(boolean enabled, String type, RedisURI server) {
        this.enabled = enabled;
        this.type = type;
        String host = server == null ? null : server.getHost();
        boolean known = host != null && !host.isBlank();
        this.serverAddress = known ? normalize(host) : NONE;
        this.serverPort = known ? String.valueOf(server.getPort()) : NONE;
        this.database = String.valueOf(server == null ? 0 : server.getDatabase());
    }

    /**
     * Creates the observer of a client and registers its link.
     */
    public static RedisEventObserver forClient(RedisURI server) {
        return create(TYPE_CLIENT, server);
    }

    /**
     * Creates the observer of a listener and registers its link.
     */
    public static RedisEventObserver forListener(RedisURI server) {
        return create(TYPE_LISTENER, server);
    }

    private static RedisEventObserver create(String type, RedisURI server) {
        // Runtime tags are needed on spans even when metrics are off
        boolean enabled = ObserveUtils.isMetricsEnabled() || ObserveUtils.isTracingEnabled();
        RedisEventObserver observer = new RedisEventObserver(enabled, type, server);
        if (enabled) {
            RedisMetricsUtil.reportLinksActive(observer.context(), 0);
        }
        return observer;
    }

    /**
     * Returns the observer attached to a Ballerina object, or one that records nothing.
     */
    public static RedisEventObserver of(BObject object) {
        Object observer = object == null ? null : object.getNativeData(NATIVE_DATA_KEY);
        return observer instanceof RedisEventObserver redisObserver ? redisObserver : DISABLED;
    }

    String getType() {
        return type;
    }

    String getServerAddress() {
        return serverAddress;
    }

    String getServerPort() {
        return serverPort;
    }

    private String handlerName() {
        return TYPE_LISTENER.equals(type) ? HANDLER_ON_STREAM_ENTRIES : NONE;
    }

    /**
     * Records the outcome of adding one entry to a stream.
     */
    public void published(String stream, int bytes, boolean success) {
        if (!enabled) {
            return;
        }
        try {
            countEvents(new Source(stream, NONE), STAGE_PUBLISHED, success ? OUTCOME_SUCCESS : OUTCOME_FAILURE, NONE,
                    NONE, 1);
            if (success) {
                RedisMetricsUtil.reportBytesTransferred(context(stream), DIRECTION_OUTBOUND, bytes);
            }
        } catch (Throwable t) {
            log.debug("Failed to record a Redis stream add", t);
        }
    }

    /**
     * Records entries arriving from Redis; {@code group} is {@code null} when they were read without a group.
     */
    public void received(String group, Collection<RedisStreamEntry> entries) {
        if (!enabled) {
            return;
        }
        try {
            Map<String, int[]> perStream = new HashMap<>();
            for (RedisStreamEntry entry : entries) {
                int[] totals = perStream.computeIfAbsent(entry.stream(), s -> new int[2]);
                totals[0]++;
                totals[1] += entry.size();
            }
            perStream.forEach((stream, totals) -> {
                countEvents(source(stream, group), STAGE_RECEIVED, OUTCOME_SUCCESS, NONE, NONE, totals[0]);
                RedisMetricsUtil.reportBytesTransferred(context(stream), DIRECTION_INBOUND, totals[1]);
            });
        } catch (Throwable t) {
            log.debug("Failed to record received Redis stream entries", t);
        }
    }

    /**
     * Records received entries the listener dropped without giving them to its handler.
     */
    public void skipped(String stream, String group, int count) {
        if (!enabled) {
            return;
        }
        try {
            countEvents(source(stream, group), STAGE_RECEIVED, OUTCOME_SKIPPED, NONE, NONE, count);
        } catch (Throwable t) {
            log.debug("Failed to record skipped Redis stream entries", t);
        }
    }

    /**
     * Records entries a listener has read and is about to give to its handler.
     */
    public synchronized void buffered(String stream, String group, int count) {
        if (!enabled || linkState == LinkState.CLOSED) {
            return;
        }
        try {
            Source source = source(stream, group);
            buffered.merge(source, count, Integer::sum);
            RedisMetricsUtil.reportInProgress(sourceContext(source), INPROGRESS_BUFFERED, count);
        } catch (Throwable t) {
            log.debug("Failed to record buffered Redis stream entries", t);
        }
    }

    /**
     * Records entries given to the application, which stay in flight until they are acknowledged. An entry that was
     * still in flight went back to Redis and has been delivered again.
     */
    public synchronized void delivered(String stream, String group, List<String> ids) {
        if (!enabled || linkState == LinkState.CLOSED) {
            return;
        }
        try {
            Source source = source(stream, group);
            Integer waiting = buffered.remove(source);
            if (waiting != null) {
                RedisMetricsUtil.reportInProgress(sourceContext(source), INPROGRESS_BUFFERED, -waiting);
            }
            int before = inflight.size(source);
            int redelivered = inflight.add(source, ids);
            countEvents(source, STAGE_SETTLED, OUTCOME_RELEASED, NONE, handlerName(), redelivered);
            RedisMetricsUtil.reportInProgress(sourceContext(source), INPROGRESS_INFLIGHT,
                    inflight.size(source) - before);
        } catch (Throwable t) {
            log.debug("Failed to record delivered Redis stream entries", t);
        }
    }

    /**
     * Records entries read without a pending state: Redis takes them as acknowledged when it delivers them.
     */
    public void deliveredWithoutAck(String stream, String group, int count) {
        if (!enabled) {
            return;
        }
        try {
            countEvents(source(stream, group), STAGE_SETTLED, OUTCOME_ACCEPTED, NONE, handlerName(), count);
        } catch (Throwable t) {
            log.debug("Failed to record Redis stream entries read without acknowledgement", t);
        }
    }

    // Remembers the span that received an entry in flight, for the links of its acknowledgement.
    synchronized void receivedIn(String stream, String group, String id, Map<String, String> traceContext) {
        inflight.receivedIn(source(stream, group), id, traceContext);
    }

    /**
     * Records an acknowledgement and returns the trace contexts of the spans that received the entries.
     * {@code acknowledged} is how many entries Redis acknowledged. An entry in flight that Redis did not count was no
     * longer pending: another consumer claimed and acknowledged it.
     */
    public synchronized List<Map<String, String>> acknowledged(String stream, String group, List<String> ids,
                                                               long acknowledged) {
        // Closing has already counted what was in flight as released
        if (!enabled || linkState == LinkState.CLOSED) {
            return List.of();
        }
        try {
            Source source = source(stream, group);
            Removed removed = inflight.remove(source, ids, acknowledged);
            countEvents(source, STAGE_SETTLED, OUTCOME_ACCEPTED, NONE, handlerName(), acknowledged);
            countEvents(source, STAGE_SETTLED, OUTCOME_RELEASED, REASON_LOCK_LOST, handlerName(),
                    removed.tracked() - acknowledged);
            RedisMetricsUtil.reportInProgress(sourceContext(source), INPROGRESS_INFLIGHT, -removed.size());
            return removed.receivedIn();
        } catch (Throwable t) {
            log.debug("Failed to record a Redis stream acknowledgement", t);
            return List.of();
        }
    }

    /**
     * Records entries that stay pending in Redis, because the handler or the listener's acknowledgement failed.
     */
    public synchronized void released(String stream, String group, List<String> ids, String reason) {
        if (!enabled || linkState == LinkState.CLOSED) {
            return;
        }
        try {
            Source source = source(stream, group);
            Removed removed = inflight.remove(source, ids, ids.size());
            countEvents(source, STAGE_SETTLED, OUTCOME_RELEASED, reason, handlerName(), removed.size());
            RedisMetricsUtil.reportInProgress(sourceContext(source), INPROGRESS_INFLIGHT, -removed.size());
        } catch (Throwable t) {
            log.debug("Failed to record released Redis stream entries", t);
        }
    }

    /**
     * Records a call the listener made on its own; {@code error} is {@code null} when it succeeded.
     */
    public void internalOperation(String operationType, String stream, long startNanos, Throwable error) {
        if (!enabled) {
            return;
        }
        try {
            RedisMetricsUtil.reportInternalOperationDuration(context(stream), operationType, errorType(error),
                    (System.nanoTime() - startNanos) / 1_000_000_000.0);
        } catch (Throwable t) {
            log.debug("Failed to record a Redis listener operation", t);
        }
    }

    /**
     * Records the client or listener being closed. Entries that were never acknowledged stay pending in Redis.
     */
    public synchronized void closed() {
        if (!enabled || linkState == LinkState.CLOSED) {
            return;
        }
        try {
            buffered.forEach((source, count) -> releaseOnClose(source, INPROGRESS_BUFFERED, count));
            inflight.clear().forEach((source, count) -> releaseOnClose(source, INPROGRESS_INFLIGHT, count));
        } catch (Throwable t) {
            log.debug("Failed to record the close of a Redis client", t);
        } finally {
            buffered.clear();
            connections.clear();
            if (linkState == LinkState.UP) {
                RedisMetricsUtil.reportLinksActive(context(), -1);
            }
            linkState = LinkState.CLOSED;
        }
    }

    private void releaseOnClose(Source source, String kind, int count) {
        countEvents(source, STAGE_SETTLED, OUTCOME_RELEASED, NONE, handlerName(), count);
        RedisMetricsUtil.reportInProgress(sourceContext(source), kind, -count);
    }

    @Override
    public synchronized void onRedisConnected(RedisChannelHandler<?, ?> connection) {
        if (enabled && linkState != LinkState.CLOSED) {
            connections.add(connection);
            linkState(true);
        }
    }

    // The entries in flight are not released: Redis keeps them pending for the consumer name, not for the connection,
    // and they can be acknowledged after a reconnect
    @Override
    public synchronized void onRedisDisconnected(RedisChannelHandler<?, ?> connection) {
        if (enabled && linkState != LinkState.CLOSED) {
            connections.remove(connection);
            linkState(!connections.isEmpty());
        }
    }

    private void linkState(boolean up) {
        if (up && linkState != LinkState.UP) {
            RedisMetricsUtil.reportLinksActive(context(), 1);
            linkState = LinkState.UP;
        } else if (!up && linkState == LinkState.UP) {
            RedisMetricsUtil.reportLinksActive(context(), -1);
            linkState = LinkState.DOWN;
        }
    }

    synchronized boolean isLinkUp() {
        return linkState == LinkState.UP;
    }

    synchronized int inflight(String stream, String group) {
        return inflight.size(source(stream, group));
    }

    /**
     * Adds the standard identity tags to the runtime's observer context of a Ballerina call, so the runtime's
     * own metrics for it can be filtered like the {@code event_*} metrics.
     */
    public void tagRuntimeContext(ObserverContext context, String destination) {
        if (!enabled || context == null) {
            return;
        }
        try {
            context.addTag(RedisEventObserverContext.TAG_MODULE, MODULE_REDIS);
            context.addTag(RedisEventObserverContext.TAG_PROTOCOL, PROTOCOL_REDIS);
            context.addTag(RedisEventObserverContext.TAG_TYPE, type);
            context.addTag(RedisEventObserverContext.TAG_DESTINATION_TEMPLATE,
                    destination != null && !destination.isEmpty() ? destination : NONE);
            String instanceUrl = RedisMetricsUtil.getInstanceUrl();
            if (instanceUrl != null) {
                context.addTag(RedisEventObserverContext.TAG_INSTANCE_URL, instanceUrl);
            }
        } catch (Throwable t) {
            log.debug("Failed to tag a Redis call", t);
        }
    }

    /**
     * Adds the standard identity tags to the client call that is running now. {@code destination} is a stream; it is
     * {@code null} for every other command, because the keys of a cache are unbounded. The server and the database are
     * added to the span only.
     */
    public void tagRuntimeCall(Environment env, String destination) {
        if (!enabled) {
            return;
        }
        try {
            ObserverContext context = ObserveUtils.getObserverContextOfCurrentFrame(env);
            tagRuntimeContext(context, destination);
            BSpan span = context == null ? null : context.getSpan();
            if (span != null) {
                span.addTags(serverTags());
            }
        } catch (Throwable t) {
            log.debug("Failed to tag a Redis call", t);
        }
    }

    Map<String, String> serverTags() {
        return Map.of(RedisEventObserverContext.TAG_SERVER_ADDRESS, serverAddress,
                RedisEventObserverContext.TAG_SERVER_PORT, serverPort,
                RedisEventObserverContext.TAG_DATABASE, database);
    }

    private void countEvents(Source source, String stage, String outcome, String reason, String handlerName,
                             long count) {
        RedisMetricsUtil.reportEventStage(sourceContext(source), stage, outcome, reason, handlerName, count);
    }

    private RedisEventObserverContext context() {
        return new RedisEventObserverContext(type, serverAddress, serverPort);
    }

    private RedisEventObserverContext context(String stream) {
        return new RedisEventObserverContext(type, serverAddress, serverPort, stream);
    }

    private RedisEventObserverContext sourceContext(Source source) {
        RedisEventObserverContext observerContext = context(source.stream());
        observerContext.addTag(RedisEventObserverContext.TAG_CONSUMER_GROUP, source.group());
        // A Redis stream has no partitions
        observerContext.addTag(RedisEventObserverContext.TAG_DESTINATION_PARTITION, NONE);
        return observerContext;
    }

    private static Source source(String stream, String group) {
        return new Source(stream, group == null || group.isEmpty() ? NONE : group);
    }

    /**
     * Returns the {@code error.type} tag value for a failure.
     */
    static String errorType(Throwable error) {
        if (error == null) {
            return NONE;
        }
        String name = error instanceof BError bError ? TypeUtils.getType(bError).getName()
                : error.getClass().getSimpleName();
        return name == null || name.isEmpty() ? OTHER_ERROR : name;
    }

    /**
     * Returns the streams, sorted and comma separated, for a {@code destination.template} that spans streams.
     */
    public static String destinationOf(Collection<String> streams) {
        return streams.isEmpty() ? NONE : String.join(",", new TreeSet<>(streams));
    }

    private static String normalize(String host) {
        String address = host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
        return address.toLowerCase(Locale.ROOT);
    }
}

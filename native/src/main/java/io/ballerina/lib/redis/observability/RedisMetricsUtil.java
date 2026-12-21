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

import io.ballerina.runtime.observability.ObserveUtils;
import io.ballerina.runtime.observability.metrics.DefaultMetricRegistry;
import io.ballerina.runtime.observability.metrics.Gauge;
import io.ballerina.runtime.observability.metrics.MetricId;
import io.ballerina.runtime.observability.metrics.MetricRegistry;
import io.ballerina.runtime.observability.metrics.StatisticConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetAddress;
import java.time.Duration;

/**
 * Reports the {@code event_*} metrics of the Redis connector.
 *
 * @since 3.6.0
 */
public final class RedisMetricsUtil {

    private static final Logger log = LoggerFactory.getLogger(RedisMetricsUtil.class);

    // No module prefix: the module is a tag, so one query spans every event connector
    private static final String[] METRIC_EVENTS = {
            "event_total", "Events finishing each stage of their lifecycle"};
    private static final String[] METRIC_EVENT_BYTES_TRANSFERRED = {
            "event_bytes_transferred_total", "Total payload bytes moved"};
    private static final String[] METRIC_INTERNAL_OPERATION_DURATION = {
            "event_internal_operation_duration_seconds", "Time taken by calls the connector makes on its own"};
    private static final String[] METRIC_INPROGRESS = {
            "event_inprogress", "Events taken from the source but not yet finished"};
    private static final String[] METRIC_LINKS_ACTIVE = {
            "event_links_active", "Links to the source that are currently up"};

    private static final StatisticConfig DURATION_STATISTIC_CONFIG = StatisticConfig.builder()
            .percentiles(0.5, 0.75, 0.9, 0.95, 0.99)
            .expiry(Duration.ofMinutes(5))
            .buckets(10)
            .build();
    // A gauge built with no statistic config is emitted as one series; the default config emits twelve
    private static final StatisticConfig[] NO_STATISTICS = new StatisticConfig[0];

    // Tag value for a key that does not apply, so every series of a metric has the same keys
    public static final String NONE = "none";
    public static final String OTHER_ERROR = "_OTHER";

    public static final String MODULE_REDIS = "redis";
    public static final String PROTOCOL_REDIS = "redis";
    public static final String TYPE_CLIENT = "client";
    public static final String TYPE_LISTENER = "listener";
    public static final String DESTINATION_KIND_STREAM = "stream";
    public static final String EVENT_TYPE_MESSAGE = "message";
    public static final String HANDLER_ON_STREAM_ENTRIES = "onStreamEntries";

    public static final String DIRECTION_INBOUND = "inbound";
    public static final String DIRECTION_OUTBOUND = "outbound";

    public static final String STAGE_RECEIVED = "received";
    public static final String STAGE_PUBLISHED = "published";
    public static final String STAGE_SETTLED = "settled";

    public static final String OUTCOME_SUCCESS = "success";
    public static final String OUTCOME_FAILURE = "failure";
    public static final String OUTCOME_SKIPPED = "skipped";
    public static final String OUTCOME_ACCEPTED = "accepted";
    public static final String OUTCOME_RELEASED = "released";

    public static final String REASON_ACK_FAILED = "ack_failed";
    public static final String REASON_LOCK_LOST = "lock_lost";

    public static final String INPROGRESS_BUFFERED = "buffered";
    public static final String INPROGRESS_INFLIGHT = "inflight";

    public static final String LINK_CONNECTION = "connection";

    public static final String OPERATION_POLL = "poll";
    public static final String OPERATION_CLAIM = "claim";
    public static final String OPERATION_ACK = "ack";

    // Resolved once, on first use, and safely published by class initialisation
    private static final class InstanceUrlHolder {
        static final String VALUE = resolve();

        private static String resolve() {
            try {
                return InetAddress.getLocalHost().getHostName();
            } catch (Exception e) {
                return null;
            }
        }
    }

    // Not kept in a field: a client can be created before the runtime replaces the registry that records nothing
    private static MetricRegistry registry() {
        return DefaultMetricRegistry.getInstance();
    }

    static String getInstanceUrl() {
        return InstanceUrlHolder.VALUE;
    }

    /**
     * Reports events finishing one lifecycle stage on {@code event_total}.
     */
    static void reportEventStage(RedisEventObserverContext observerContext, String stage, String outcome,
                                 String reason, String handlerName, long count) {
        if (!ObserveUtils.isMetricsEnabled() || count <= 0) {
            return;
        }
        try {
            observerContext.addTag(RedisEventObserverContext.TAG_EVENT_STAGE, stage);
            observerContext.addTag(RedisEventObserverContext.TAG_EVENT_OUTCOME, outcome);
            observerContext.addTag(RedisEventObserverContext.TAG_EVENT_OUTCOME_REASON, reason);
            observerContext.addTag(RedisEventObserverContext.TAG_HANDLER_NAME, handlerName);
            observerContext.addTag(RedisEventObserverContext.TAG_EVENT_TYPE, EVENT_TYPE_MESSAGE);
            // Redis has no bulk-load phase
            observerContext.addTag(RedisEventObserverContext.TAG_EVENT_BACKFILL, NONE);
            registry().counter(new MetricId(METRIC_EVENTS[0], METRIC_EVENTS[1], observerContext.getAllTags()))
                    .increment(count);
        } catch (Throwable t) {
            log.debug("Failed to report event stage metric", t);
        }
    }

    /**
     * Reports payload bytes moved on {@code event_bytes_transferred_total}.
     */
    static void reportBytesTransferred(RedisEventObserverContext observerContext, String direction, long bytes) {
        if (!ObserveUtils.isMetricsEnabled() || bytes <= 0) {
            return;
        }
        try {
            observerContext.addTag(RedisEventObserverContext.TAG_DIRECTION, direction);
            registry().counter(new MetricId(METRIC_EVENT_BYTES_TRANSFERRED[0], METRIC_EVENT_BYTES_TRANSFERRED[1],
                    observerContext.getAllTags())).increment(bytes);
        } catch (Throwable t) {
            log.debug("Failed to report bytes transferred metric", t);
        }
    }

    /**
     * Reports the time taken by a call the connector makes on its own, which the runtime does not time.
     */
    static void reportInternalOperationDuration(RedisEventObserverContext observerContext, String operationType,
                                                String errorType, double durationSecs) {
        if (!ObserveUtils.isMetricsEnabled()) {
            return;
        }
        try {
            observerContext.addTag(RedisEventObserverContext.TAG_OPERATION_TYPE, operationType);
            observerContext.addTag(RedisEventObserverContext.TAG_ERROR_TYPE, errorType);
            registry().gauge(new MetricId(METRIC_INTERNAL_OPERATION_DURATION[0],
                    METRIC_INTERNAL_OPERATION_DURATION[1], observerContext.getAllTags()), DURATION_STATISTIC_CONFIG)
                    .setValue(durationSecs);
        } catch (Throwable t) {
            log.debug("Failed to report internal operation duration metric", t);
        }
    }

    /**
     * Changes {@code event_links_active} by {@code delta}. 0 registers the series, so a client that never
     * connects reads 0.
     */
    static void reportLinksActive(RedisEventObserverContext observerContext, int delta) {
        if (!ObserveUtils.isMetricsEnabled()) {
            return;
        }
        try {
            observerContext.addTag(RedisEventObserverContext.TAG_LINK_KIND, LINK_CONNECTION);
            // A connection is to the server, not to one stream
            observerContext.addTag(RedisEventObserverContext.TAG_DESTINATION_TEMPLATE, NONE);
            change(registry().gauge(new MetricId(METRIC_LINKS_ACTIVE[0], METRIC_LINKS_ACTIVE[1],
                    observerContext.getAllTags()), NO_STATISTICS), delta);
        } catch (Throwable t) {
            log.debug("Failed to report links active metric", t);
        }
    }

    /**
     * Changes {@code event_inprogress} of one stream and group by {@code delta}. The series is shared by every
     * consumer of the group in this process, so it is changed rather than set.
     */
    static void reportInProgress(RedisEventObserverContext observerContext, String inprogressKind, int delta) {
        if (!ObserveUtils.isMetricsEnabled()) {
            return;
        }
        try {
            observerContext.addTag(RedisEventObserverContext.TAG_INPROGRESS_KIND, inprogressKind);
            change(registry().gauge(new MetricId(METRIC_INPROGRESS[0], METRIC_INPROGRESS[1],
                    observerContext.getAllTags()), NO_STATISTICS), delta);
        } catch (Throwable t) {
            log.debug("Failed to report in-progress metric", t);
        }
    }

    private static void change(Gauge gauge, int delta) {
        if (delta > 0) {
            gauge.increment(delta);
        } else if (delta < 0) {
            gauge.decrement(-delta);
        }
    }

    private RedisMetricsUtil() {
    }
}

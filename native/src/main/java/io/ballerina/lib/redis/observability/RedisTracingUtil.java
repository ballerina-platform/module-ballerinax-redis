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

import io.ballerina.runtime.api.Environment;
import io.ballerina.runtime.observability.ObservabilityConstants;
import io.ballerina.runtime.observability.ObserveUtils;
import io.ballerina.runtime.observability.ObserverContext;
import io.ballerina.runtime.observability.tracer.BSpan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Adds the Redis stream tags, links and trace context to the spans the Ballerina runtime starts. No public method of
 * this class throws.
 *
 * @since 3.6.0
 */
public final class RedisTracingUtil {

    static final int MAX_SPAN_LINKS = 128;

    private static final Logger log = LoggerFactory.getLogger(RedisTracingUtil.class);

    /**
     * Returns the observer context of the client call that is running now, or {@code null} when tracing is off or the
     * call is not observed. A new context is not created: one without a span becomes the parent of the next observed
     * call on the strand, which then fails to start.
     */
    public static ObserverContext observedContext(Environment env) {
        try {
            return ObserveUtils.isTracingEnabled() ? ObserveUtils.getObserverContextOfCurrentFrame(env) : null;
        } catch (Throwable t) {
            log.debug("Failed to get the observer context of a Redis call", t);
            return null;
        }
    }

    /**
     * Tags the span of an add, and adds its trace context to the fields of the entry.
     */
    public static void traceAdd(ObserverContext context, RedisEventObserver observer, String stream,
                                Map<String, String> fields) {
        BSpan span = spanOf(context);
        if (span == null) {
            return;
        }
        try {
            Map<String, String> tags = eventSpanTags(observer, stream);
            tags.put(RedisEventObserverContext.TAG_EVENT_SIZE, String.valueOf(RedisStreamEntry.sizeOf(fields)));
            span.addTags(tags);
            injectTraceContext(span.extractContextAsHttpHeaders(), fields);
        } catch (Throwable t) {
            log.debug("Failed to trace a Redis stream add", t);
        }
    }

    // A traceparent the application set wins, and then a tracestate of this span would belong to another trace.
    static void injectTraceContext(Map<String, String> traceContext, Map<String, String> fields) {
        if (fields.containsKey(RedisStreamEntry.TRACEPARENT)
                || !traceContext.containsKey(RedisStreamEntry.TRACEPARENT)) {
            return;
        }
        for (String name : RedisStreamEntry.TRACE_FIELDS) {
            String value = traceContext.get(name);
            if (value != null && !value.isEmpty()) {
                fields.putIfAbsent(name, value);
            }
        }
    }

    /**
     * Tags the span of an add with the ID Redis gave the entry.
     */
    public static void tagAdded(ObserverContext context, String id) {
        BSpan span = spanOf(context);
        if (span == null || id == null) {
            return;
        }
        try {
            span.addTag(RedisEventObserverContext.TAG_EVENT_POSITION, id);
        } catch (Throwable t) {
            log.debug("Failed to tag the span of a Redis stream add", t);
        }
    }

    /**
     * Tags the span of a client read and links it to the producers of the entries. The span already has a parent, the
     * code that called the client, so even a single producer is a link.
     */
    public static void traceClientReceive(ObserverContext context, RedisEventObserver observer, String group,
                                          List<RedisStreamEntry> entries) {
        BSpan span = spanOf(context);
        if (span == null || entries.isEmpty()) {
            return;
        }
        try {
            span.addTags(receiveTags(observer, group, entries));
            producerLinks(entries).forEach(link -> link.addTo(span));
            rememberReceiver(span, observer, group, entries);
        } catch (Throwable t) {
            log.debug("Failed to trace a Redis stream read", t);
        }
    }

    static void traceListenerReceive(BSpan span, RedisEventObserver observer, String group,
                                     List<RedisStreamEntry> entries) {
        try {
            Map<String, String> tags = receiveTags(observer, group, entries);
            tags.put(RedisEventObserverContext.TAG_HANDLER_NAME, RedisMetricsUtil.HANDLER_ON_STREAM_ENTRIES);
            span.addTags(tags);
            // One entry is the parent of the handler span; several entries cannot all be parents, so they are links
            if (entries.size() > 1) {
                producerLinks(entries).forEach(link -> link.addTo(span));
            }
            rememberReceiver(span, observer, group, entries);
        } catch (Throwable t) {
            log.debug("Failed to trace a Redis listener dispatch", t);
        }
    }

    /**
     * Tags the span of an acknowledgement and links it to the spans that received the entries.
     */
    public static void traceAcknowledge(ObserverContext context, RedisEventObserver observer, String stream,
                                        String group, long acknowledged, List<Map<String, String>> receivedIn) {
        BSpan span = spanOf(context);
        if (span == null) {
            return;
        }
        try {
            Map<String, String> tags = eventSpanTags(observer, stream);
            tags.put(RedisEventObserverContext.TAG_CONSUMER_GROUP, group);
            tags.put(RedisEventObserverContext.TAG_EVENT_BATCH_SIZE, String.valueOf(acknowledged));
            // Nothing was settled when none of the entries was pending
            if (acknowledged > 0) {
                tags.put(RedisEventObserverContext.TAG_EVENT_STAGE, RedisMetricsUtil.STAGE_SETTLED);
                tags.put(RedisEventObserverContext.TAG_EVENT_OUTCOME, RedisMetricsUtil.OUTCOME_ACCEPTED);
            }
            span.addTags(tags);
            // No link to the handler the acknowledgement runs in: it is already the parent
            BSpan parent = spanOf(context.getParent());
            receiveLinks(stream, receivedIn, parent == null ? Map.of() : parent.extractContextAsHttpHeaders())
                    .forEach(link -> link.addTo(span));
        } catch (Throwable t) {
            log.debug("Failed to trace a Redis stream acknowledgement", t);
        }
    }

    /**
     * Returns the strand properties that make the runtime observe a handler call as the delivery of these entries, or
     * {@code null} when observability is off.
     */
    public static Map<String, Object> createStrandProperties(RedisEventObserver observer, String stream, String group,
                                                             List<RedisStreamEntry> entries) {
        try {
            boolean tracingEnabled = ObserveUtils.isTracingEnabled();
            if (!tracingEnabled && !ObserveUtils.isMetricsEnabled()) {
                return null;
            }
            ObserverContext observerContext = tracingEnabled && !entries.isEmpty()
                    ? new RedisEntriesObserverContext(observer, group, entries) : new ObserverContext();
            observer.tagRuntimeContext(observerContext, stream);
            Map<String, Object> properties = new HashMap<>();
            properties.put(ObservabilityConstants.KEY_OBSERVER_CONTEXT, observerContext);
            return properties;
        } catch (Throwable t) {
            log.debug("Failed to create the observer context of a Redis listener dispatch", t);
            return null;
        }
    }

    // One link per span that received acknowledged entries, except the parent of the acknowledgement.
    static List<RedisSpanLink> receiveLinks(String stream, List<Map<String, String>> receivedIn,
                                            Map<String, String> parentContext) {
        Map<String, Map<String, String>> contexts = new LinkedHashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (Map<String, String> traceContext : receivedIn) {
            String spanId = RedisSpanLink.spanIdOf(traceContext);
            if (spanId != null) {
                contexts.putIfAbsent(spanId, traceContext);
                counts.merge(spanId, 1, Integer::sum);
            }
        }
        contexts.remove(RedisSpanLink.spanIdOf(parentContext));
        List<RedisSpanLink> links = new ArrayList<>();
        contexts.entrySet().stream().limit(MAX_SPAN_LINKS).forEach(entry -> links.add(new RedisSpanLink(
                entry.getValue(), Map.of(RedisEventObserverContext.TAG_DESTINATION_NAME, stream,
                RedisEventObserverContext.TAG_EVENT_BATCH_SIZE, String.valueOf(counts.get(entry.getKey()))))));
        return links;
    }

    // One link per entry that carries the trace context of its producer.
    static List<RedisSpanLink> producerLinks(List<RedisStreamEntry> entries) {
        return entries.stream().filter(entry -> !entry.traceContext().isEmpty()).limit(MAX_SPAN_LINKS)
                .map(entry -> new RedisSpanLink(entry.traceContext(), Map.of(
                        RedisEventObserverContext.TAG_DESTINATION_NAME, entry.stream(),
                        RedisEventObserverContext.TAG_EVENT_POSITION, entry.id())))
                .toList();
    }

    private static void rememberReceiver(BSpan span, RedisEventObserver observer, String group,
                                         List<RedisStreamEntry> entries) {
        // Entries read without a group are never acknowledged
        if (group == null) {
            return;
        }
        Map<String, String> traceContext = span.extractContextAsHttpHeaders();
        for (RedisStreamEntry entry : entries) {
            observer.receivedIn(entry.stream(), group, entry.id(), traceContext);
        }
    }

    static Map<String, String> receiveTags(RedisEventObserver observer, String group,
                                           List<RedisStreamEntry> entries) {
        Map<String, String> tags = eventSpanTags(observer,
                RedisEventObserver.destinationOf(entries.stream().map(RedisStreamEntry::stream).toList()));
        tags.put(RedisEventObserverContext.TAG_CONSUMER_GROUP, group == null ? RedisMetricsUtil.NONE : group);
        tags.put(RedisEventObserverContext.TAG_EVENT_BATCH_SIZE, String.valueOf(entries.size()));
        if (entries.size() == 1) {
            RedisStreamEntry entry = entries.get(0);
            tags.put(RedisEventObserverContext.TAG_EVENT_POSITION, entry.id());
            tags.put(RedisEventObserverContext.TAG_EVENT_SIZE, String.valueOf(entry.size()));
            tags.put(RedisEventObserverContext.TAG_EVENT_CREATED, entry.created());
        }
        return tags;
    }

    private static Map<String, String> eventSpanTags(RedisEventObserver observer, String destination) {
        Map<String, String> tags = new HashMap<>();
        tags.put(RedisEventObserverContext.TAG_MODULE, RedisMetricsUtil.MODULE_REDIS);
        tags.put(RedisEventObserverContext.TAG_PROTOCOL, RedisMetricsUtil.PROTOCOL_REDIS);
        tags.put(RedisEventObserverContext.TAG_TYPE, observer.getType());
        tags.put(RedisEventObserverContext.TAG_DESTINATION_TEMPLATE, destination);
        tags.put(RedisEventObserverContext.TAG_DESTINATION_NAME, destination);
        tags.put(RedisEventObserverContext.TAG_DESTINATION_KIND, RedisMetricsUtil.DESTINATION_KIND_STREAM);
        tags.put(RedisEventObserverContext.TAG_EVENT_TYPE, RedisMetricsUtil.EVENT_TYPE_MESSAGE);
        tags.put(RedisEventObserverContext.TAG_SERVER_ADDRESS, observer.getServerAddress());
        tags.put(RedisEventObserverContext.TAG_SERVER_PORT, observer.getServerPort());
        return tags;
    }

    private static BSpan spanOf(ObserverContext observerContext) {
        return observerContext == null ? null : observerContext.getSpan();
    }

    private RedisTracingUtil() {
    }
}

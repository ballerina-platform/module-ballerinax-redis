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

import io.ballerina.runtime.observability.ObservabilityConstants;
import io.ballerina.runtime.observability.ObserverContext;
import io.lettuce.core.StreamMessage;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Tests how the trace context travels in an entry, and the span tags and links. The Ballerina tests check the spans.
 */
public class RedisTracingUtilTest {

    private static final String STREAM = "orders";
    private static final String TRACEPARENT = "traceparent";
    private static final String TRACESTATE = "tracestate";
    private static final String ADD_SPAN = "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01";
    private static final String READ_SPAN = "00-0af7651916cd43dd8448eb211c80319c-00f067aa0ba902b7-01";

    private static RedisStreamEntry entry(String id, Map<String, String> fields) {
        return RedisStreamEntry.from(new StreamMessage<>(STREAM, id, fields));
    }

    private static RedisEventObserver observer() {
        return new RedisEventObserver(true, RedisMetricsUtil.TYPE_CLIENT, null);
    }

    @Test
    public void testInjectedTraceContext() {
        Map<String, String> fields = new HashMap<>(Map.of("item", "book"));
        RedisTracingUtil.injectTraceContext(
                Map.of(TRACEPARENT, ADD_SPAN, TRACESTATE, "vendor=1", "baggage", "user=1"), fields);
        Assert.assertEquals(fields, Map.of("item", "book", TRACEPARENT, ADD_SPAN, TRACESTATE, "vendor=1"));

        RedisStreamEntry received = entry("1700000000000-1", fields);
        Assert.assertEquals(received.fields(), Map.of("item", "book"), "the application sees the trace context");
        Assert.assertEquals(received.traceContext(), Map.of(TRACEPARENT, ADD_SPAN, TRACESTATE, "vendor=1"));
        Assert.assertEquals(received.size(), 8);
        Assert.assertEquals(received.created(), "1700000000000");
        Assert.assertFalse(received.deleted());
    }

    @Test
    public void testTraceContextOfTheApplicationWins() {
        Map<String, String> fields = new HashMap<>(Map.of(TRACEPARENT, READ_SPAN));
        RedisTracingUtil.injectTraceContext(Map.of(TRACEPARENT, ADD_SPAN, TRACESTATE, "vendor=1"), fields);
        Assert.assertEquals(fields, Map.of(TRACEPARENT, READ_SPAN));

        fields = new HashMap<>(Map.of("item", "book"));
        RedisTracingUtil.injectTraceContext(Map.of(TRACEPARENT, ADD_SPAN, TRACESTATE, ""), fields);
        Assert.assertEquals(fields, Map.of("item", "book", TRACEPARENT, ADD_SPAN));
        fields = new HashMap<>(Map.of("item", "book"));
        RedisTracingUtil.injectTraceContext(Map.of(), fields);
        Assert.assertEquals(fields, Map.of("item", "book"));
    }

    @Test
    public void testFieldsWithoutATraceparentAreLeftAlone() {
        RedisStreamEntry received = entry("1-1", Map.of(TRACESTATE, "Texas", "baggage", "2 bags"));
        Assert.assertEquals(received.fields(), Map.of(TRACESTATE, "Texas", "baggage", "2 bags"));
        Assert.assertTrue(received.traceContext().isEmpty());
    }

    @Test
    public void testDeletedEntry() {
        Assert.assertTrue(entry("1-1", null).deleted());
        Assert.assertTrue(entry("1-1", Map.of()).deleted());
        // An entry that has only a trace context has not been deleted
        Assert.assertFalse(entry("1-1", Map.of(TRACEPARENT, ADD_SPAN)).deleted());
        Assert.assertEquals(entry("7", Map.of()).created(), "7");
    }

    @Test
    public void testReceiveTags() {
        List<RedisStreamEntry> one = List.of(entry("5-1", Map.of("item", "book")));
        Map<String, String> tags = RedisTracingUtil.receiveTags(observer(), "billing", one);
        Assert.assertEquals(tags.get("event.position"), "5-1");
        Assert.assertEquals(tags.get("event.created"), "5");
        Assert.assertEquals(tags.get("event.size"), "8");
        Assert.assertEquals(tags.get("event.batch_size"), "1");
        Assert.assertEquals(tags.get("consumer.group"), "billing");
        Assert.assertEquals(tags.get("destination.name"), STREAM);

        tags = RedisTracingUtil.receiveTags(observer(), null, List.of(one.get(0), one.get(0)));
        Assert.assertEquals(tags.get("event.batch_size"), "2");
        Assert.assertEquals(tags.get("consumer.group"), "none");
        Assert.assertFalse(tags.containsKey("event.position"));
    }

    @Test
    public void testLinksToTheProducersAreCapped() {
        List<RedisStreamEntry> entries = IntStream.range(0, RedisTracingUtil.MAX_SPAN_LINKS + 10)
                .mapToObj(i -> entry(i + "-0", i == 0 ? Map.of("item", "book") : Map.of(TRACEPARENT, ADD_SPAN)))
                .toList();
        List<RedisSpanLink> links = RedisTracingUtil.producerLinks(entries);
        Assert.assertEquals(links.size(), RedisTracingUtil.MAX_SPAN_LINKS);
        // The first entry carries no trace context, so there is nothing to link to
        Assert.assertEquals(links.get(0).attributes(), Map.of("destination.name", STREAM, "event.position", "1-0"));
        Assert.assertEquals(links.get(0).traceContext(), Map.of(TRACEPARENT, ADD_SPAN));
    }

    @Test
    public void testLinksToTheReceivingSpans() {
        List<Map<String, String>> receivedIn = List.of(Map.of(TRACEPARENT, READ_SPAN), Map.of(),
                Map.of(TRACEPARENT, READ_SPAN), Map.of(TRACEPARENT, ADD_SPAN), Map.of(TRACEPARENT, "malformed"));
        List<RedisSpanLink> links = RedisTracingUtil.receiveLinks(STREAM, receivedIn, Map.of());
        Assert.assertEquals(links.size(), 2);
        Assert.assertEquals(links.get(0).attributes(), Map.of("destination.name", STREAM, "event.batch_size", "2"));

        // The handler an acknowledgement runs in is its parent, not a link
        links = RedisTracingUtil.receiveLinks(STREAM, receivedIn, Map.of(TRACEPARENT, READ_SPAN));
        Assert.assertEquals(links.size(), 1);
        Assert.assertEquals(links.get(0).traceContext(), Map.of(TRACEPARENT, ADD_SPAN));
    }

    @Test
    public void testOnlyOneEntryIsAParent() {
        RedisStreamEntry traced = entry("1-0", Map.of(TRACEPARENT, ADD_SPAN));
        Assert.assertEquals(new RedisEntriesObserverContext(observer(), "billing", List.of(traced))
                .getProperty(ObservabilityConstants.PROPERTY_TRACE_PROPERTIES), Map.of(TRACEPARENT, ADD_SPAN));
        Assert.assertNull(new RedisEntriesObserverContext(observer(), "billing", List.of(traced, traced))
                .getProperty(ObservabilityConstants.PROPERTY_TRACE_PROPERTIES));
        Assert.assertNull(new RedisEntriesObserverContext(observer(), "billing",
                List.of(entry("1-0", Map.of("item", "book"))))
                .getProperty(ObservabilityConstants.PROPERTY_TRACE_PROPERTIES));
    }

    @Test
    public void testTracingCallsDoNothingWithoutASpan() {
        Map<String, String> fields = new HashMap<>(Map.of("item", "book"));
        List<RedisStreamEntry> entries = List.of(entry("1-0", fields));
        for (ObserverContext context : new ObserverContext[]{null, new ObserverContext()}) {
            RedisTracingUtil.traceAdd(context, observer(), STREAM, fields);
            RedisTracingUtil.tagAdded(context, "1-0");
            RedisTracingUtil.traceClientReceive(context, observer(), "billing", entries);
            RedisTracingUtil.traceAcknowledge(context, observer(), STREAM, "billing", 1, List.of());
        }
        Assert.assertEquals(fields, Map.of("item", "book"));
        // Tracing is off in these tests
        Assert.assertNull(RedisTracingUtil.observedContext(null));
        Assert.assertNull(RedisTracingUtil.createStrandProperties(observer(), STREAM, "billing", entries));
    }
}

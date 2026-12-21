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
import io.ballerina.runtime.observability.ObserverContext;
import io.lettuce.core.RedisChannelHandler;
import io.lettuce.core.RedisChannelWriter;
import io.lettuce.core.RedisURI;
import io.lettuce.core.resource.ClientResources;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Tests the state the metrics are derived from. Metrics are off here, so the Ballerina tests check what is reported.
 */
public class RedisEventObserverTest {

    private static final String STREAM = "orders";
    private static final String GROUP = "billing";
    private static final Source SOURCE = new Source(STREAM, GROUP);
    private static final Map<String, String> TRACE = Map.of("traceparent",
            "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01");

    private static RedisEventObserver observer(String uri) {
        return new RedisEventObserver(true, RedisMetricsUtil.TYPE_CLIENT, uri == null ? null : RedisURI.create(uri));
    }

    private static List<String> ids(int count) {
        return IntStream.range(0, count).mapToObj(i -> i + "-0").toList();
    }

    private static RedisChannelHandler<?, ?> connection(ClientResources resources) {
        RedisChannelWriter writer = (RedisChannelWriter) Proxy.newProxyInstance(
                RedisChannelWriter.class.getClassLoader(), new Class<?>[]{RedisChannelWriter.class},
                (proxy, method, args) -> "getClientResources".equals(method.getName()) ? resources : null);
        return new RedisChannelHandler<String, String>(writer, Duration.ofSeconds(1)) { };
    }

    @Test
    public void testServerOfTheConnection() {
        RedisEventObserver observer = observer("redis://user:secret@Cache.Example.com:7000/2");
        Assert.assertEquals(observer.getServerAddress(), "cache.example.com");
        Assert.assertEquals(observer.getServerPort(), "7000");
        Assert.assertEquals(observer.serverTags(),
                Map.of("server.address", "cache.example.com", "server.port", "7000", "db.namespace", "2"));
        Assert.assertEquals(observer("redis://localhost").getServerPort(), "6379");
        Assert.assertEquals(observer(null).getServerAddress(), "none");
        Assert.assertEquals(observer(null).getServerPort(), "none");
        // A Unix domain socket has no host
        Assert.assertEquals(observer("redis-socket:///tmp/redis").getServerAddress(), "none");
    }

    @Test
    public void testIpv6ServerHasNoBrackets() {
        RedisEventObserver observer = new RedisEventObserver(true, RedisMetricsUtil.TYPE_CLIENT,
                RedisURI.create("[::1]", 6379));
        Assert.assertEquals(observer.getServerAddress(), "::1");
    }

    @Test
    public void testAcknowledgementSettlesOnlyTheGivenEntries() {
        RedisEventObserver observer = observer("redis://localhost");
        observer.delivered(STREAM, GROUP, List.of("1-0", "2-0", "3-0"));
        observer.receivedIn(STREAM, GROUP, "2-0", TRACE);
        Assert.assertEquals(observer.inflight(STREAM, GROUP), 3);

        Assert.assertEquals(observer.acknowledged(STREAM, GROUP, List.of("2-0"), 1), List.of(TRACE));
        Assert.assertEquals(observer.inflight(STREAM, GROUP), 2);
        Assert.assertTrue(observer.acknowledged(STREAM, GROUP, List.of("2-0"), 0).isEmpty(), "settled twice");
        Assert.assertEquals(observer.inflight(STREAM, "another group"), 0);

        observer.released(STREAM, GROUP, List.of("1-0", "3-0"), RedisMetricsUtil.NONE);
        Assert.assertEquals(observer.inflight(STREAM, GROUP), 0);
    }

    @Test
    public void testRedeliveredEntryIsInFlightOnce() {
        RedisEventObserver observer = observer("redis://localhost");
        observer.delivered(STREAM, GROUP, List.of("1-0"));
        observer.delivered(STREAM, GROUP, List.of("1-0", "2-0"));
        Assert.assertEquals(observer.inflight(STREAM, GROUP), 2);
    }

    @Test
    public void testNothingIsSettledAfterTheClose() {
        RedisEventObserver observer = observer("redis://localhost");
        observer.delivered(STREAM, GROUP, List.of("1-0"));
        observer.receivedIn(STREAM, GROUP, "1-0", TRACE);
        observer.closed();
        Assert.assertEquals(observer.inflight(STREAM, GROUP), 0);

        Assert.assertTrue(observer.acknowledged(STREAM, GROUP, List.of("1-0"), 1).isEmpty());
        observer.buffered(STREAM, GROUP, 1);
        observer.delivered(STREAM, GROUP, List.of("2-0"));
        Assert.assertEquals(observer.inflight(STREAM, GROUP), 0, "tracked after the close");
        observer.closed();
    }

    @Test
    public void testLinkIsUpWhileAnyConnectionIs() {
        ClientResources resources = ClientResources.create();
        RedisEventObserver observer = observer("redis://localhost");
        RedisChannelHandler<?, ?> first = connection(resources);
        RedisChannelHandler<?, ?> second = connection(resources);
        Assert.assertFalse(observer.isLinkUp());
        observer.onRedisDisconnected(first);
        Assert.assertFalse(observer.isLinkUp());

        observer.onRedisConnected(first);
        observer.onRedisConnected(second);
        observer.onRedisDisconnected(first);
        Assert.assertTrue(observer.isLinkUp());
        observer.onRedisDisconnected(second);
        Assert.assertFalse(observer.isLinkUp());
        observer.onRedisConnected(first);
        Assert.assertTrue(observer.isLinkUp());

        observer.closed();
        // Lettuce connects again after the server closes the connection of a client that has quit
        observer.onRedisConnected(first);
        Assert.assertFalse(observer.isLinkUp(), "the link of a closed client is up");
        resources.shutdown();
    }

    @Test
    public void testDisabledObserverRecordsAndTagsNothing() {
        RedisEventObserver observer = RedisEventObserver.of(null);
        observer.published(STREAM, 1, true);
        observer.received(GROUP, List.of());
        observer.skipped(STREAM, GROUP, 1);
        observer.buffered(STREAM, GROUP, 1);
        observer.delivered(STREAM, GROUP, List.of("1-0"));
        observer.deliveredWithoutAck(STREAM, GROUP, 1);
        observer.released(STREAM, GROUP, List.of("1-0"), RedisMetricsUtil.NONE);
        observer.internalOperation(RedisMetricsUtil.OPERATION_POLL, STREAM, 0, null);
        observer.onRedisConnected(null);
        observer.tagRuntimeCall(null, STREAM);
        ObserverContext context = new ObserverContext();
        observer.tagRuntimeContext(context, STREAM);
        observer.closed();
        Assert.assertEquals(observer.inflight(STREAM, GROUP), 0);
        Assert.assertTrue(context.getAllTags().isEmpty());
        Assert.assertFalse(observer.isLinkUp());
    }

    @Test
    public void testRuntimeCallTags() {
        ObserverContext context = new ObserverContext();
        observer("redis://localhost").tagRuntimeContext(context, null);
        Assert.assertEquals(context.getTag("module").getValue(), "redis");
        Assert.assertEquals(context.getTag("protocol").getValue(), "redis");
        Assert.assertEquals(context.getTag("type").getValue(), "client");
        Assert.assertEquals(context.getTag("destination.template").getValue(), "none");
    }

    @Test
    public void testErrorType() {
        Assert.assertEquals(RedisEventObserver.errorType(null), "none");
        Assert.assertEquals(RedisEventObserver.errorType(new IllegalStateException()), "IllegalStateException");
        Assert.assertEquals(RedisEventObserver.errorType(new RuntimeException() { }), "_OTHER");
    }

    @Test
    public void testDestinationOfSeveralStreams() {
        Assert.assertEquals(RedisEventObserver.destinationOf(List.of("b", "a", "b")), "a,b");
        Assert.assertEquals(RedisEventObserver.destinationOf(List.of()), "none");
    }

    @Test
    public void testEntriesPastTheLimitAreOnlyCounted() {
        RedisInflightEntries entries = new RedisInflightEntries();
        List<String> ids = ids(RedisInflightEntries.MAX_TRACKED_ENTRIES + 3);
        Assert.assertEquals(entries.add(SOURCE, ids), 0);
        Assert.assertEquals(entries.size(SOURCE), ids.size());

        List<String> last = ids.subList(ids.size() - 4, ids.size());
        entries.receivedIn(SOURCE, last.get(0), TRACE);
        entries.receivedIn(SOURCE, last.get(3), TRACE);
        Removed removed = entries.remove(SOURCE, last, 4);
        Assert.assertEquals(removed.size(), 4);
        Assert.assertEquals(removed.tracked(), 1);
        Assert.assertEquals(removed.receivedIn(), List.of(TRACE));
        Assert.assertEquals(entries.size(SOURCE), RedisInflightEntries.MAX_TRACKED_ENTRIES - 1);

        // There is room for one more
        entries.add(SOURCE, List.of("new-0"));
        Assert.assertEquals(entries.remove(SOURCE, List.of("new-0"), 1).tracked(), 1);
        Assert.assertEquals(entries.clear(), Map.of(SOURCE, RedisInflightEntries.MAX_TRACKED_ENTRIES - 1));
        Assert.assertEquals(entries.size(SOURCE), 0);
    }
}

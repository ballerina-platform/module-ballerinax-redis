// Copyright (c) 2026 WSO2 LLC. (http://www.wso2.org)
//
// WSO2 LLC. licenses this file to you under the Apache License,
// Version 2.0 (the "License"); you may not use this file except
// in compliance with the License.
// You may obtain a copy of the License at
//
// http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing,
// software distributed under the License is distributed on an
// "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
// KIND, either express or implied.  See the License for the
// specific language governing permissions and limitations
// under the License.

import ballerina/lang.runtime;
import ballerina/observe;
import ballerina/observe.mockextension;
import ballerina/test;

// Observability is turned on for the tests in tests/Config.toml, which the build copies from
// tests/resources/config-test.toml. Each test here uses its own streams, so the series and spans it checks are its own.
// The mock tracer propagates no trace context, so which span is the parent of which, and the span links, can only be
// checked with a real tracer.

const string OBS_GROUP = "observability";
// Tests that read the mock tracer's spans. The mock tracer cannot return spans in a GraalVM native image, so the
// build leaves this group out of GraalVM test runs.
const string OBS_SPAN_GROUP = "observability-spans";

const string OBS_CLIENT_STREAM = "obs-client-stream";
const string OBS_CLAIM_STREAM = "obs-claim-stream";
const string OBS_LISTENER_STREAM = "obs-listener-stream";
const string OBS_MANUAL_STREAM = "obs-manual-stream";
const string OBS_FAILURE_STREAM = "obs-failure-stream";
const string OBS_STOP_STREAM = "obs-stop-stream";
const string OBS_HANDLER = "onStreamEntries";
const string OBS_TRACEPARENT = "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01";

final string obsServerPort = clusterMode ? "7000" : "6379";

// The tag keys of each event_* metric, from the observability design
final readonly & map<string[]> OBS_TAG_KEYS = {
    "event_total": ["module", "protocol", "type", "server.address", "server.port", "destination.template",
        "destination.kind", "consumer.group", "destination.partition", "event.stage", "event.outcome",
        "event.outcome_reason", "handler.name", "event.type", "event.backfill"],
    "event_bytes_transferred_total": ["module", "protocol", "type", "server.address", "server.port",
        "destination.template", "destination.kind", "direction"],
    "event_internal_operation_duration_seconds": ["module", "protocol", "type", "server.address", "server.port",
        "destination.template", "destination.kind", "operation.type", "error.type"],
    "event_inprogress": ["module", "protocol", "type", "server.address", "server.port", "destination.template",
        "destination.kind", "consumer.group", "destination.partition", "inprogress.kind"],
    "event_links_active": ["module", "protocol", "type", "server.address", "server.port", "destination.template",
        "link.kind"]
};

// Tags whose values are unbounded: spans only
final readonly & string[] OBS_EVENT_SCOPED_TAGS = ["event.position", "event.created", "event.size", "event.batch_size",
    "destination.name", "db.namespace"];

function obsHasTags(map<string> actual, map<string> expected) returns boolean {
    foreach [string, string] [key, value] in expected.entries() {
        if actual[key] != value {
            return false;
        }
    }
    return true;
}

function obsMetrics(string name, map<string> tags) returns observe:Metric[] =>
    from observe:Metric metric in observe:getAllMetrics()
    where metric.name == name && obsHasTags(metric.tags, tags)
    select metric;

function obsMetricValue(string name, map<string> tags) returns float {
    float total = 0;
    foreach observe:Metric metric in obsMetrics(name, tags) {
        int|float value = metric.value;
        total += value is int ? <float>value : value;
    }
    return total;
}

// The event_total count of one stage of a stream's entries
function obsEvents(string key, string stage, string outcome, string reason = "none", string group = STREAM_GROUP,
        string handlerName = "none", string 'type = "client") returns int =>
    <int>obsMetricValue("event_total", {
        "module": "redis",
        "protocol": "redis",
        "type": 'type,
        "server.address": "localhost",
        "server.port": obsServerPort,
        "destination.template": key,
        "destination.kind": "stream",
        "consumer.group": group,
        "destination.partition": "none",
        "event.stage": stage,
        "event.outcome": outcome,
        "event.outcome_reason": reason,
        "handler.name": handlerName,
        "event.type": "message",
        "event.backfill": "none"
    });

function obsSettledByListener(string key, string outcome, string reason = "none") returns int =>
    obsEvents(key, "settled", outcome, reason, handlerName = OBS_HANDLER, 'type = "listener");

function obsInProgress(string key, string kind) returns float => obsMetricValue("event_inprogress", {
    "destination.template": key,
    "consumer.group": STREAM_GROUP,
    "inprogress.kind": kind
});

function obsBytes(string key, string direction) returns float => obsMetricValue("event_bytes_transferred_total", {
    "destination.template": key,
    "direction": direction
});

function obsLinksActive(string 'type, string port = obsServerPort) returns float =>
    obsMetricValue("event_links_active", {
        "module": "redis",
        "type": 'type,
        "server.address": "localhost",
        "server.port": port,
        "destination.template": "none",
        "link.kind": "connection"
    });

function obsOperationTimed(string key, string operation, string errorType) returns boolean =>
    obsMetrics("event_internal_operation_duration_seconds", {
        "type": "listener",
        "destination.template": key,
        "operation.type": operation,
        "error.type": errorType
    }).length() == 1;

// The mock tracer keeps the spans per service. The calls a test function makes are spans of the default service,
// and the runtime names the services of this package ballerinax_redis_svc_<N>, also in the names of the handler spans.
function obsSpansOf(string operationName, map<string> tags) returns mockextension:Span[] {
    mockextension:Span[] spans = mockextension:getFinishedSpans("Ballerina");
    foreach int i in 0 ..< 100 {
        spans.push(...mockextension:getFinishedSpans(string `ballerinax_redis_svc_${i}`));
    }
    return spans.filter(span => (span.operationName == operationName || span.operationName.endsWith(":" + operationName))
            && obsHasTags(span.tags, tags));
}

function obsConnection() returns ConnectionParams => {host: "localhost", port: clusterMode ? 7000 : 6379};

@test:Config {
    groups: ["standalone", "cluster", OBS_GROUP]
}
function testObservedClient() returns error? {
    string key = OBS_CLIENT_STREAM;
    _ = check redis->del([key]);
    float linksBefore = obsLinksActive("client");
    Client observed = check new (connection = obsConnection(), isClusterConnection = clusterMode);
    test:assertEquals(obsLinksActive("client"), linksBefore + 1.0, "the link is not up");
    check observed->xGroupCreate(key, STREAM_GROUP);

    string[] ids = [];
    foreach int i in 0 ..< 4 {
        string id = check observed->xAdd(key, {"n": i.toString()});
        ids.push(id);
    }
    string|Error failed = observed->xAdd(key, {"n": "4"}, id = "1-1");
    test:assertTrue(failed is Error);
    test:assertEquals(obsEvents(key, "published", "success", group = "none"), 4);
    test:assertEquals(obsEvents(key, "published", "failure", group = "none"), 1);
    // Every entry has a field name and a value of one byte each, and the trace context does not count
    test:assertEquals(obsBytes(key, "outbound"), 8.0);

    StreamEntry[] entries = check observed->xReadGroup(STREAM_GROUP, "first", [key], count = 3);
    test:assertEquals(entries.length(), 3);
    // The trace context is not mixed with the fields of the application
    test:assertEquals(entries[0].fields, {"n": "0"});
    test:assertEquals(obsEvents(key, "received", "success"), 3);
    test:assertEquals(obsBytes(key, "inbound"), 6.0);
    test:assertEquals(obsInProgress(key, "inflight"), 3.0);

    int acknowledged = check observed->xAck(key, STREAM_GROUP, [ids[0], ids[1]]);
    test:assertEquals(acknowledged, 2);
    // The same entry again is not settled twice
    acknowledged = check observed->xAck(key, STREAM_GROUP, [ids[0]]);
    test:assertEquals(acknowledged, 0);
    test:assertEquals(obsEvents(key, "settled", "accepted"), 2);
    test:assertEquals(obsInProgress(key, "inflight"), 1.0);

    // An entry read again went back to Redis in between
    entries = check observed->xReadGroup(STREAM_GROUP, "first", [key], pending = true);
    test:assertEquals(entries.length(), 1);
    test:assertEquals(obsEvents(key, "received", "success"), 4);
    test:assertEquals(obsEvents(key, "settled", "released"), 1);
    test:assertEquals(obsInProgress(key, "inflight"), 1.0);

    // Without acknowledgement, an entry is settled when it is read
    entries = check observed->xReadGroup(STREAM_GROUP, "first", [key], noAck = true);
    test:assertEquals(entries.length(), 1);
    test:assertEquals(obsEvents(key, "settled", "accepted"), 3);
    test:assertEquals(obsInProgress(key, "inflight"), 1.0);

    // Without a group, nothing is ever settled
    entries = check observed->xRead({[key] : "0"});
    test:assertEquals(entries.length(), 4);
    test:assertEquals(obsEvents(key, "received", "success", group = "none"), 4);
    // Looking entries up is not receiving them
    entries = check observed->xRange(key);
    test:assertEquals(entries.length(), 4);
    test:assertEquals(obsMetricValue("event_total", {"destination.template": key, "event.stage": "received"}), 9.0);

    // The entry that is still in flight goes back to Redis on the close, and the link goes down
    check observed.close();
    test:assertEquals(obsEvents(key, "settled", "released"), 2);
    test:assertEquals(obsInProgress(key, "inflight"), 0.0);
    test:assertEquals(obsLinksActive("client"), linksBefore, "the link is still up");
}

@test:Config {
    groups: ["standalone", "cluster", OBS_GROUP]
}
function testObservedClaim() returns error? {
    string key = OBS_CLAIM_STREAM;
    _ = check redis->del([key]);
    check redis->xGroupCreate(key, STREAM_GROUP);
    Client first = check new (connection = obsConnection(), isClusterConnection = clusterMode);
    Client second = check new (connection = obsConnection(), isClusterConnection = clusterMode);
    foreach int i in 0 ..< 2 {
        _ = check first->xAdd(key, {"n": i.toString()});
    }
    StreamEntry[] entries = check first->xReadGroup(STREAM_GROUP, "first", [key]);
    test:assertEquals(entries.length(), 2);

    // The second consumer takes over one entry and acknowledges it
    runtime:sleep(0.05);
    StreamClaimResult claimed = check second->xAutoClaim(key, STREAM_GROUP, "second", 0.02, count = 1);
    test:assertEquals(claimed.entries.length(), 1);
    int acknowledged = check second->xAck(key, STREAM_GROUP, [claimed.entries[0].id]);
    test:assertEquals(acknowledged, 1);

    // Redis acknowledges only one of the two entries of the first consumer: it had lost the other one
    acknowledged = check first->xAck(key, STREAM_GROUP, entries.map(entry => entry.id));
    test:assertEquals(acknowledged, 1);
    test:assertEquals(obsEvents(key, "received", "success"), 3);
    test:assertEquals(obsEvents(key, "settled", "accepted"), 2);
    test:assertEquals(obsEvents(key, "settled", "released", "lock_lost"), 1);
    test:assertEquals(obsInProgress(key, "inflight"), 0.0);
    check first.close();
    check second.close();
    test:assertEquals(obsEvents(key, "settled", "released"), 0);
}

@test:Config {
    groups: ["standalone", "cluster", OBS_GROUP]
}
function testObservedListener() returns error? {
    string key = OBS_LISTENER_STREAM;
    _ = check redis->del([key]);
    check redis->xGroupCreate(key, STREAM_GROUP);
    check addValues(key, "a", "b");
    // One entry was deleted after it was read, so only its ID is left in the pending list
    StreamEntry[] read = check redis->xReadGroup(STREAM_GROUP, "listener", [key], count = 1);
    _ = check redis->xDel(key, [read[0].id]);
    int receivedByClient = obsEvents(key, "received", "success");

    float linksBefore = obsLinksActive("listener");
    final Received received = new;
    Listener streamListener = check new (streamListenerConfig(key, batchSize = 1, claimMinIdleTime = 5));
    check streamListener.attach(isolated service object Service {
        isolated remote function onStreamEntries(StreamEntry[] entries) {
            received.add(entries);
        }
    });
    check streamListener.'start();
    test:assertEquals(obsLinksActive("listener"), linksBefore + 1.0, "the link is not up");
    check addValues(key, "c", "d");
    test:assertTrue(waitUntil(() => obsSettledByListener(key, "accepted") == 3));
    test:assertEquals(received.getValues(), ["b", "c", "d"]);
    test:assertEquals(obsEvents(key, "received", "success"), receivedByClient);
    test:assertEquals(obsEvents(key, "received", "success", 'type = "listener"), 4);
    test:assertEquals(obsEvents(key, "received", "skipped", 'type = "listener"), 1);
    foreach string operation in ["poll", "claim", "ack"] {
        test:assertTrue(obsOperationTimed(key, operation, "none"), operation + " is not timed");
    }
    test:assertEquals(obsMetrics("event_inprogress", {"destination.template": key, "inprogress.kind": "buffered"})
        .map(metric => metric.value), [0.0], "the buffer is not reported or not empty");

    check streamListener.gracefulStop();
    test:assertEquals(obsLinksActive("listener"), linksBefore, "the link is still up");
    test:assertEquals(obsSettledByListener(key, "released"), 0);

    // What the runtime records about the handler can be filtered like the event_* metrics
    test:assertTrue(obsMetrics("requests_total", {
        "module": "redis",
        "protocol": "redis",
        "type": "listener",
        "destination.template": key
    }).filter(metric => metric.tags.hasKey("host")).length() > 0, "the handler's requests are not tagged");
}

@test:Config {
    groups: ["standalone", "cluster", OBS_GROUP]
}
function testObservedCaller() returns error? {
    string key = OBS_MANUAL_STREAM;
    _ = check redis->del([key]);
    check addValues(key, "a", "b", "c");
    final Received received = new;
    Listener streamListener = check new (streamListenerConfig(key, autoAck = false));
    check streamListener.attach(isolated service object Service {
        isolated remote function onStreamEntries(StreamEntry[] entries, Caller caller) returns error? {
            _ = check caller->ack([entries[0].id, entries[1].id]);
            received.add(entries);
        }
    });
    check streamListener.'start();
    test:assertTrue(waitUntil(() => received.getValues().length() == 3));
    test:assertEquals(obsSettledByListener(key, "accepted"), 2);
    test:assertEquals(obsInProgress(key, "inflight"), 1.0);

    // The entry that was not acknowledged goes back to Redis when the listener stops
    check streamListener.gracefulStop();
    test:assertEquals(obsSettledByListener(key, "released"), 1);
    test:assertEquals(obsInProgress(key, "inflight"), 0.0);
}

@test:Config {
    groups: ["standalone", "cluster", OBS_GROUP]
}
function testObservedListenerFailures() returns error? {
    string key = OBS_FAILURE_STREAM;
    _ = check redis->del([key]);
    final Received received = new;
    Listener streamListener = check new (streamListenerConfig(key, batchSize = 1));
    check streamListener.attach(service object Service {
        remote function onStreamEntries(StreamEntry[] entries) returns error? {
            received.add(entries);
            match entries[0].fields["n"] {
                "error" => {
                    return error("handler error");
                }
                "panic" => {
                    panic error("handler panic");
                }
                "destroy" => {
                    // The key is not a stream any more, so the acknowledgement and the next read fail
                    _ = check redis->del([entries[0].'stream]);
                    _ = check redis->set(entries[0].'stream, "not a stream");
                }
            }
        }

        // An error of the error handler does not stop the listener
        remote function onError(Error err) returns error? {
            received.addError(err.message());
            return err;
        }
    });
    check streamListener.'start();
    check addValues(key, "error", "panic", "ok");
    test:assertTrue(waitUntil(() => obsSettledByListener(key, "accepted") == 1));
    test:assertEquals(obsSettledByListener(key, "released"), 2);
    test:assertEquals(received.getErrors(), ["handler error", "handler panic"]);
    test:assertEquals(obsInProgress(key, "inflight"), 0.0);

    check addValues(key, "destroy");
    test:assertTrue(waitUntil(() => received.getErrors().length() >= 4), received.getErrors().toString());
    test:assertEquals(obsSettledByListener(key, "released", "ack_failed"), 1);
    test:assertTrue(obsOperationTimed(key, "ack", "RedisConnectorException"), "the failed ack is not timed");
    test:assertTrue(obsOperationTimed(key, "poll", "RedisCommandExecutionException"),
            "the failed poll is not timed");
    test:assertEquals(obsInProgress(key, "inflight"), 0.0);
    check streamListener.gracefulStop();
    _ = check redis->del([key]);
}

@test:Config {
    groups: ["standalone", "cluster", OBS_GROUP]
}
function testObservedImmediateStop() returns error? {
    string key = OBS_STOP_STREAM;
    _ = check redis->del([key]);
    check addValues(key, "a", "b");
    final Received received = new;
    Listener streamListener = check new (streamListenerConfig(key, autoAck = false));
    check streamListener.attach(isolated service object Service {
        isolated remote function onStreamEntries(StreamEntry[] entries, Caller caller) returns error? {
            received.add(entries);
            runtime:sleep(0.5);
            int|Error acknowledged = caller->ack();
            received.addError(acknowledged is Error ? "failed" : "acknowledged");
        }
    });
    check streamListener.'start();
    test:assertTrue(waitUntil(() => received.getValues().length() == 2));
    test:assertEquals(obsInProgress(key, "inflight"), 2.0);
    check streamListener.immediateStop();
    test:assertEquals(obsSettledByListener(key, "released"), 2);
    test:assertEquals(obsInProgress(key, "inflight"), 0.0);

    // The handler was still running. Whatever comes of its acknowledgement, the entries are already counted
    test:assertTrue(waitUntil(() => received.getErrors().length() == 1));
    test:assertEquals(received.getErrors(), ["failed"]);
    test:assertEquals(obsSettledByListener(key, "accepted"), 0);
    test:assertEquals(obsSettledByListener(key, "released"), 2);
    test:assertEquals(obsInProgress(key, "inflight"), 0.0);
}

@test:Config {
    groups: ["standalone", OBS_GROUP]
}
function testObservedLinkOfAClientThatCannotConnect() {
    Client|Error unreachable = new (connection = {host: "localhost", port: 1});
    test:assertTrue(unreachable is Error);
    // The series is there, so an alert on a link that is down does not read "no data"
    test:assertEquals(obsMetrics("event_links_active", {"type": "client", "server.port": "1"}).length(), 1);
    test:assertEquals(obsLinksActive("client", "1"), 0.0);
}

@test:Config {
    groups: ["standalone", "cluster", OBS_GROUP],
    dependsOn: [testObservedClient, testObservedListener, testObservedListenerFailures]
}
function testObservedMetricTags() returns error? {
    foreach [string, string[]] [name, keys] in OBS_TAG_KEYS.entries() {
        observe:Metric[] metrics = obsMetrics(name, {"module": "redis"});
        test:assertTrue(metrics.length() > 0, name + " is not reported");
        string[] expected = from string key in keys order by key select key;
        foreach observe:Metric metric in metrics {
            test:assertEquals(metric.tags.keys().sort(), expected, "tags of " + name);
        }
    }
    foreach observe:Metric metric in observe:getAllMetrics() {
        foreach string tag in OBS_EVENT_SCOPED_TAGS {
            test:assertFalse(metric.tags.hasKey(tag), string `${tag} is a tag of ${metric.name}`);
        }
    }

    // The keys of other commands are unbounded, so they are not a tag
    _ = check redis->set("obs-cache-key", "value");
    observe:Metric[] calls = obsMetrics("requests_total", {
        "module": "redis",
        "protocol": "redis",
        "type": "client",
        "destination.template": "none",
        "src.function.name": "set"
    });
    test:assertTrue(calls.length() > 0, "a command that is not about streams is not tagged");
    calls = obsMetrics("requests_total", {
        "module": "redis",
        "type": "client",
        "destination.template": OBS_CLIENT_STREAM,
        "src.function.name": "xAdd"
    });
    test:assertTrue(calls.length() > 0, "the calls of xAdd are not tagged with the stream");
}

@test:Config {
    groups: ["standalone", "cluster", OBS_GROUP, OBS_SPAN_GROUP],
    dependsOn: [testObservedClient, testObservedListener, testObservedCaller, testObservedListenerFailures]
}
function testObservedSpans() returns error? {
    map<string> serverTags = {
        "module": "redis",
        "protocol": "redis",
        "type": "client",
        "server.address": "localhost",
        "server.port": obsServerPort,
        "destination.kind": "stream",
        "destination.name": OBS_CLIENT_STREAM,
        "destination.template": OBS_CLIENT_STREAM,
        "event.type": "message"
    };
    map<string> groupTags = serverTags.clone();
    groupTags["consumer.group"] = STREAM_GROUP;
    mockextension:Span[] adds = obsSpansOf("ballerinax/redis/Client:xAdd", serverTags);
    test:assertEquals(adds.length(), 5);
    test:assertEquals(adds.filter(span => span.tags["event.size"] == "2").length(), 5);
    // The add that failed has no entry ID
    test:assertEquals(adds.filter(span => span.tags.hasKey("event.position")).length(), 4);

    mockextension:Span[] reads = obsSpansOf("ballerinax/redis/Client:xReadGroup", groupTags);
    test:assertEquals(reads.map(span => span.tags["event.batch_size"] ?: "").sort(), ["1", "1", "3"]);
    foreach mockextension:Span span in reads {
        test:assertEquals(span.tags.hasKey("event.position"), span.tags["event.batch_size"] == "1");
    }

    // An acknowledgement is a settled span, unless it settled nothing
    mockextension:Span[] acks = obsSpansOf("ballerinax/redis/Client:xAck", groupTags);
    test:assertEquals(acks.length(), 2);
    test:assertEquals(acks.filter(span => span.tags["event.batch_size"] == "2"
            && span.tags["event.stage"] == "settled" && span.tags["event.outcome"] == "accepted").length(), 1);
    test:assertEquals(acks.filter(span => span.tags["event.batch_size"] == "0"
            && !span.tags.hasKey("event.stage")).length(), 1);

    // Every dispatch has the tags, not only the first one of the poller
    mockextension:Span[] handlers = obsSpansOf("onStreamEntries", {
        "module": "redis",
        "type": "listener",
        "destination.name": OBS_LISTENER_STREAM,
        "consumer.group": STREAM_GROUP,
        "handler.name": OBS_HANDLER,
        "event.batch_size": "1"
    });
    test:assertEquals(handlers.length(), 3);
    foreach mockextension:Span span in handlers {
        test:assertTrue(span.tags.hasKey("event.position") && span.tags.hasKey("event.created"));
    }

    // The error handler is observed too, after each kind of failure, and so are the dispatches that follow it
    test:assertTrue(obsSpansOf("onError", {
        "module": "redis",
        "type": "listener",
        "destination.template": OBS_FAILURE_STREAM
    }).length() >= 4, "the calls of onError have no tagged spans");
    handlers = obsSpansOf("onStreamEntries", {"type": "listener", "destination.name": OBS_FAILURE_STREAM});
    test:assertEquals(handlers.length(), 4);

    acks = obsSpansOf("ballerinax/redis/Caller:ack", {
        "type": "listener",
        "destination.name": OBS_MANUAL_STREAM,
        "event.stage": "settled",
        "event.outcome": "accepted",
        "event.batch_size": "2"
    });
    test:assertEquals(acks.length(), 1);
}

@test:Config {
    groups: ["standalone", "cluster", OBS_GROUP]
}
function testTraceContextOfAnEntry() returns error? {
    string key = "obs-trace-context-stream";
    _ = check redis->del([key]);
    // A trace context the application adds itself is kept, and is kept apart from the other fields
    _ = check redis->xAdd(key, {"n": "1", "traceparent": OBS_TRACEPARENT});
    StreamEntry[] entries = check redis->xRange(key);
    test:assertEquals(entries[0].fields, {"n": "1"});
    test:assertEquals(entries[0]?.traceContext, {"traceparent": OBS_TRACEPARENT});
}

@test:Config {
    groups: ["standalone", OBS_GROUP, OBS_SPAN_GROUP]
}
function testServerOfOtherCommandSpans() returns error? {
    Client observed = check new (connection = {host: "localhost", port: 6379, options: {database: 13}});
    _ = check observed->set("obs-database-key", "value");
    _ = check observed->get("obs-database-key");
    _ = check observed->del(["obs-database-key"]);
    check observed.close();
    foreach string operation in ["set", "get", "del"] {
        mockextension:Span[] spans = obsSpansOf("ballerinax/redis/Client:" + operation, {
            "module": "redis",
            "server.address": "localhost",
            "server.port": "6379",
            "db.namespace": "13"
        });
        test:assertEquals(spans.length(), 1, operation + " has no span with the server and the database");
        test:assertFalse(spans[0].tags.toString().includes("obs-database-key"), "the key is on the span");
    }
}

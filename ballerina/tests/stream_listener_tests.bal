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
import ballerina/test;

// Records what a service of these tests is given
isolated class Received {
    private string[] values = [];
    private string[] errors = [];

    isolated function add(StreamEntry[] entries) {
        lock {
            foreach StreamEntry entry in entries.cloneReadOnly() {
                self.values.push(entry.fields["n"] ?: "");
            }
        }
    }

    isolated function addError(string message) {
        lock {
            self.errors.push(message);
        }
    }

    isolated function getValues() returns string[] {
        lock {
            return self.values.clone();
        }
    }

    isolated function getErrors() returns string[] {
        lock {
            return self.errors.clone();
        }
    }
}

// Polls the condition every 50 ms for up to 15 seconds
function waitUntil(function () returns boolean condition) returns boolean {
    foreach int i in 0 ..< 300 {
        if condition() {
            return true;
        }
        runtime:sleep(0.05);
    }
    return condition();
}

function streamListenerConfig(string|string[] streams, boolean autoAck = true, int batchSize = 10,
        decimal? claimMinIdleTime = ()) returns ListenerConfig {
    ListenerConfig config = {
        connection: {host: "localhost", port: clusterMode ? 7000 : 6379},
        isClusterConnection: clusterMode,
        streams,
        groupName: STREAM_GROUP,
        consumerName: "listener",
        groupStartId: "0",
        batchSize,
        pollingTimeout: 0.1,
        autoAck
    };
    if claimMinIdleTime is decimal {
        config.claimMinIdleTime = claimMinIdleTime;
    }
    return config;
}

function addValues(string key, string... values) returns error? {
    foreach string value in values {
        _ = check redis->xAdd(key, {"n": value});
    }
}

// The number of entries of the group that nobody has acknowledged
function pendingOf(string key, string consumerName) returns int|error {
    StreamEntry[] entries = check redis->xReadGroup(STREAM_GROUP, consumerName, [key], pending = true);
    return entries.length();
}

@test:Config {
    groups: ["standalone", "cluster"]
}
function testListenerAcknowledgesHandledEntries() returns error? {
    // The keys are in different slots of a cluster
    string first = "testListenerAutoAckKey1";
    string second = "testListenerAutoAckKey2";
    _ = check redis->del([first]);
    _ = check redis->del([second]);
    check addValues(first, "1", "2");

    final Received received = new;
    Listener streamListener = check new (streamListenerConfig([first, second]));
    Service streamService = isolated service object {
        isolated remote function onStreamEntries(readonly & StreamEntry[] entries) {
            received.add(entries);
        }
    };
    check streamListener.attach(streamService);
    Error? attached = streamListener.attach(streamService);
    test:assertTrue(attached is Error, "a second service was attached");
    check streamListener.'start();
    Error? started = streamListener.'start();
    test:assertTrue(started is Error, "the listener was started twice");

    check addValues(second, "3");
    test:assertTrue(waitUntil(() => received.getValues().length() == 3), received.getValues().toString());
    check streamListener.gracefulStop();
    // Stopping again changes nothing
    check streamListener.immediateStop();
    test:assertEquals(received.getValues().sort(), ["1", "2", "3"]);
    test:assertEquals(check pendingOf(first, "listener"), 0);
    test:assertEquals(check pendingOf(second, "listener"), 0);
    started = streamListener.'start();
    test:assertTrue(started is Error, "a stopped listener was started");
}

@test:Config {
    groups: ["standalone", "cluster"]
}
function testListenerCaller() returns error? {
    string key = "testListenerCallerKey";
    _ = check redis->del([key]);
    check addValues(key, "1", "2", "3");

    final Received received = new;
    Listener streamListener = check new (streamListenerConfig(key, autoAck = false));
    check streamListener.attach(isolated service object Service {
        isolated remote function onStreamEntries(StreamEntry[] entries, Caller caller) returns error? {
            // Only the last entry is left pending
            int acknowledged = check caller->ack(entries.filter(entry => entry.fields["n"] != "3").map(e => e.id));
            received.add(entries);
            received.addError(acknowledged.toString());
        }
    });
    check streamListener.'start();
    test:assertTrue(waitUntil(() => received.getErrors().length() > 0));
    check streamListener.gracefulStop();
    test:assertEquals(received.getErrors(), ["2"]);
    test:assertEquals(check pendingOf(key, "listener"), 1);

    // The next listener with the same consumer name gets the entry that is still pending, and then the new ones
    check addValues(key, "4");
    final Received again = new;
    streamListener = check new (streamListenerConfig(key, autoAck = false));
    check streamListener.attach(isolated service object Service {
        isolated remote function onStreamEntries(StreamEntry[] entries, Caller caller) returns error? {
            _ = check caller->ack();
            again.add(entries);
        }
    });
    check streamListener.'start();
    test:assertTrue(waitUntil(() => again.getValues().length() == 2), again.getValues().toString());
    check streamListener.gracefulStop();
    test:assertEquals(again.getValues(), ["3", "4"]);
    test:assertEquals(check pendingOf(key, "listener"), 0);
}

@test:Config {
    groups: ["standalone", "cluster"]
}
function testListenerErrorsAndClaims() returns error? {
    string key = "testListenerClaimKey";
    _ = check redis->del([key]);

    final Received received = new;
    Listener streamListener = check new (streamListenerConfig(key, batchSize = 1, claimMinIdleTime = 0.3));
    check streamListener.attach(isolated service object Service {
        isolated remote function onStreamEntries(StreamEntry[] entries) returns error? {
            int previous = received.getValues().length();
            received.add(entries);
            if previous == 0 {
                return error("first attempt");
            }
            if previous == 1 {
                panic error("second attempt");
            }
        }

        isolated remote function onError(Error err) returns error? {
            received.addError(err.message());
        }
    });
    check streamListener.'start();
    check addValues(key, "1");
    // The entry stays pending after each failure, and the listener claims it again
    test:assertTrue(waitUntil(() => received.getValues().length() == 3), received.getValues().toString());
    check streamListener.gracefulStop();
    test:assertEquals(received.getErrors(), ["first attempt", "second attempt"]);
    test:assertEquals(check pendingOf(key, "listener"), 0);
}

@test:Config {
    groups: ["standalone", "cluster"]
}
function testListenerSkipsDeletedEntries() returns error? {
    string key = "testListenerDeletedKey";
    _ = check redis->del([key]);
    check redis->xGroupCreate(key, STREAM_GROUP);
    check addValues(key, "1", "2");
    StreamEntry[] pending = check redis->xReadGroup(STREAM_GROUP, "listener", [key]);
    int result11 = check redis->xDel(key, [pending[0].id]);
    test:assertEquals(result11, 1);

    final Received received = new;
    Listener streamListener = check new (streamListenerConfig(key));
    check streamListener.attach(isolated service object Service {
        isolated remote function onStreamEntries(StreamEntry[] entries) {
            received.add(entries);
        }
    });
    check streamListener.'start();
    test:assertTrue(waitUntil(() => received.getValues().length() == 1));
    check streamListener.gracefulStop();
    test:assertEquals(received.getValues(), ["2"]);
    test:assertEquals(check pendingOf(key, "listener"), 0);
}

@test:Config {
    groups: ["standalone", "cluster"]
}
function testListenerWithoutService() returns error? {
    string key = "testListenerDetachKey";
    _ = check redis->del([key]);
    final Received received = new;
    Service streamService = isolated service object {
        isolated remote function onStreamEntries(StreamEntry[] entries) {
            received.add(entries);
        }
    };
    Listener streamListener = check new (streamListenerConfig(key));
    Error? detached = streamListener.detach(streamService);
    test:assertTrue(detached is Error, "a service that is not attached was detached");
    check streamListener.attach(streamService);
    check streamListener.detach(streamService);
    check streamListener.'start();
    check addValues(key, "1");
    runtime:sleep(0.3);
    test:assertEquals(received.getValues(), []);
    check streamListener.attach(streamService);
    test:assertTrue(waitUntil(() => received.getValues().length() == 1));
    check streamListener.immediateStop();
}

@test:Config {
    groups: ["standalone", "cluster"]
}
function testListenerValidation() returns error? {
    ListenerConfig valid = streamListenerConfig("testListenerValidationKey");
    ListenerConfig noStreams = valid.clone();
    noStreams.streams = [];
    ListenerConfig sameStreams = valid.clone();
    sameStreams.streams = ["a", "a"];
    ListenerConfig noGroup = valid.clone();
    noGroup.groupName = "";
    ListenerConfig noBatch = valid.clone();
    noBatch.batchSize = 0;
    ListenerConfig noWait = valid.clone();
    noWait.pollingTimeout = 0;
    ListenerConfig longWait = valid.clone();
    longWait.pollingTimeout = 60;
    ListenerConfig unreachable = valid.clone();
    unreachable.connection = "redis://localhost:1";
    map<ListenerConfig> invalid = {
        "at least one stream": noStreams,
        "more than once": sameStreams,
        "must not be empty": noGroup,
        "batch size": noBatch,
        "at least 0.001 seconds": noWait,
        "shorter than the connection timeout": longWait,
        "initializing the redis listener": unreachable
    };
    foreach [string, ListenerConfig] [message, config] in invalid.entries() {
        Listener|Error result = new (config);
        test:assertTrue(result is Error, "accepted: " + message);
        if result is Error {
            test:assertTrue(result.message().includes(message), result.message());
        }
    }

    Listener streamListener = check new (valid);
    Service[] services = [
        service object {
        },
        service object {
            remote function onStreamEntries() {
            }
        },
        service object {
            remote function onStreamEntries(string[] entries) {
                _ = entries.length();
            }
        },
        service object {
            remote function onStreamEntries(StreamEntry[] entries, string caller) {
                _ = entries.length() + caller.length();
            }
        },
        service object {
            remote function onStreamEntries(StreamEntry[] entries) {
                _ = entries.length();
            }

            remote function onError() {
            }
        }
    ];
    foreach Service streamService in services {
        Error? result = streamListener.attach(streamService);
        test:assertTrue(result is Error, "a service that cannot handle entries was attached");
    }
    check streamListener.gracefulStop();
}

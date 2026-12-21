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

const string STREAM_GROUP = "stream-test-group";

@test:Config {
    groups: ["standalone", "cluster"]
}
function testStreamEntries() returns error? {
    string key = "testStreamEntriesKey";
    _ = check redis->del([key]);

    string firstId = check redis->xAdd(key, {"item": "book", "quantity": "1"});
    string secondId = check redis->xAdd(key, {"item": "pen", "note": ""});
    int result1 = check redis->xLen(key);
    test:assertEquals(result1, 2);

    StreamEntry[] entries = check redis->xRange(key);
    test:assertEquals(entries.length(), 2);
    test:assertEquals(entries[0].'stream, key);
    test:assertEquals(entries[0].id, firstId);
    test:assertEquals(entries[0].fields, {"item": "book", "quantity": "1"});
    test:assertEquals(entries[1].fields, {"item": "pen", "note": ""});
    entries = check redis->xRange(key, count = 1);
    test:assertEquals(entries.length(), 1);
    entries = check redis->xRange(key, startId = secondId, endId = secondId);
    test:assertEquals(entries.length(), 1);
    test:assertEquals(entries[0].id, secondId);

    int result2 = check redis->xDel(key, [firstId, "1-1"]);
    test:assertEquals(result2, 1);
    int result3 = check redis->xLen(key);
    test:assertEquals(result3, 1);
}

@test:Config {
    groups: ["standalone", "cluster"]
}
function testStreamAddOptions() returns error? {
    string key = "testStreamAddOptionsKey";
    _ = check redis->del([key]);

    string id = check redis->xAdd(key, {"n": "1"}, id = "5-1");
    test:assertEquals(id, "5-1");
    foreach int i in 2 ... 5 {
        _ = check redis->xAdd(key, {"n": i.toString()}, maxLength = 2, approximateTrimming = false);
    }
    int result5 = check redis->xLen(key);
    test:assertEquals(result5, 2);

    // An ID that does not come after the last one
    string|Error result = redis->xAdd(key, {"n": "6"}, id = "5-0");
    test:assertTrue(result is Error, "an entry with an old ID was added");
    result = redis->xAdd(key, {});
    test:assertTrue(result is Error && result.message() == "A stream entry must have at least one field");
}

@test:Config {
    groups: ["standalone", "cluster"]
}
function testStreamRead() returns error? {
    string first = "{StreamReadTag}first";
    string second = "{StreamReadTag}second";
    _ = check redis->del([first, second]);
    string id = check redis->xAdd(first, {"n": "1"});
    _ = check redis->xAdd(first, {"n": "2"});
    _ = check redis->xAdd(second, {"n": "3"});

    StreamEntry[] entries = check redis->xRead({[first] : "0", [second] : "0"});
    test:assertEquals(entries.map(entry => entry.fields["n"]).sort(), ["1", "2", "3"]);
    entries = check redis->xRead({[first] : id}, count = 5);
    test:assertEquals(entries.map(entry => entry.fields), [{"n": "2"}]);
    // Nothing is added while this waits
    entries = check redis->xRead({[first] : "$"}, blockTime = 0.05);
    test:assertEquals(entries, []);

    StreamEntry[]|Error result = redis->xRead({[first] : "0"}, blockTime = 0);
    test:assertTrue(result is Error, "a read that never ends was accepted");
    result = redis->xRead({[first] : "$"}, blockTime = 3600);
    test:assertTrue(result is Error && result.message().includes("must be shorter than the connection timeout"));
}

@test:Config {
    groups: ["standalone", "cluster"]
}
function testStreamConsumerGroup() returns error? {
    string key = "testStreamConsumerGroupKey";
    _ = check redis->del([key]);
    check redis->xGroupCreate(key, STREAM_GROUP);
    Error? existing = redis->xGroupCreate(key, STREAM_GROUP);
    test:assertTrue(existing is Error && existing.message().includes("BUSYGROUP"));
    Error? missing = redis->xGroupCreate("testStreamMissingKey", STREAM_GROUP, makeStream = false);
    test:assertTrue(missing is Error, "a group was created on a stream that does not exist");

    string[] ids = [];
    foreach int i in 0 ..< 3 {
        string id = check redis->xAdd(key, {"n": i.toString()});
        ids.push(id);
    }
    StreamEntry[] entries = check redis->xReadGroup(STREAM_GROUP, "first", [key], count = 2);
    test:assertEquals(entries.map(entry => entry.id), [ids[0], ids[1]]);
    // The entries read again are the ones this consumer has not acknowledged
    int result6 = check redis->xAck(key, STREAM_GROUP, [ids[0], "1-1"]);
    test:assertEquals(result6, 1);
    int result7 = check redis->xAck(key, STREAM_GROUP, []);
    test:assertEquals(result7, 0);
    entries = check redis->xReadGroup(STREAM_GROUP, "first", [key], pending = true);
    test:assertEquals(entries.map(entry => entry.id), [ids[1]]);

    // Another consumer takes over the entry
    runtime:sleep(0.05);
    StreamClaimResult claimed = check redis->xAutoClaim(key, STREAM_GROUP, "second", 0.02);
    test:assertEquals(claimed.nextId, "0-0");
    test:assertEquals(claimed.entries.map(entry => entry.id), [ids[1]]);
    entries = check redis->xReadGroup(STREAM_GROUP, "first", [key], pending = true);
    test:assertEquals(entries, []);

    // An entry read without acknowledgement is not pending
    entries = check redis->xReadGroup(STREAM_GROUP, "first", [key], noAck = true);
    test:assertEquals(entries.map(entry => entry.id), [ids[2]]);
    int result8 = check redis->xAck(key, STREAM_GROUP, [ids[2]]);
    test:assertEquals(result8, 0);

    boolean result9 = check redis->xGroupDestroy(key, STREAM_GROUP);
    test:assertTrue(result9);
    boolean result10 = check redis->xGroupDestroy(key, STREAM_GROUP);
    test:assertFalse(result10);
    StreamEntry[]|Error result = redis->xReadGroup(STREAM_GROUP, "first", [key]);
    test:assertTrue(result is Error && result.message().includes("NOGROUP"));
}

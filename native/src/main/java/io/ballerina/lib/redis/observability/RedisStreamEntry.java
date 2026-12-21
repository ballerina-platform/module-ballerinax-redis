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

import io.lettuce.core.StreamMessage;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An entry read from a stream. A Redis stream entry has no headers, so the trace context of its producer travels as
 * extra fields of the entry. They are kept apart here, so the application sees only the fields that were added.
 *
 * @param stream       key of the stream
 * @param id           ID of the entry
 * @param fields       fields of the entry, without the trace context
 * @param traceContext trace context of the producer; empty when the entry carries none
 * @param deleted      whether the entry was deleted from the stream while it was pending
 * @since 3.6.0
 */
public record RedisStreamEntry(String stream, String id, Map<String, String> fields,
                               Map<String, String> traceContext, boolean deleted) {

    static final String TRACEPARENT = "traceparent";
    // baggage is left out: it is an ordinary word, and these names share a namespace with the application's fields
    static final List<String> TRACE_FIELDS = List.of(TRACEPARENT, "tracestate");

    public static RedisStreamEntry from(StreamMessage<?, ?> message) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (message.getBody() != null) {
            message.getBody().forEach((name, value) -> fields.put(String.valueOf(name), String.valueOf(value)));
        }
        // Redis does not accept an entry without fields, so this one is only an ID left in the pending list
        boolean deleted = fields.isEmpty();
        Map<String, String> traceContext = new LinkedHashMap<>();
        if (fields.containsKey(TRACEPARENT)) {
            for (String name : TRACE_FIELDS) {
                String value = fields.remove(name);
                if (value != null) {
                    traceContext.put(name, value);
                }
            }
        }
        return new RedisStreamEntry(String.valueOf(message.getStream()), message.getId(), fields, traceContext,
                deleted);
    }

    int size() {
        return sizeOf(fields);
    }

    /**
     * Returns the IDs of the entries of each stream.
     */
    public static Map<String, List<String>> idsPerStream(List<RedisStreamEntry> entries) {
        Map<String, List<String>> ids = new LinkedHashMap<>();
        entries.forEach(entry -> ids.computeIfAbsent(entry.stream(), s -> new ArrayList<>()).add(entry.id()));
        return ids;
    }

    /**
     * Returns the payload size of an entry: the bytes of its field names and values.
     */
    public static int sizeOf(Map<String, String> fields) {
        int size = 0;
        for (Map.Entry<String, String> field : fields.entrySet()) {
            size += field.getKey().getBytes(StandardCharsets.UTF_8).length;
            size += field.getValue().getBytes(StandardCharsets.UTF_8).length;
        }
        return size;
    }

    // The ID starts with the time the entry was added, in epoch milliseconds.
    String created() {
        int separator = id.indexOf('-');
        return separator < 0 ? id : id.substring(0, separator);
    }
}

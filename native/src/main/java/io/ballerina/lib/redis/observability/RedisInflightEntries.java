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

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * The entries handed to the application and not yet acknowledged, per stream and group. Callers synchronize.
 * <p>
 * Redis acknowledges entries one by one, so they are kept by ID. At most {@link #MAX_TRACKED_ENTRIES} IDs are kept.
 * Past that, entries are only counted: they are still settled or released, but an acknowledgement cannot link to the
 * span that received them.
 *
 * @since 3.6.0
 */
final class RedisInflightEntries {

    static final int MAX_TRACKED_ENTRIES = 10000;

    private final Map<Source, Entries> sources = new HashMap<>();
    private int tracked;

    /**
     * Adds entries and returns how many of them were already there, because Redis delivered them again.
     */
    int add(Source source, Collection<String> ids) {
        Entries entries = sources.computeIfAbsent(source, s -> new Entries());
        int redelivered = 0;
        for (String id : ids) {
            if (entries.receivedIn.containsKey(id)) {
                redelivered++;
                entries.receivedIn.put(id, Map.of());
            } else if (tracked < MAX_TRACKED_ENTRIES) {
                entries.receivedIn.put(id, Map.of());
                tracked++;
            } else {
                entries.untracked++;
            }
        }
        return redelivered;
    }

    /**
     * Remembers the span that received an entry.
     */
    void receivedIn(Source source, String id, Map<String, String> traceContext) {
        Entries entries = sources.get(source);
        if (entries != null) {
            entries.receivedIn.replace(id, traceContext);
        }
    }

    /**
     * Removes entries that were acknowledged or given back. {@code expected} is how many of them there were, which
     * decides how many entries that are only counted go with them.
     */
    Removed remove(Source source, Collection<String> ids, long expected) {
        Entries entries = sources.get(source);
        if (entries == null) {
            return new Removed(0, 0, List.of());
        }
        int removed = 0;
        List<Map<String, String>> receivedIn = new ArrayList<>();
        for (String id : new HashSet<>(ids)) {
            Map<String, String> traceContext = entries.receivedIn.remove(id);
            if (traceContext != null) {
                removed++;
                receivedIn.add(traceContext);
            }
        }
        tracked -= removed;
        int counted = (int) Math.min(entries.untracked, Math.max(0, expected - removed));
        entries.untracked -= counted;
        if (entries.size() == 0) {
            sources.remove(source);
        }
        return new Removed(removed, counted, receivedIn);
    }

    /**
     * Removes everything and returns how many entries each stream and group had.
     */
    Map<Source, Integer> clear() {
        Map<Source, Integer> sizes = new HashMap<>();
        sources.forEach((source, entries) -> sizes.put(source, entries.size()));
        sources.clear();
        tracked = 0;
        return sizes;
    }

    int size(Source source) {
        Entries entries = sources.get(source);
        return entries == null ? 0 : entries.size();
    }

    /**
     * A stream read by a consumer group.
     *
     * @param stream key of the stream
     * @param group  name of the group
     */
    record Source(String stream, String group) {
    }

    /**
     * Entries that were removed.
     *
     * @param tracked    how many of them were kept by ID
     * @param counted    how many of them were only counted
     * @param receivedIn trace contexts of the spans that received the ones kept by ID
     */
    record Removed(int tracked, int counted, List<Map<String, String>> receivedIn) {

        int size() {
            return tracked + counted;
        }
    }

    private static final class Entries {
        // The trace context of the span that received each entry; empty when there is none
        private final Map<String, Map<String, String>> receivedIn = new HashMap<>();
        private int untracked;

        private int size() {
            return receivedIn.size() + untracked;
        }
    }
}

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

import io.ballerina.runtime.observability.tracer.BSpan;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A span link: the trace context it points to and the tags that identify what it points to.
 *
 * @since 3.6.0
 */
public final class RedisSpanLink {

    // Span links need Ballerina 2201.14.2 or later. On earlier runtimes they are skipped.
    private static final AtomicBoolean SUPPORTED = new AtomicBoolean(true);

    private final Map<String, String> traceContext;
    private final Map<String, String> attributes;

    RedisSpanLink(Map<String, String> traceContext, Map<String, String> attributes) {
        this.traceContext = Map.copyOf(traceContext);
        this.attributes = Map.copyOf(attributes);
    }

    void addTo(BSpan span) {
        if (!SUPPORTED.get()) {
            return;
        }
        try {
            span.addLink(traceContext, attributes);
        } catch (NoSuchMethodError e) {
            SUPPORTED.set(false);
        }
    }

    Map<String, String> traceContext() {
        return traceContext;
    }

    Map<String, String> attributes() {
        return attributes;
    }

    // The span a trace context names, as "<trace id>-<span id>", or null without a valid traceparent.
    static String spanIdOf(Map<String, String> traceContext) {
        String traceParent = traceContext.get(RedisStreamEntry.TRACEPARENT);
        if (traceParent == null) {
            return null;
        }
        String[] ids = traceParent.split("-");
        return ids.length > 2 ? ids[1] + "-" + ids[2] : null;
    }
}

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
import io.ballerina.runtime.observability.tracer.BSpan;

import java.util.List;

/**
 * Observer context of one listener dispatch. A dispatch of one entry makes the handler span a child of the producer
 * span; a dispatch of several entries cannot have several parents, so the handler span links to them.
 *
 * @since 3.6.0
 */
public class RedisEntriesObserverContext extends ObserverContext {

    private final RedisEventObserver observer;
    private final String group;
    // Dropped once the span has been tagged, because the context can outlive the dispatch
    private List<RedisStreamEntry> entries;

    RedisEntriesObserverContext(RedisEventObserver observer, String group, List<RedisStreamEntry> entries) {
        this.observer = observer;
        this.group = group;
        this.entries = entries;
        if (entries.size() == 1 && !entries.get(0).traceContext().isEmpty()) {
            addProperty(ObservabilityConstants.PROPERTY_TRACE_PROPERTIES, entries.get(0).traceContext());
        }
    }

    @Override
    public void setSpan(BSpan span) {
        super.setSpan(span);
        if (span != null && entries != null) {
            RedisTracingUtil.traceListenerReceive(span, observer, group, entries);
            entries = null;
        }
    }
}

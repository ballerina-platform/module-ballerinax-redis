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

package io.ballerina.lib.redis.listener;

import org.testng.Assert;
import org.testng.annotations.Test;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tests that a call to the service runs on a thread of its own and is otherwise unchanged.
 */
public class StreamServiceTest {

    @Test
    public void testEachCallHasANewThread() throws Throwable {
        Object first = StreamService.callOnNewThread(Thread::currentThread);
        Object second = StreamService.callOnNewThread(Thread::currentThread);
        Assert.assertTrue(((Thread) first).isVirtual());
        Assert.assertNotSame(first, second);
        Assert.assertNotSame(first, Thread.currentThread());
    }

    @Test
    public void testThrowablesAreNotChanged() {
        for (Throwable thrown : new Throwable[]{new IOException("checked"), new IllegalStateException("unchecked"),
                new StackOverflowError("error")}) {
            try {
                StreamService.callOnNewThread(() -> {
                    if (thrown instanceof Error error) {
                        throw error;
                    }
                    throw (Exception) thrown;
                });
                Assert.fail("nothing was thrown");
            } catch (Throwable t) {
                Assert.assertSame(t, thrown);
            }
        }
    }

    @Test
    public void testInterruptDoesNotReachTheHandler() throws Throwable {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        AtomicBoolean handlerInterrupted = new AtomicBoolean();
        AtomicBoolean callerInterrupted = new AtomicBoolean();
        Thread caller = Thread.startVirtualThread(() -> {
            try {
                StreamService.callOnNewThread(() -> {
                    started.countDown();
                    finish.await();
                    handlerInterrupted.set(Thread.currentThread().isInterrupted());
                    return null;
                });
            } catch (Throwable t) {
                handlerInterrupted.set(true);
            }
            callerInterrupted.set(Thread.currentThread().isInterrupted());
        });
        started.await();
        caller.interrupt();
        finish.countDown();
        caller.join();
        Assert.assertFalse(handlerInterrupted.get());
        Assert.assertTrue(callerInterrupted.get(), "the interrupt was lost");
    }
}

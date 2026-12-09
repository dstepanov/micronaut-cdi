/*
 * Copyright 2017-2026 original authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.micronaut.cdi.test;

import io.micronaut.cdi.internal.runtime.CdiBeanContainer;
import io.micronaut.context.ApplicationContext;
import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Instance;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * A handle obtains its reference once, whichever thread asks first: two threads calling {@code get()} on one handle
 * of a dependent bean are handed the one instance, as Weld's handle hands it, rather than each creating one and the
 * handle keeping whichever was written last, the other never destroyed.
 */
class HandleConcurrencyTest {

    @Test
    void twoThreadsGettingOneHandleShareOneDependentInstance() throws Exception {
        try (ApplicationContext context = ApplicationContext.run()) {
            CdiBeanContainer container = context.getBean(CdiBeanContainer.class);
            Instance.Handle<SlowPart> handle = container.createInstance().select(SlowPart.class).getHandle();
            SlowPart.CREATED.set(0);
            SlowPart.ENTERED.set(new CountDownLatch(2));
            CompletableFuture<SlowPart> first = CompletableFuture.supplyAsync(handle::get);
            CompletableFuture<SlowPart> second = CompletableFuture.supplyAsync(handle::get);
            assertSame(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertEquals(1, SlowPart.CREATED.get());
        }
    }

    /**
     * Created slowly: a creation waits a while for a second one to begin, so that two threads that both create one
     * are seen to.
     */
    @Dependent
    public static class SlowPart {
        static final AtomicInteger CREATED = new AtomicInteger();
        static final AtomicReference<CountDownLatch> ENTERED =
            new AtomicReference<>(new CountDownLatch(0));

        public SlowPart() throws InterruptedException {
            CREATED.incrementAndGet();
            CountDownLatch entered = ENTERED.get();
            entered.countDown();
            entered.await(500, TimeUnit.MILLISECONDS);
        }
    }
}

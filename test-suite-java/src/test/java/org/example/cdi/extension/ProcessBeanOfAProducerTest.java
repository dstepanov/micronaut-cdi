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
package org.example.cdi.extension;

import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.se.SeContainer;
import jakarta.enterprise.inject.se.SeContainerInitializer;
import jakarta.enterprise.inject.spi.Extension;
import org.junit.jupiter.api.Test;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.spi.ProcessBean;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The bean of a producer is told about as a {@code ProcessBean} of the class that declares the producer, not of the
 * type it produces: {@code ProcessProducerMethod<T, X>} extends {@code ProcessBean<X>} where {@code X} is the declaring
 * bean class (section 11.5.11, CDI TCK {@code ProcessBeanTest.testProcessProducerMethodEvent}).
 */
class ProcessBeanOfAProducerTest {

    public static class Thing {
    }

    @Dependent
    public static class ThingFactory {
        @Produces
        Thing thing() {
            return new Thing();
        }
    }

    public static class Watching implements Extension {
        final AtomicBoolean productSeen = new AtomicBoolean();
        final AtomicInteger producersOfTheFactory = new AtomicInteger();

        void ofTheProduct(@Observes ProcessBean<Thing> event) {
            productSeen.set(true);
        }

        void ofTheFactory(@Observes ProcessBean<ThingFactory> event) {
            if (event.getBean().getTypes().contains(Thing.class)) {
                producersOfTheFactory.incrementAndGet();
            }
        }
    }

    @Test
    void theBeanOfAProducerIsAProcessBeanOfTheClassDeclaringIt() {
        Watching watching = new Watching();
        try (SeContainer container = SeContainerInitializer.newInstance().disableDiscovery()
            .addBeanClasses(ThingFactory.class).addExtensions(watching).initialize()) {
            assertEquals(1, watching.producersOfTheFactory.get());
            assertFalse(watching.productSeen.get());
        }
    }
}

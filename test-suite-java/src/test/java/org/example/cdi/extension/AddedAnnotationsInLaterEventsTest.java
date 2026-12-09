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

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.se.SeContainer;
import jakarta.enterprise.inject.se.SeContainerInitializer;
import jakarta.enterprise.inject.spi.Extension;
import org.junit.jupiter.api.Test;
import jakarta.enterprise.inject.spi.ProcessAnnotatedType;
import jakarta.enterprise.inject.spi.ProcessInjectionTarget;
import jakarta.enterprise.util.AnnotationLiteral;
import jakarta.inject.Qualifier;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What an observer of {@code ProcessAnnotatedType} added to a class is read by the events that follow, such as
 * {@code ProcessInjectionTarget} (section 11.5.6).
 */
class AddedAnnotationsInLaterEventsTest {

    @Qualifier
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Tagged {
        final class Literal extends AnnotationLiteral<Tagged> implements Tagged {
        }
    }

    @ApplicationScoped
    public static class Plain {
    }

    public static class Watching implements Extension {
        final AtomicBoolean addedSeen = new AtomicBoolean();

        void add(@Observes ProcessAnnotatedType<Plain> event) {
            event.configureAnnotatedType().add(new Tagged.Literal());
        }

        void target(@Observes ProcessInjectionTarget<Plain> event) {
            addedSeen.set(event.getAnnotatedType().isAnnotationPresent(Tagged.class));
        }
    }

    @Test
    void anAnnotationAddedInProcessAnnotatedTypeIsReadByProcessInjectionTarget() {
        Watching watching = new Watching();
        try (SeContainer container = SeContainerInitializer.newInstance().disableDiscovery()
            .addBeanClasses(Plain.class).addExtensions(watching).initialize()) {
            assertTrue(watching.addedSeen.get());
        }
    }
}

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

import io.micronaut.cdi.internal.runtime.CdiBeanContainer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.se.SeContainer;
import jakarta.enterprise.inject.se.SeContainerInitializer;
import jakarta.enterprise.inject.spi.Extension;
import org.junit.jupiter.api.Test;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.spi.BeanManager;
import jakarta.enterprise.inject.spi.ProcessAnnotatedType;
import jakarta.enterprise.util.AnnotationLiteral;
import jakarta.inject.Named;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A name an observer of {@code ProcessAnnotatedType} gave a class by adding {@code Named} is the name of its bean
 * (section 11.5.6): {@code Bean.getName()} reports it and a lookup by name finds the bean.
 */
class AddedNameTest {

    @ApplicationScoped
    public static class Plain {
    }

    public static class Naming implements Extension {
        void name(@Observes ProcessAnnotatedType<Plain> event) {
            event.configureAnnotatedType().add(NamedLiteral.of("renamedPlain"));
        }
    }

    @Test
    void theAddedNameIsTheNameOfTheBean() {
        try (SeContainer container = SeContainerInitializer.newInstance().disableDiscovery()
            .addBeanClasses(Plain.class).addExtensions(new Naming()).initialize()) {
            BeanManager manager = container.getBeanManager();
            assertEquals(1, manager.getBeans("renamedPlain").size());
            assertEquals("renamedPlain",
                manager.resolve(manager.getBeans(Plain.class, Any.Literal.INSTANCE)).getName());
        }
    }

    @ApplicationScoped
    public static class Dotted {
    }

    public static class DottedNaming implements Extension {
        void name(@Observes ProcessAnnotatedType<Dotted> event) {
            event.configureAnnotatedType().add(NamedLiteral.of("added.dotted"));
        }
    }

    /**
     * The part of an added name before a period is a namespace of the expression language, as the part of a name the
     * class was compiled with is: the names portable extensions added were left out of the question.
     */
    @Test
    void theAddedNameMakesANamespace() {
        try (SeContainer container = SeContainerInitializer.newInstance().disableDiscovery()
            .addBeanClasses(Dotted.class).addExtensions(new DottedNaming()).initialize()) {
            CdiBeanContainer manager = (CdiBeanContainer) container.getBeanManager();
            assertEquals(1, manager.getBeans("added.dotted").size());
            assertTrue(manager.isNamespace("added"));
            assertFalse(manager.isNamespace("added.dotted"));
        }
    }

    static final class NamedLiteral extends AnnotationLiteral<Named> implements Named {
        private final String value;

        private NamedLiteral(String value) {
            this.value = value;
        }

        static NamedLiteral of(String value) {
            return new NamedLiteral(value);
        }

        @Override
        public String value() {
            return value;
        }
    }
}

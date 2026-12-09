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
import jakarta.enterprise.inject.spi.BeforeBeanDiscovery;
import jakarta.enterprise.util.AnnotationLiteral;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * An annotation {@code BeforeBeanDiscovery.addQualifier} made a qualifier qualifies the beans of the classes that
 * were written with it, although they were compiled before it was one (section 11.5.1).
 */
class AddedQualifierOfCompiledBeansTest {

    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.TYPE, ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
    public @interface Marked {
        final class Literal extends AnnotationLiteral<Marked> implements Marked {
        }
    }

    @Marked
    @ApplicationScoped
    public static class MarkedBean {
    }

    public static class Qualifying implements Extension {
        void qualifier(@Observes BeforeBeanDiscovery event) {
            event.addQualifier(Marked.class);
        }
    }

    @Test
    void anAddedQualifierQualifiesTheBeansWrittenWithIt() {
        try (SeContainer container = SeContainerInitializer.newInstance().disableDiscovery()
            .addBeanClasses(MarkedBean.class).addExtensions(new Qualifying()).initialize()) {
            assertEquals(1, container.getBeanManager().getBeans(MarkedBean.class, new Marked.Literal()).size());
        }
    }
}

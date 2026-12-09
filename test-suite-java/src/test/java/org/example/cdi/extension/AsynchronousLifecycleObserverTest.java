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
import jakarta.enterprise.event.ObservesAsync;
import jakarta.enterprise.inject.se.SeContainerInitializer;
import jakarta.enterprise.inject.spi.AfterBeanDiscovery;
import jakarta.enterprise.inject.spi.BeforeShutdown;
import jakarta.enterprise.inject.spi.DefinitionException;
import jakarta.enterprise.inject.spi.Extension;
import jakarta.enterprise.inject.spi.ProcessInjectionPoint;
import jakarta.enterprise.inject.spi.ProcessObserverMethod;
import jakarta.enterprise.inject.spi.ProcessProducer;
import jakarta.enterprise.inject.spi.ProcessProducerMethod;
import jakarta.enterprise.inject.spi.ProcessSyntheticBean;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * An extension that observes a container lifecycle event asynchronously is a definition error (section 11.5),
 * rather than an observer never notified.
 */
class AsynchronousLifecycleObserverTest {

    @Dependent
    public static class Plain {
    }

    public static class Asynchronous implements Extension {
        void seen(@ObservesAsync AfterBeanDiscovery event) {
        }
    }

    public static class AsynchronousShutdown implements Extension {
        void seen(@ObservesAsync BeforeShutdown event) {
        }
    }

    public static class AsynchronousProducerMethod implements Extension {
        void seen(@ObservesAsync ProcessProducerMethod<?, ?> event) {
        }
    }

    public static class AsynchronousSyntheticBean implements Extension {
        void seen(@ObservesAsync ProcessSyntheticBean<?> event) {
        }
    }

    public static class AsynchronousObserverMethod implements Extension {
        void seen(@ObservesAsync ProcessObserverMethod<?, ?> event) {
        }
    }

    public static class AsynchronousInjectionPoint implements Extension {
        void seen(@ObservesAsync ProcessInjectionPoint<?, ?> event) {
        }
    }

    public static class AsynchronousProducer implements Extension {
        void seen(@ObservesAsync ProcessProducer<?, ?> event) {
        }
    }

    @Test
    void anAsynchronousObserverOfALifecycleEventIsADefinitionError() {
        assertDefinitionError(new Asynchronous());
    }

    /**
     * Every container lifecycle event of section 11.5, and not only those a compile-time container fires to a
     * portable extension: an asynchronous observer of {@code BeforeShutdown} is as much a definition error.
     */
    @Test
    void anAsynchronousObserverOfAnyContainerLifecycleEventIsADefinitionError() {
        for (Extension extension : List.of(new AsynchronousShutdown(), new AsynchronousProducerMethod(),
            new AsynchronousSyntheticBean(), new AsynchronousObserverMethod(), new AsynchronousInjectionPoint(),
            new AsynchronousProducer())) {
            assertDefinitionError(extension);
        }
    }

    private static void assertDefinitionError(Extension extension) {
        assertThrows(DefinitionException.class, () -> SeContainerInitializer.newInstance().disableDiscovery()
            .addBeanClasses(Plain.class).addExtensions(extension).initialize().close(),
            extension.getClass().getSimpleName());
    }
}

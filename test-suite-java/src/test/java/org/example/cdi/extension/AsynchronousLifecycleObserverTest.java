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
import jakarta.enterprise.inject.spi.DefinitionException;
import jakarta.enterprise.inject.spi.Extension;
import org.junit.jupiter.api.Test;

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

    @Test
    void anAsynchronousObserverOfALifecycleEventIsADefinitionError() {
        assertThrows(DefinitionException.class, () -> SeContainerInitializer.newInstance().disableDiscovery()
            .addBeanClasses(Plain.class).addExtensions(new Asynchronous()).initialize().close());
    }
}

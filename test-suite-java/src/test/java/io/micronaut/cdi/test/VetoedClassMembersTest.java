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

import io.micronaut.context.ApplicationContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A vetoed class is no bean (section 2.12.2), so it has no observer methods and no injection points to be held to
 * the rules of: an observer method or an injection point it declares that would be a definition error on a bean is
 * none on it.
 */
class VetoedClassMembersTest {

    @Test
    void theObserverMethodsOfAVetoedClassAreNotValidated() {
        try (ApplicationContext context = InMemoryDeployment.start("valid.Listener", """
            package valid;

            @jakarta.enterprise.inject.Vetoed
            @jakarta.enterprise.context.ApplicationScoped
            public class Listener {
                void hear(@jakarta.enterprise.event.Observes String text,
                          @jakarta.enterprise.event.Observes Integer number) {
                }
            }
            """)) {
            assertTrue(context.isRunning());
        }
    }

    @Test
    void theInjectionPointsOfAVetoedClassAreNotValidated() {
        try (ApplicationContext context = InMemoryDeployment.start("valid.Holder", """
            package valid;

            @jakarta.enterprise.inject.Vetoed
            @jakarta.enterprise.context.ApplicationScoped
            public class Holder {
                @jakarta.inject.Inject
                jakarta.enterprise.inject.spi.InjectionPoint point;
            }
            """)) {
            assertTrue(context.isRunning());
        }
    }
}

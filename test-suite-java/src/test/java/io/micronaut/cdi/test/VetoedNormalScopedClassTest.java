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
 * A class that is no bean, here a vetoed one, is not held to the rules of a normal scope it declares (section 3.1.1):
 * its public field is no definition error.
 */
class VetoedNormalScopedClassTest {

    @Test
    void aVetoedClassIsNotHeldToTheRulesOfItsNormalScope() {
        try (ApplicationContext context = InMemoryDeployment.start("valid.Consumer", """
            package valid;

            @jakarta.enterprise.context.Dependent
            public class Consumer {

                @jakarta.enterprise.inject.Vetoed
                @jakarta.enterprise.context.ApplicationScoped
                public static class Vetoed {
                    public int calls;
                }
            }
            """)) {
            assertTrue(context.isRunning());
        }
    }
}

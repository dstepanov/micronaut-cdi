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
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.UnproxyableResolutionException;
import jakarta.enterprise.inject.spi.BeanManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * A product of a normal scope whose type a client proxy cannot extend is an unproxyable resolution, as an unproxyable
 * class bean is (section 3.11): a lookup throws, and an injection point of it is a deployment problem.
 */
class UnproxyableNormalScopedProductTest {

    @Test
    void aProductOfANormalScopeThatCannotBeProxiedIsAnUnproxyableResolution() throws Exception {
        try (ApplicationContext context = InMemoryDeployment.start("valid.Consumer", """
            package valid;

            @jakarta.enterprise.context.Dependent
            public class Consumer {

                public static class Fixed {
                    public final int value() {
                        return 1;
                    }
                }

                @jakarta.enterprise.inject.Produces
                @jakarta.enterprise.context.ApplicationScoped
                Fixed fixed() {
                    return new Fixed();
                }
            }
            """)) {
            Class<?> fixed = context.getClassLoader().loadClass("valid.Consumer$Fixed");
            Instance<Object> instance = context.getBean(BeanManager.class).createInstance();
            assertThrows(UnproxyableResolutionException.class, () -> instance.select(fixed).get());
        }
        DeploymentValidationTest.assertRejected("""
            package invalid;

            @jakarta.enterprise.context.Dependent
            public class Consumer {

                @jakarta.inject.Inject
                Fixed fixed;

                public static class Fixed {
                    public final int value() {
                        return 1;
                    }
                }

                @jakarta.enterprise.context.Dependent
                public static class Factory {
                    @jakarta.enterprise.inject.Produces
                    @jakarta.enterprise.context.ApplicationScoped
                    Fixed fixed() {
                        return new Fixed();
                    }
                }
            }
            """, "cannot be proxied");
    }
}

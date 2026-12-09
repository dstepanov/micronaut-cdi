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
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.UnproxyableResolutionException;
import jakarta.enterprise.inject.spi.Bean;
import jakarta.enterprise.inject.spi.BeanManager;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    /**
     * A normal scope carried by a stereotype is taken off an unproxyable bean the way one written on it is, and the
     * rest of what the stereotype carries stays: the stereotype itself, and the name it defaults. The whole
     * stereotype was taken off a producer, and the class was refused as it compiled.
     */
    @Test
    void anUnproxyableBeanKeepsTheStereotypeThatCarriesItsNormalScope() throws Exception {
        try (ApplicationContext context = InMemoryDeployment.start("valid.Consumer", """
            package valid;

            import java.lang.annotation.ElementType;
            import java.lang.annotation.Retention;
            import java.lang.annotation.RetentionPolicy;
            import java.lang.annotation.Target;

            @jakarta.enterprise.inject.Stereotype
            @jakarta.inject.Named
            @jakarta.enterprise.context.ApplicationScoped
            @Retention(RetentionPolicy.RUNTIME)
            @Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD})
            @interface Model {
            }

            @jakarta.enterprise.context.Dependent
            public class Consumer {

                public static final class Fixed {
                }

                @Model
                public static final class Sealed {
                }

                @jakarta.enterprise.inject.Produces
                @Model
                Fixed fixed() {
                    return new Fixed();
                }
            }
            """)) {
            BeanManager manager = context.getBean(BeanManager.class);
            Class<?> model = context.getClassLoader().loadClass("valid.Model");
            Bean<?> fixed = manager.getBeans("fixed").iterator().next();
            assertEquals(Set.of(model), fixed.getStereotypes());
            assertEquals(ApplicationScoped.class, fixed.getScope());
            Bean<?> sealed = manager.getBeans("sealed").iterator().next();
            assertEquals(Set.of(model), sealed.getStereotypes());
            assertEquals(ApplicationScoped.class, sealed.getScope());
            Instance<Object> instance = manager.createInstance();
            assertThrows(UnproxyableResolutionException.class,
                () -> instance.select(context.getClassLoader().loadClass("valid.Consumer$Fixed")).get());
            assertThrows(UnproxyableResolutionException.class,
                () -> instance.select(context.getClassLoader().loadClass("valid.Consumer$Sealed")).get());
        }
    }
}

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
package io.micronaut.cdi.test.bce;

import io.micronaut.annotation.processing.test.JavaParser;
import jakarta.enterprise.inject.build.compatible.spi.BuildCompatibleExtension;
import jakarta.enterprise.inject.build.compatible.spi.InterceptorInfo;
import jakarta.enterprise.inject.build.compatible.spi.Registration;
import jakarta.enterprise.inject.spi.InterceptionType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The registration phase is told that an interceptor with an {@code AroundTimeout} method intercepts timeouts.
 */
class AroundTimeoutInterceptorInfoTest {

    @Test
    void anInterceptorWithAnAroundTimeoutMethodInterceptsTimeouts() {
        Describing.described.clear();
        try (JavaParser parser = ExtensionCompilation.of(Describing.class)) {
            parser.generate("timed.Subject", """
                package timed;

                public class Subject {

                    @jakarta.interceptor.InterceptorBinding
                    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
                    @java.lang.annotation.Target({java.lang.annotation.ElementType.TYPE,
                        java.lang.annotation.ElementType.METHOD})
                    public @interface Timed {
                    }

                    @Timed
                    @jakarta.interceptor.Interceptor
                    @jakarta.annotation.Priority(1)
                    public static class Timing {
                        @jakarta.interceptor.AroundTimeout
                        Object timeout(jakarta.interceptor.InvocationContext context) throws Exception {
                            return context.proceed();
                        }
                    }
                }
                """);
        }
        assertEquals(List.of("timeout=true"), Describing.described);
    }

    public static class Describing implements BuildCompatibleExtension {
        static final List<String> described = new ArrayList<>();

        @Registration(types = Object.class)
        public void interceptor(InterceptorInfo interceptor) {
            if (interceptor.declaringClass().name().startsWith("timed.")) {
                described.add("timeout=" + interceptor.intercepts(InterceptionType.AROUND_TIMEOUT));
            }
        }
    }
}

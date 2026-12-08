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

import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.se.SeContainer;
import jakarta.enterprise.inject.se.SeContainerInitializer;
import jakarta.enterprise.inject.spi.Extension;
import org.junit.jupiter.api.Test;
import jakarta.enterprise.inject.spi.ProcessAnnotatedType;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InterceptorBinding;
import jakarta.interceptor.InvocationContext;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An interceptor class is a type the container discovers, and an extension is told about it with
 * {@code ProcessAnnotatedType} (section 11.5.6), although it is never injected.
 */
class InterceptorProcessAnnotatedTypeTest {

    @InterceptorBinding
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.TYPE, ElementType.METHOD})
    public @interface Watched {
    }

    @Watched
    @Interceptor
    @Priority(Interceptor.Priority.APPLICATION)
    public static class WatchingInterceptor {
        @AroundInvoke
        Object around(InvocationContext context) throws Exception {
            return context.proceed();
        }
    }

    public static class Watching implements Extension {
        final AtomicBoolean interceptorSeen = new AtomicBoolean();

        void interceptor(@Observes ProcessAnnotatedType<WatchingInterceptor> event) {
            interceptorSeen.set(true);
        }
    }

    @Test
    void anInterceptorIsToldAboutWithProcessAnnotatedType() {
        Watching watching = new Watching();
        try (SeContainer container = SeContainerInitializer.newInstance().disableDiscovery()
            .addBeanClasses(WatchingInterceptor.class).enableInterceptors(WatchingInterceptor.class)
            .addExtensions(watching).initialize()) {
            assertTrue(watching.interceptorSeen.get());
        }
    }
}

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

import io.micronaut.annotation.processing.test.JavaParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two stereotypes of a bean that declare different default scopes are a definition error unless the bean declares a
 * scope of its own (section 2.7.1.1). That holds for a scope the application declares as it does for one of the
 * specification's: only the built-in scopes were compared.
 */
class StereotypeScopeConflictTest {

    @Test
    void stereotypesDeclaringDifferentScopesOfTheApplicationAreADefinitionError() {
        String error = compileFailure("""
            package invalid;

            import java.lang.annotation.ElementType;
            import java.lang.annotation.Retention;
            import java.lang.annotation.RetentionPolicy;
            import java.lang.annotation.Target;

            @jakarta.enterprise.context.NormalScope
            @Retention(RetentionPolicy.RUNTIME)
            @Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD})
            @interface Weekly {
            }

            @jakarta.inject.Scope
            @Retention(RetentionPolicy.RUNTIME)
            @Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD})
            @interface Monthly {
            }

            @jakarta.enterprise.inject.Stereotype
            @Weekly
            @Retention(RetentionPolicy.RUNTIME)
            @Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD})
            @interface Report {
            }

            @jakarta.enterprise.inject.Stereotype
            @Monthly
            @Retention(RetentionPolicy.RUNTIME)
            @Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD})
            @interface Invoice {
            }

            @Report
            @Invoice
            public class Subject {
            }
            """);
        assertTrue(error.contains("carries stereotypes naming different default scopes"), error);
    }

    private static String compileFailure(String source) {
        try (JavaParser parser = new JavaParser()) {
            return assertThrows(RuntimeException.class, () -> parser.generate("invalid.Subject", source))
                .getMessage();
        }
    }
}

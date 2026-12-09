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
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.RequestScoped;
import jakarta.enterprise.inject.Stereotype;
import jakarta.enterprise.inject.build.compatible.spi.BuildCompatibleExtension;
import jakarta.enterprise.inject.build.compatible.spi.Parameters;
import jakarta.enterprise.inject.build.compatible.spi.Synthesis;
import jakarta.enterprise.inject.build.compatible.spi.SyntheticBeanCreator;
import jakarta.enterprise.inject.build.compatible.spi.SyntheticComponents;
import jakarta.enterprise.inject.build.compatible.spi.SyntheticInjections;
import org.junit.jupiter.api.Test;

import javax.tools.Diagnostic;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A synthetic bean is held to the rule of section 2.7.1.1 as a bean a class declares is: two of its stereotypes
 * declaring different default scopes, with no scope set by the extension, are a definition error. The scope of the
 * first stereotype was taken.
 */
class SyntheticStereotypeScopeConflictTest {

    @Test
    void stereotypesOfASyntheticBeanDeclaringDifferentScopesAreADefinitionError() {
        try (JavaParser parser = ExtensionCompilation.of(Conflicting.class)) {
            assertThrows(RuntimeException.class, () -> parser.generate("conflicting.Subject", """
                package conflicting;

                public class Subject {
                }
                """));
            String errors = parser.getDiagnosticCollector().getDiagnostics().stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                .map(diagnostic -> diagnostic.getMessage(null))
                .collect(Collectors.joining("\n"));
            assertTrue(errors.contains("stereotypes naming different default scopes"), errors);
        }
    }

    /**
     * A stereotype declaring the application scope.
     */
    @Stereotype
    @ApplicationScoped
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Shared {
    }

    /**
     * A stereotype declaring the request scope.
     */
    @Stereotype
    @RequestScoped
    @Retention(RetentionPolicy.RUNTIME)
    public @interface PerRequest {
    }

    /**
     * The synthetic bean.
     */
    public static class Part {
    }

    /**
     * Creates the synthetic bean.
     */
    public static final class PartCreator implements SyntheticBeanCreator<Part> {
        @Override
        public Part create(SyntheticInjections injections, Parameters params) {
            return new Part();
        }
    }

    /**
     * Adds a synthetic bean with both stereotypes and no scope.
     */
    public static class Conflicting implements BuildCompatibleExtension {
        @Synthesis
        public void synthesise(SyntheticComponents components) {
            components.addBean(Part.class).type(Part.class).stereotype(Shared.class).stereotype(PerRequest.class)
                .createWith(PartCreator.class);
        }
    }
}

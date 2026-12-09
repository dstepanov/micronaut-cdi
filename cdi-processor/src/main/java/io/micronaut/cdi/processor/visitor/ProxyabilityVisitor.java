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
package io.micronaut.cdi.processor.visitor;

import io.micronaut.cdi.internal.metadata.CdiApplicationScope;
import io.micronaut.cdi.internal.metadata.CdiRequestScope;
import io.micronaut.cdi.internal.metadata.CdiUnproxyable;
import io.micronaut.cdi.processor.Cdi;
import io.micronaut.core.annotation.Internal;
import io.micronaut.inject.ast.ClassElement;
import io.micronaut.inject.ast.ConstructorElement;
import io.micronaut.inject.ast.Element;
import io.micronaut.inject.ast.ElementQuery;
import io.micronaut.inject.ast.FieldElement;
import io.micronaut.inject.ast.MethodElement;
import io.micronaut.inject.ast.ProxyRestriction;
import io.micronaut.inject.visitor.TypeElementQuery;
import io.micronaut.inject.visitor.TypeElementVisitor;
import io.micronaut.inject.visitor.VisitorContext;
import org.jspecify.annotations.Nullable;

/**
 * The unproxyable bean types of section 3.11, detected as the class compiles: a bean in a normal scope, and a
 * bean whose methods are intercepted, is reached through a proxy, and a class the proxy cannot extend is a
 * deployment problem — which is what a container reports as it deploys, and deployment is compilation here.
 *
 * <p>Micronaut's own writer rejects a final class and a public final method with advice; what it does not
 * reject — a missing or private no-parameter constructor, and a final method of any other visibility — is
 * rejected here, because a proxy of the specification extends the class through that constructor and overrides
 * those methods.</p>
 *
 * @author Denis Stepanov
 * @since 1.0
 */
@Internal
public final class ProxyabilityVisitor implements TypeElementVisitor<Object, Object> {

    @Override
    public TypeElementQuery query() {
        return TypeElementQuery.onlyClass();
    }

    @Override
    public VisitorKind getVisitorKind() {
        return VisitorKind.ISOLATING;
    }

    @Override
    public int getOrder() {
        return LOWEST_PRECEDENCE - 140;
    }

    @Override
    public void visitClass(ClassElement element, VisitorContext context) {
        if (element.isAbstract() || element.isInterface() || element.isEnum()) {
            return;
        }
        // a class that is no bean (section 3.1.1) is not held to the rules of a normal scope it declares, or
        // inherits: what would have it proxied is still taken off where the proxy cannot exist
        boolean bean = !SpecificationBeans.isVetoed(element) && SpecificationBeans.hasABeanConstructor(element)
            && !element.hasDeclaredAnnotation("jakarta.decorator.Decorator");
        if (element.hasDeclaredAnnotation("jakarta.interceptor.Interceptor")) {
            // an interceptor class is invoked, not proxied
            return;
        }
        boolean normalScoped = SpecificationBeans.isNormalScoped(element);
        boolean intercepted = element.hasStereotype("jakarta.interceptor.InterceptorBinding");
        if (!normalScoped && !(intercepted && SpecificationBeans.hasScopeOfTheSpecification(element))) {
            return;
        }
        String reached = normalScoped ? "its normal scope" : "the interception of its methods";
        if (normalScoped && bean) {
            for (FieldElement field
                : element.getEnclosedElements(ElementQuery.ALL_FIELDS)) {
                if (field.isPublic() && !field.isStatic()) {
                    // section 2.7: a bean in a normal scope is reached only through its proxy, and a public
                    // field would be read past it — a definition error, unlike the unproxyable types below
                    context.fail("The bean " + element.getName() + " declares the public field "
                        + field.getName() + " and a normal scope: a public field is read without the proxy "
                        + "a normal scope requires (section 2.7)", field);
                    return;
                }
            }
        }
        String unproxyable = whyUnproxyable(element, normalScoped);
        if (unproxyable == null) {
            return;
        }
        if (!normalScoped) {
            if (!bean) {
                return;
            }
            // an intercepted bean that cannot be proxied cannot be intercepted at all, which is the
            // deployment problem the message names
            context.fail("The bean " + element.getName() + " cannot be proxied for " + reached
                + ": " + unproxyable + " (section 3.11)", element);
            return;
        }
        // section 3.11 has an unproxyable bean in a normal scope deploy anyway: it fails only when a
        // contextual reference is asked for — or, at an injection point, as a deployment problem the
        // deployment validation reports. The proxy Micronaut would have written cannot exist, so the
        // annotations that would have had it written are taken off, and why is remembered instead
        String reason = "The bean " + element.getName() + " cannot be proxied for its normal scope: "
            + unproxyable + " (section 3.11)";
        // the proxy Micronaut would have written cannot exist, so everything that would have had it written —
        // the scope annotations, which carry the proxying — is taken off, and why is remembered instead. The
        // bean stays a bean: it deploys, and every attempt at a contextual reference reads the reason and
        // throws the UnproxyableResolutionException of section 3.11
        markUnproxyable(element, reason);
    }

    /**
     * Checks a producer in a normal scope the way a class bean is checked: a product whose type a client proxy
     * cannot extend is a bean that deploys, and every attempt at a contextual reference of it - an injection point the
     * deployment validation reports, a lookup - is the {@code UnproxyableResolutionException} of section 3.11.
     *
     * @param producer The producer, its scope written
     * @param produced The type it produces
     */
    static void checkProducer(Element producer, ClassElement produced) {
        if (produced.isInterface() && !produced.isArray()) {
            // a proxy implements an interface, whatever it declares
            return;
        }
        String unproxyable = whyUnproxyable(produced, true);
        if (unproxyable == null) {
            return;
        }
        markUnproxyable(producer, "The product of " + producer.getName() + " cannot be proxied for its normal "
            + "scope: " + unproxyable + " (section 3.11)");
    }

    private static void markUnproxyable(Element element, String reason) {
        // the proxying and what it brings are taken off, and nothing else: a stereotype carrying the normal scope
        // carries the name, the alternative or the interceptor bindings of the bean as well, which stay
        CdiScopeVisitor.takeOffTheNormalScopeItOverrides(element);
        element.removeAnnotation(Cdi.REQUEST_SCOPED);
        element.removeAnnotation(Cdi.APPLICATION_SCOPED);
        element.removeAnnotation(CdiRequestScope.class);
        element.removeAnnotation(CdiApplicationScope.class);
        element.annotate("io.micronaut.context.annotation.Prototype");
        element.annotate(CdiUnproxyable.class, builder -> builder.value(reason));
    }

    /**
     * What of section 3.11 the class lacks, or {@code null} when a proxy can extend it.
     */
    private static @Nullable String whyUnproxyable(ClassElement element,
                                                                                boolean normalScoped) {
        // what Micronaut tells of the type itself; the constructors and the methods are the specification's to judge
        ProxyRestriction restriction = element.getProxyRestriction().orElse(null);
        if (restriction != null) {
            return switch (restriction) {
                case FINAL -> "the class is final and a proxy extends it";
                // a sealed class permits only the subclasses it names, and the proxy is none of them
                case SEALED -> "the class is sealed and a proxy extends it";
                case ENUM -> "the class is an enum and a proxy extends it";
                case PRIMITIVE -> "the type is primitive and a proxy extends it";
                case ARRAY -> "the type is an array and a proxy extends it";
            };
        }
        ConstructorElement noArguments = null;
        boolean injectConstructor = false;
        for (ConstructorElement constructor : element.getEnclosedElements(ElementQuery.CONSTRUCTORS)) {
            if (constructor.getParameters().length == 0) {
                noArguments = constructor;
            }
            if (SpecificationBeans.isInjected(constructor)) {
                injectConstructor = true;
            }
        }
        boolean reachableNoArguments = noArguments != null && !noArguments.isPrivate();
        if (normalScoped && !reachableNoArguments) {
            // the client proxy of section 3.11 extends the class through the constructor without parameters
            return "a proxy extends the class through a non-private constructor without parameters, "
                + "and there is none";
        }
        if (!normalScoped && !reachableNoArguments && !injectConstructor) {
            // an interception proxy is created through the bean constructor, and this class has none a bean
            // could be created through
            return "a proxy extends the class through a non-private constructor without parameters or the "
                + "bean constructor, and there is neither";
        }
        for (MethodElement method : element.getEnclosedElements(ElementQuery.ALL_METHODS)) {
            if (method.isFinal() && !method.isPrivate() && !method.isStatic()) {
                return "the method " + method.getName() + " is final and a proxy overrides every method";
            }
        }
        return null;
    }
}

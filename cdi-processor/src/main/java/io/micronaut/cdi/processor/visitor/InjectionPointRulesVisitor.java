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

import io.micronaut.cdi.internal.metadata.CdiScope;
import io.micronaut.cdi.processor.Cdi;
import io.micronaut.core.annotation.AnnotationMetadata;
import io.micronaut.core.annotation.AnnotationUtil;
import io.micronaut.core.annotation.AnnotationValue;
import io.micronaut.core.annotation.Internal;
import io.micronaut.inject.ast.ClassElement;
import io.micronaut.inject.ast.ConstructorElement;
import io.micronaut.inject.ast.Element;
import io.micronaut.inject.ast.ElementQuery;
import io.micronaut.inject.ast.FieldElement;
import io.micronaut.inject.ast.MemberElement;
import io.micronaut.inject.ast.MethodElement;
import io.micronaut.inject.ast.ParameterElement;
import io.micronaut.inject.ast.WildcardElement;
import io.micronaut.inject.visitor.TypeElementQuery;
import io.micronaut.inject.visitor.TypeElementVisitor;
import io.micronaut.inject.visitor.VisitorContext;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * The definition errors of section 2.5 that live on an injection point, detected as the class compiles: a
 * container detects them as it deploys, and deployment is compilation here.
 *
 * <ul>
 * <li>an injection point whose declared type is a type variable (2.5.2.1);</li>
 * <li>a raw {@code Instance}, which names no type to look up (4.10);</li>
 * <li>{@code @Named} without a value somewhere the default — the name of the field — cannot apply
 * (2.6.1);</li>
 * <li>injection point metadata in a bean of a normal scope, which outlives any one injection point
 * (2.5.2.5), or in a disposer method, whose parameter is being destroyed rather than injected
 * anywhere.</li>
 * </ul>
 *
 * @author Denis Stepanov
 * @since 1.0
 */
@Internal
public final class InjectionPointRulesVisitor implements TypeElementVisitor<Object, Object> {

    /**
     * The qualifiers a point of a built-in metadata type may declare and still be the built-in one's.
     */
    private static final Set<String> DEFAULT_QUALIFIERS = Cdi.withMicronautQualifiers(Cdi.DEFAULT);

    private static final String INSTANCE = "jakarta.enterprise.inject.Instance";
    private static final String EVENT = "jakarta.enterprise.event.Event";
    private static final String INJECTION_POINT = "jakarta.enterprise.inject.spi.InjectionPoint";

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
        return LOWEST_PRECEDENCE - 150;
    }

    @Override
    public void visitClass(ClassElement element, VisitorContext context) {
        if (element.isAbstract() || element.isInterface()) {
            // an abstract class is not a bean; its members become injection points through the concrete
            // classes that extend it, which are visited with the abstract class's variables resolved —
            // recording the unresolved form here would shadow that resolution
            return;
        }
        if (SpecificationBeans.isVetoed(element)) {
            // a vetoed class is no bean, and has no injection points to be held to the rules of (section 2.12.2)
            return;
        }
        if (!SpecificationBeans.isBeanOfTheSpecification(element)) {
            // a plain Micronaut class compiled alongside keeps Micronaut's rules: a named parameter without a
            // value, a qualified field without Inject, which Micronaut injects
            return;
        }
        leaveUninjected(element);
        boolean normalScoped = SpecificationBeans.isNormalScoped(element);
        boolean dependent = SpecificationBeans.isDependent(element);
        // a type variable of a generic class is resolved by whoever extends it, where the class is no bean of
        // its own; a bean has nothing to resolve its variable, and an injection point of it is the definition
        // error of CDI 4.1 section 5.2.3, as is one declared anywhere else
        boolean genericClass = !element.getDeclaredGenericPlaceholders().isEmpty() && !declaresABean(element);
        // a constructor's parameters are a bean's own injection points, held to the rules of the class
        InjectionSiteRules constructorRules = InjectionSiteRules.ofBean(element, normalScoped, dependent, genericClass);
        int injectedConstructors = 0;
        for (ConstructorElement constructor : element.getEnclosedElements(ElementQuery.CONSTRUCTORS)) {
            for (ParameterElement parameter : constructor.getParameters()) {
                if (parameter.hasDeclaredAnnotation(Cdi.OBSERVES)
                    || parameter.hasDeclaredAnnotation(Cdi.OBSERVES_ASYNC)
                    || parameter.hasDeclaredAnnotation(Cdi.DISPOSES)) {
                    // section 3.9: a bean constructor's parameters are all injection points — one that tries
                    // to observe or dispose is the definition error the kit deploys
                    context.fail("A bean constructor parameter may not be annotated Observes, ObservesAsync "
                        + "or Disposes (section 3.9)", parameter);
                }
            }
            if (isInjected(constructor)) {
                injectedConstructors++;
                if (injectedConstructors > 1) {
                    context.fail("A bean class may declare at most one constructor annotated Inject "
                        + "(section 3.9)", constructor);
                }
                for (ParameterElement parameter : constructor.getParameters()) {
                    checkParameter(parameter, constructor, constructorRules, context);
                }
            }
        }
        // the points a bean inherits are injected as its own are, by Micronaut where the class declaring them is no
        // bean of the specification, and are held to the same rules; a producer and a disposer are not inherited
        for (FieldElement field : element.getEnclosedElements(ElementQuery.ALL_FIELDS)) {
            if (isInjected(field)) {
                if (isDeclaredBy(field, element) && SpecificationBeans.isProducer(field)) {
                    // section 3.4.1: a field is a producer or an injection point, never both
                    context.fail("A field may not be annotated both Inject and Produces (section 3.4.1)",
                        field);
                }
                if (field.isFinal()) {
                    // CDI 4.1 section 3.6: an injected field is a non-static, non-final field, and Jakarta Dependency
                    // Injection has injectable fields not final; Micronaut would leave the field as it was
                    // initialized rather than inject it
                    context.fail("An injected field may not be final (CDI 4.1 section 3.6)", field);
                }
                checkType(field.getGenericField(), field, InjectionSiteRules.ofBean(element, normalScoped,
                    dependent, genericClass || resolvedByTheBean(field, element)), context);
            }
        }
        for (MethodElement method : element.getEnclosedElements(ElementQuery.ALL_METHODS)) {
            boolean injected = isInjected(method);
            boolean declared = isDeclaredBy(method, element);
            boolean producer = declared && SpecificationBeans.isProducer(method);
            boolean disposer = false;
            boolean observer = false;
            for (ParameterElement parameter : method.getParameters()) {
                // a producer and a disposer are the declaring bean's own, where an observer a bean inherits is
                // observed for the bean, and its injection points are the bean's
                disposer |= declared && parameter.hasDeclaredAnnotation(Cdi.DISPOSES);
                observer |= parameter.hasDeclaredAnnotation(Cdi.OBSERVES)
                    || parameter.hasDeclaredAnnotation(Cdi.OBSERVES_ASYNC);
            }
            if (!injected && !producer && !disposer && !observer) {
                continue;
            }
            if (injected && method.isStatic()) {
                // CDI 4.1 section 3.7.1: an initializer method is not static, and Micronaut would leave it uncalled
                context.fail("An initializer method may not be static (CDI 4.1 section 3.7.1)", method);
            }
            if (injected && producer) {
                // CDI 4.1 sections 3.2.2 and 3.7.1: a producer method is not an initializer method
                context.fail("A method may not be annotated both Inject and Produces (CDI 4.1 section 3.2.2)",
                    method);
            }
            if (injected && disposer) {
                // section 3.3.7: an initializer method is not a disposer
                context.fail("A method may not be annotated Inject and declare a disposed parameter "
                    + "(section 3.3.7)", method);
            }
            if (injected && !producer && !disposer && !observer
                && !method.getDeclaredTypeVariables().isEmpty()) {
                // section 3.10: an initializer method has no type parameters of its own
                context.fail("An initializer method may not be generic (section 3.10)", method);
            }
            String allowedMetadataType = null;
            if (producer) {
                allowedMetadataType = method.getGenericReturnType().getName();
            } else if (disposer) {
                for (ParameterElement parameter : method.getParameters()) {
                    if (parameter.hasDeclaredAnnotation(Cdi.DISPOSES)) {
                        allowedMetadataType = parameter.getGenericType().getName();
                        break;
                    }
                }
            }
            // what a produced bean is told of its injection point depends on the scope the producer declares,
            // rather than on the scope of the class
            InjectionSiteRules rules = new InjectionSiteRules(element,
                producer ? isNormalScopedProducer(method, context) : normalScoped,
                producer ? isDependentProducer(method, context) : dependent,
                genericClass || resolvedByTheBean(method, element), disposer, observer, allowedMetadataType);
            for (ParameterElement parameter : method.getParameters()) {
                if (parameter.hasDeclaredAnnotation(Cdi.DISPOSES)
                    || parameter.hasDeclaredAnnotation(Cdi.OBSERVES)
                    || parameter.hasDeclaredAnnotation(Cdi.OBSERVES_ASYNC)) {
                    // the disposed parameter is being destroyed and the observed one is the event: neither is
                    // an injection point
                    continue;
                }
                checkParameter(parameter, method, rules, context);
            }
        }
    }

    private void checkParameter(ParameterElement parameter, MethodElement method, InjectionSiteRules rules,
                                VisitorContext context) {
        String named = null;
        if (parameter.hasDeclaredAnnotation(AnnotationUtil.NAMED)) {
            named = parameter.stringValue(AnnotationUtil.NAMED).orElse("");
        } else if (parameter.hasDeclaredAnnotation("jakarta.inject.Named")) {
            named = parameter.stringValue("jakarta.inject.Named").orElse("");
        }
        if ("".equals(named)) {
            // a field's name is the default; a parameter has no name at runtime to default to
            context.fail("A parameter injection point that declares Named must name the bean it asks for: "
                + method.getDescription(true), parameter);
            return;
        }
        checkType(parameter.getGenericType(), parameter, rules, context);
    }

    /**
     * What CDI 5.0 makes a definition error of a wildcard at an {@code Event} or {@code Instance} injection point
     * (sections 5.6.1 and 9.2): {@code Event<?>} and {@code Event<? extends X>}, which name no type to fire,
     * {@code Instance<? super X>}, which names no type to look up, and an {@code Instance} of an event no injection
     * point may have - a raw one, or one of those two.
     *
     * @param type The type of the injection point
     * @return The problem, or {@code null} where there is none
     */
    private static @Nullable String wildcardProblemOf(ClassElement type) {
        if (EVENT.equals(type.getName())) {
            return eventWildcardProblemOf(type);
        }
        if (!INSTANCE.equals(type.getName()) || type.isRawType()) {
            return null;
        }
        ClassElement argument = type.getFirstTypeArgument().orElse(null);
        if (argument == null) {
            return null;
        }
        if (argument instanceof WildcardElement wildcard) {
            if (!wildcard.getLowerBounds().isEmpty()) {
                return "An Instance<? super X> names no type to look up (section 5.6.1)";
            }
            argument = wildcard.getUpperBounds().isEmpty() ? null : wildcard.getUpperBounds().get(0);
            if (argument == null) {
                return null;
            }
        }
        if (EVENT.equals(argument.getName())) {
            if (argument.isRawType()) {
                return "An Instance of a raw Event looks up an event no injection point may have (section 5.6.1)";
            }
            String problem = eventWildcardProblemOf(argument);
            if (problem != null) {
                return "An Instance looks up an event no injection point may have: " + problem;
            }
        }
        return null;
    }

    private static @Nullable String eventWildcardProblemOf(ClassElement event) {
        ClassElement argument = event.getFirstTypeArgument().orElse(null);
        if (argument instanceof WildcardElement wildcard && wildcard.getLowerBounds().isEmpty()) {
            return "An Event<?> or Event<? extends X> names no type to fire an event as (section 9.2)";
        }
        return null;
    }

    private void checkType(ClassElement type, Element at, InjectionSiteRules rules, VisitorContext context) {
        if (type.isGenericPlaceholder() && !rules.typeVariablesAllowed()) {
            context.fail("An injection point whose declared type is a type variable is a definition error "
                + "(section 2.5.2.1)", at);
            return;
        }
        if ((INSTANCE.equals(type.getName()) || EVENT.equals(type.getName())) && type.isRawType()) {
            context.fail("A raw " + type.getSimpleName() + " names no type: parameterize it with the type it "
                + "carries", at);
            return;
        }
        String wildcardProblem = wildcardProblemOf(type);
        if (wildcardProblem != null) {
            context.fail(wildcardProblem, at);
            return;
        }
        checkMetadataInjection(type, at, rules.declaring(), rules.allowedMetadataType(), context);
        if (!rules.observer() && "jakarta.enterprise.inject.spi.EventMetadata".equals(type.getName())
            && isQualifiedByDefault(at)) {
            // the metadata of an event exists only while an observer method is being notified: everywhere
            // else there is no event to describe
            context.fail("EventMetadata can only be injected into an observer method's parameter "
                + "(section 2.8.4)", at);
            return;
        }
        if (INJECTION_POINT.equals(type.getName())) {
            if (rules.normalScoped()) {
                context.fail("A bean of a normal scope outlives any one injection point and cannot be told "
                    + "which it is at (section 2.5.2.5)", at);
            } else if (!rules.dependent() && isQualifiedByDefault(at)) {
                context.fail("A bean of a pseudo-scope other than @Dependent outlives any one injection point and "
                    + "cannot be told which it is at (section 6.5.3)", at);
            } else if (rules.disposer()) {
                context.fail("A disposer method destroys its parameter rather than being injected anywhere, "
                    + "and has no injection point to be told of", at);
            }
        }
    }

    /**
     * Whether the point declares no qualifier but the default one: the built-in metadata beans are of the default
     * qualifier, and a point of their type with a qualifier of the application's asks for a bean of the application
     * (section 9.4.3).
     */
    private static boolean isQualifiedByDefault(Element at) {
        for (String qualifier : at.getAnnotationMetadata().getDeclaredMetadata()
            .getAnnotationNamesByStereotype(AnnotationUtil.QUALIFIER)) {
            if (!DEFAULT_QUALIFIERS.contains(qualifier)) {
                return false;
            }
        }
        return true;
    }

    /**
     * The rules of section 9.4, which say who may be told what about themselves: {@code Bean<X>} reaches the
     * bean whose class is X — or a producer or disposer of X — {@code Interceptor} and the intercepted
     * {@code Bean} reach only an interceptor, and the intercepted one says nothing more than {@code Bean<?>}.
     * {@code Decorator} and the decorated {@code Bean} reach only a decorator, which no class is here.
     */
    private void checkMetadataInjection(ClassElement type, Element at,
                                        ClassElement declaring,
                                        @Nullable String allowedMetadataType,
                                        VisitorContext context) {
        String name = type.getName();
        boolean interceptorClass = declaring.hasDeclaredAnnotation("jakarta.interceptor.Interceptor");
        boolean decoratorClass = declaring.hasDeclaredAnnotation("jakarta.decorator.Decorator");
        if ("jakarta.enterprise.inject.spi.Decorator".equals(name)) {
            if (!decoratorClass) {
                context.fail("Decorator metadata reaches only a decorator (section 9.4)", at);
            }
        } else if ("jakarta.enterprise.inject.spi.Bean".equals(name)) {
            Collection<ClassElement> arguments = type.getTypeArguments().values();
            ClassElement argument = arguments.isEmpty() ? null : arguments.iterator().next();
            if (at.hasDeclaredAnnotation("jakarta.enterprise.inject.Decorated")) {
                if (!decoratorClass) {
                    context.fail("The decorated Bean is the metadata of the bean a decorator wraps, "
                        + "which only a decorator has (section 9.4)", at);
                }
                return;
            }
            if (at.hasDeclaredAnnotation("jakarta.enterprise.inject.Intercepted")) {
                if (!interceptorClass) {
                    context.fail("The intercepted Bean is the metadata of the bean an interceptor wraps, "
                        + "which only an interceptor has (section 9.4)", at);
                } else if (!isUnboundedWildcard(argument)) {
                    context.fail("The intercepted bean may be any bean, and its metadata is asked for as "
                        + "Bean<?> (section 9.4)", at);
                }
                return;
            }
            if (type.isRawType() || argument == null || argument.isGenericPlaceholder()
                || argument instanceof WildcardElement) {
                return;
            }
            // a producer's or a disposer's parameter is handed the metadata of the bean produced or disposed of, any
            // other point that of the bean declaring it (section 5.5.8)
            String expected = allowedMetadataType != null ? allowedMetadataType : declaring.getName();
            if (!argument.getName().equals(expected)) {
                context.fail("A bean may only be told about itself: Bean<" + argument.getSimpleName()
                    + "> is not the metadata of " + (allowedMetadataType != null ? allowedMetadataType
                    : declaring.getSimpleName()) + " (section 5.5.8)", at);
            }
        } else if ("jakarta.enterprise.inject.spi.Interceptor".equals(name)) {
            Collection<ClassElement> arguments = type.getTypeArguments().values();
            ClassElement argument = arguments.isEmpty() ? null : arguments.iterator().next();
            if (!interceptorClass) {
                context.fail("Interceptor metadata reaches only an interceptor (section 9.4)", at);
            } else if (argument != null && !argument.isGenericPlaceholder()
                && !(argument instanceof WildcardElement)
                && !argument.getName().equals(declaring.getName())) {
                context.fail("An interceptor may only be told about itself (section 9.4)", at);
            }
        }
    }

    private static boolean isUnboundedWildcard(@Nullable ClassElement argument) {
        if (!(argument instanceof WildcardElement wildcard)) {
            return false;
        }
        if (!wildcard.getLowerBounds().isEmpty()) {
            return false;
        }
        List<? extends ClassElement> uppers = wildcard.getUpperBounds();
        return uppers.isEmpty() || uppers.size() == 1 && "java.lang.Object".equals(uppers.get(0).getName());
    }

    /**
     * Takes the qualifiers off the fields of a bean that are no injection point: CDI 4.1 section 3.6 has a field
     * injected where it is annotated {@code Inject}, and nowhere else, and a qualifier on any other field - one
     * written there, or one an extension added - qualifies nothing. Micronaut injects a field that declares a
     * qualifier, so one left in place would make the field an injection point. A producer field keeps its
     * qualifiers, which are those of the bean it produces.
     *
     * <p>A scanned class of a library, which is not held to the rules this visitor checks, has its fields left so
     * as well (see the registration of scanned classes).</p>
     *
     * @param element The bean class
     */
    public static void leaveUninjected(ClassElement element) {
        if (!element.hasAnnotation(CdiScope.class)) {
            return;
        }
        for (FieldElement field : element.getEnclosedElements(ElementQuery.ALL_FIELDS)) {
            if (field.isStatic() || field.isFinal() || SpecificationBeans.isInjected(field)
                || SpecificationBeans.isProducer(field)
                || field.hasStereotype("io.micronaut.context.annotation.Value")
                || field.hasStereotype("io.micronaut.context.annotation.Property")) {
                continue;
            }
            for (String qualifier : field.getAnnotationMetadata().getDeclaredMetadata()
                .getAnnotationNamesByStereotype(AnnotationUtil.QUALIFIER)) {
                field.removeAnnotation(qualifier);
            }
        }
    }

    /**
     * Whether the class is a bean in its own right: it declares a bean defining annotation, a scope or a
     * stereotype, rather than being only a class beans extend.
     */
    private static boolean declaresABean(ClassElement element) {
        return element.hasStereotype("jakarta.inject.Scope")
            || element.hasStereotype(Cdi.NORMAL_SCOPE)
            || element.hasStereotype(Cdi.STEREOTYPE);
    }

    /**
     * Whether the member is inherited from a generic class, whose variables the bean resolves: a point of such a
     * variable is of the type the bean gives it.
     */
    private static boolean resolvedByTheBean(MemberElement member, ClassElement element) {
        return !isDeclaredBy(member, element) && !member.getDeclaringType().getDeclaredGenericPlaceholders().isEmpty();
    }

    private static boolean isDeclaredBy(MemberElement member, ClassElement element) {
        return member.getDeclaringType().getName().equals(element.getName());
    }

    private static boolean isInjected(Element element) {
        return SpecificationBeans.isInjected(element);
    }

    /**
     * Whether what a producer method produces lives in a normal scope.
     *
     * <p>A produced bean has the scope the producer declares rather than the scope of the class that declares the
     * producer, and the two are different often enough to matter: a dependent instance produced by a method of an
     * application scoped bean may be told which injection point it was produced for (section 2.5.2.5), and
     * reading the class's scope instead would refuse it.</p>
     *
     * <p>It is read from the scope the producer declares, directly or through a stereotype, as the mappers read it
     * and as the annotation that declares it a normal scope says, rather than from what the visitor that reads
     * producers writes on it: that visitor runs after this one.</p>
     */
    private static boolean isNormalScopedProducer(MethodElement producer, VisitorContext context) {
        // read from what the member itself declares: the annotation metadata of a member carries what its class
        // declares as well, and the class's scope is the one this must not be answered with. A scope written on
        // the member wins over one a stereotype carries (section 2.7.2), and that is resolved as a class's is
        AnnotationMetadata declared = producer.getAnnotationMetadata().getDeclaredMetadata();
        AnnotationValue<CdiScope> written = declared.hasAnnotation(CdiScope.class)
            ? declared.getAnnotation(CdiScope.class) : null;
        if (written != null) {
            return written.booleanValue("normal").orElse(false);
        }
        AnnotationValue<CdiScope> resolved =
            CdiScopeVisitor.scopeRecordOf(producer, context);
        return resolved != null && resolved.booleanValue("normal").orElse(false);
    }

    /**
     * Whether a producer method produces dependent beans: it declares the dependent pseudo-scope, or no scope, which
     * leaves it dependent, read from what the member itself declares as {@link #isNormalScopedProducer} reads it.
     */
    private static boolean isDependentProducer(MethodElement producer, VisitorContext context) {
        AnnotationMetadata declared = producer.getAnnotationMetadata().getDeclaredMetadata();
        AnnotationValue<CdiScope> written = declared.hasAnnotation(CdiScope.class)
            ? declared.getAnnotation(CdiScope.class) : CdiScopeVisitor.scopeRecordOf(producer, context);
        return written == null || written.stringValue().map(Cdi.DEPENDENT::equals).orElse(false);
    }

    /**
     * The rules the injection points of one site - a constructor, a field, a method - are held to.
     *
     * <p>A disposer and an observer stay two flags rather than one role: a method that declares both a disposed
     * and an observed parameter is reported for that by the visitors that read them, and each rule here still
     * applies to it.</p>
     *
     * @param declaring            The bean class the points are injection points of
     * @param normalScoped         Whether the bean they are injected into lives in a normal scope, and outlives any
     *                             one injection point: for a producer method, the scope it produces in
     * @param dependent            Whether the bean they are injected into is dependent: for a producer method, the
     *                             scope it produces in
     * @param typeVariablesAllowed Whether a point may be of a type variable, which a class extending a generic
     *                             one resolves
     * @param disposer             Whether the site is a disposer method
     * @param observer             Whether the site is an observer method
     * @param allowedMetadataType  The type besides the declaring class whose {@code Bean} metadata the site may be
     *                             told: what a producer produces or a disposer disposes of
     */
    private record InjectionSiteRules(ClassElement declaring, boolean normalScoped, boolean dependent,
                                      boolean typeVariablesAllowed,
                                      boolean disposer, boolean observer, @Nullable String allowedMetadataType) {

        /**
         * The rules of a bean's own injection points: a constructor's parameters, a field.
         */
        static InjectionSiteRules ofBean(ClassElement declaring, boolean normalScoped, boolean dependent,
                                         boolean typeVariablesAllowed) {
            return new InjectionSiteRules(declaring, normalScoped, dependent, typeVariablesAllowed, false, false,
                null);
        }
    }
}

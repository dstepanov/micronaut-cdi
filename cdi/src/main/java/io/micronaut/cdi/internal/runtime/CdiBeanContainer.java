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
package io.micronaut.cdi.internal.runtime;

import io.micronaut.aop.InterceptedProxy;
import io.micronaut.cdi.MicronautBeanContainer;
import io.micronaut.cdi.MicronautEvent;
import io.micronaut.cdi.MicronautInstance;
import io.micronaut.cdi.internal.context.ApplicationScope;
import io.micronaut.cdi.internal.metadata.CdiBuiltIn;
import io.micronaut.cdi.internal.metadata.CdiName;
import io.micronaut.cdi.internal.metadata.CdiScope;
import io.micronaut.cdi.internal.metadata.CdiUnproxyable;
import io.micronaut.cdi.spi.CdiReflection;
import io.micronaut.cdi.spi.ExpressionLanguageBridge;
import io.micronaut.cdi.internal.type.SpecificationTypes;
import io.micronaut.cdi.internal.context.RequestScope;
import io.micronaut.cdi.internal.extension.ExtensionContexts;
import io.micronaut.context.BeanContext;
import io.micronaut.context.exceptions.BeanCreationException;
import io.micronaut.context.BeanDependencyGroup;
import io.micronaut.context.Qualifier;
import io.micronaut.core.annotation.AnnotationUtil;
import io.micronaut.core.annotation.AnnotationValue;
import io.micronaut.core.annotation.Internal;
import io.micronaut.core.type.Argument;
import io.micronaut.inject.BeanDefinition;
import io.micronaut.inject.ProxyBeanDefinition;
import io.micronaut.inject.qualifiers.Qualifiers;
import io.micronaut.interceptor.spi.InterceptorBindings;
import jakarta.el.ELResolver;
import jakarta.el.ExpressionFactory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.ContextNotActiveException;
import jakarta.enterprise.context.spi.Context;
import jakarta.enterprise.context.spi.Contextual;
import jakarta.enterprise.context.spi.CreationalContext;
import jakarta.enterprise.inject.AmbiguousResolutionException;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Stereotype;
import jakarta.enterprise.inject.UnproxyableResolutionException;
import jakarta.enterprise.inject.UnsatisfiedResolutionException;
import jakarta.enterprise.inject.spi.AnnotatedField;
import jakarta.enterprise.inject.spi.AnnotatedMember;
import jakarta.enterprise.inject.spi.AnnotatedMethod;
import jakarta.enterprise.inject.spi.AnnotatedParameter;
import jakarta.enterprise.inject.spi.AnnotatedType;
import jakarta.enterprise.inject.spi.BeanAttributes;
import jakarta.enterprise.inject.spi.Decorator;
import jakarta.enterprise.inject.spi.Extension;
import jakarta.enterprise.inject.spi.InjectionPoint;
import jakarta.enterprise.inject.spi.Bean;
import jakarta.enterprise.inject.spi.InjectionTargetFactory;
import jakarta.enterprise.inject.spi.InterceptionFactory;
import jakarta.enterprise.inject.spi.InterceptionType;
import jakarta.enterprise.inject.spi.Interceptor;
import jakarta.enterprise.inject.spi.ObserverMethod;
import jakarta.enterprise.inject.spi.el.ELAwareBeanManager;
import jakarta.enterprise.inject.spi.Prioritized;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.inject.spi.ProducerFactory;
import jakarta.inject.Inject;
import jakarta.interceptor.InterceptorBinding;
import org.jspecify.annotations.Nullable;

import java.lang.annotation.Annotation;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.Supplier;

/**
 * The container itself, as a program reaches it: the object of section 2.9.1, through which a bean can be looked
 * up, a scope asked about and a reference obtained.
 *
 * <p>It is a reading of the Micronaut bean context rather than a container of its own. Every question it answers
 * is one the bean context can answer, asked in the terms of the specification: a lookup by a type and a set of
 * qualifier annotations is a lookup by an argument and a Micronaut qualifier, and a bean is a
 * {@link CdiBean} over the bean definition that was compiled for it.</p>
 *
 * <p>What CDI Lite asks for is the {@code BeanContainer}; the {@code BeanManager} of CDI Full extends it, and is
 * implemented here as far as CDI Lite can answer it. That is worth having even in a module that implements only
 * Lite: a program written against the specification reaches for the manager, and the parts of it that are about
 * Lite are ones this container knows. The expression language operations, which CDI 5.0 keeps on
 * {@code ELAwareBeanManager} only, are delegated to the optional micronaut-cdi-el module, and fail with the name of
 * that module where it is absent. Everything else on it that
 * belongs to CDI Full — decorators, passivation, portable extensions and building a bean out of an annotated
 * type — says so rather than answering with an empty result that would read as there being none.</p>
 *
 * @author Denis Stepanov
 * @since 1.0
 */
@io.micronaut.context.annotation.Context
@CdiBuiltIn
@CdiScope("jakarta.enterprise.context.Dependent")
@Default
@Internal
public final class CdiBeanContainer implements ELAwareBeanManager, MicronautBeanContainer {

    private final BeanContext beanContext;
    private final ExtensionContexts extensionContexts;
    private final RecordedTypeIndex typeIndex;
    private final CompiledAnnotationTypes types;
    private final QualifierOverlay overlay;
    /**
     * The provider of the specification's entry point this container registered with as it started.
     */
    private final MicronautCDIProvider provider;
    private boolean validated;
    private final ObserverRegistry observers;
    /**
     * The contexts of the scopes: the views of the built-in ones and the ones extensions registered.
     */
    private final CdiContexts contexts;
    /**
     * The dependency groups lookups opened after their owner had already destroyed what it held - a lookup that
     * escaped the bean it was injected into, used after that bean was destroyed - which no owner closes: closed as
     * the container stops, the latest first, so that what they created is destroyed then (see Conformance).
     */
    private final Deque<BeanDependencyGroup> lateGroups = new ConcurrentLinkedDeque<>();

    @Inject
    public CdiBeanContainer(BeanContext beanContext, RequestScope requestScope,
                            ApplicationScope applicationScope, ObserverRegistry observers,
                            RecordedTypeIndex typeIndex, CompiledAnnotationTypes types,
                            QualifierOverlay overlay, ExtensionContexts extensionContexts) {
        this.beanContext = beanContext;
        this.observers = observers;
        this.typeIndex = typeIndex;
        this.types = types;
        this.overlay = overlay;
        this.extensionContexts = extensionContexts;
        this.contexts = new CdiContexts(beanContext, requestScope, applicationScope, extensionContexts);
        // the container of a running application is what CDI.current() resolves to, and there is nothing else
        // for it to resolve through: the specification's own entry point is static. It is registered with the
        // provider the API holds as the container starts, which is what makes this bean one Micronaut creates
        // eagerly rather than on demand
        this.provider = MicronautCDI.installedProvider();
        provider.started(this);
    }

    /**
     * Takes the container of a context that failed to start off what {@code CDI.current()} resolves to, where the
     * rollback of the start did not: the SE bootstrap rolls a failed start back with Micronaut's
     * {@code DefaultBeanContext.stopFailedStart}, which destroys the container with the other singletons, and this
     * is what is left for a container that registered itself and was never a singleton of the context, its creation
     * having failed after its constructor. Nothing is installed: where the specification's API holds no provider of
     * this module, the container registered with one of its own, which nothing reaches.
     *
     * @param beanContext The context that failed to start
     */
    public static void failedToStart(BeanContext beanContext) {
        MicronautCDIProvider held = MicronautCDI.heldProvider();
        if (held != null) {
            held.stoppedFor(beanContext);
        }
    }

    @PreDestroy
    void stopped() {
        Throwable failure = null;
        for (BeanDependencyGroup group = lateGroups.pollLast(); group != null; group = lateGroups.pollLast()) {
            try {
                group.close();
            } catch (RuntimeException | Error e) {
                if (failure == null) {
                    failure = e;
                } else if (failure != e) {
                    failure.addSuppressed(e);
                }
            }
        }
        // no longer what CDI.current() resolves to, whatever a group threw as it closed
        provider.stopped(this);
        if (failure instanceof Error error) {
            throw error;
        }
        if (failure != null) {
            throw (RuntimeException) failure;
        }
    }

    /**
     * Closes, as the container stops, a group a lookup opened after its owner had destroyed what it held, which no
     * owner closes.
     *
     * @param group The group
     */
    void closeAtShutdown(BeanDependencyGroup group) {
        lateGroups.add(group);
    }

    /**
     * Forgets a group {@link #closeAtShutdown} was handed that its owner closed after all.
     *
     * @param group The group
     */
    void forgetAtShutdown(BeanDependencyGroup group) {
        lateGroups.remove(group);
    }

    @Override
    public Object getReference(Bean<?> bean, Type beanType, CreationalContext<?> ctx) {
        boolean amongTheTypes = false;
        Argument<?> required = Argument.of(beanType);
        if (hasWildcard(required)) {
            // a parameterized type with a wildcard among its arguments is never a bean type (section 2.2.1)
            throw new IllegalArgumentException("The type " + beanType.getTypeName()
                + " has a wildcard, and is not among the bean types of " + bean);
        }
        List<Argument<?>> types = bean instanceof CdiBean<?> own ? own.types()
            : SpecificationTypes.argumentsOf(bean.getTypes());
        for (Argument<?> type : types) {
            if (type.equalsStructure(required)) {
                amongTheTypes = true;
                break;
            }
            // a raw request — a plain class, a primitive — is satisfied by the bean type it erases to, but a
            // parameterized request matches only exactly: a List<String> bean is not a List<Integer>
            if (CdiTypes.isClass(required)) {
                Class<?> beanRaw = CdiTypes.rawClassOf(type);
                if (beanRaw != null && CdiTypes.boxedOf(beanRaw) == CdiTypes.boxedOf(required.getType())
                    && asksNothingOfItsArguments(type)) {
                    amongTheTypes = true;
                    break;
                }
            }
        }
        if (!amongTheTypes && CdiTypes.isParameterized(required)) {
            // a bean type with variables among its arguments - a producer of List<T> - is a List<Spider> as well,
            // by the rules the bean was resolved with
            amongTheTypes = CdiAssignability.isTypeMatching(typeIndex(), types, required);
        }
        if (!amongTheTypes) {
            throw new IllegalArgumentException("The type " + beanType.getTypeName()
                + " is not among the bean types of " + bean);
        }
        if (bean instanceof CdiBean<?> cdiBean) {
            String unproxyable = cdiBean.definition().getAnnotationMetadata()
                .stringValue(CdiUnproxyable.class).orElse(null);
            if (unproxyable != null) {
                // section 3.11: a contextual reference to a bean in a normal scope is its client proxy, and
                // this bean cannot have one
                throw new UnproxyableResolutionException(unproxyable);
            }
            // the contextual reference to a bean in a normal scope is the client proxy, where creating the
            // bean — the Contextual contract — is creating the instance the proxy reaches for
            Object proxy = cdiBean.proxyReference();
            if (proxy != null) {
                return proxy;
            }
        }
        return create(bean, ctx);
    }

    private static boolean hasWildcard(Argument<?> type) {
        if (type.isWildcard()) {
            return true;
        }
        for (Argument<?> argument : type.getTypeParameters()) {
            if (hasWildcard(argument)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a bean type is assignable to its raw class as a required type (section 5.2.4): it is not
     * parameterized, or each of its arguments is {@code Object} or a type variable with no bound.
     */
    private static boolean asksNothingOfItsArguments(Argument<?> type) {
        for (Argument<?> argument : type.getTypeParameters()) {
            if (argument.getType() != Object.class || argument.isWildcard() || argument.getTypeParameters().length > 0) {
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static <T> T create(Bean<T> bean, CreationalContext<?> ctx) {
        if (bean instanceof CdiBean<T> cdiBean && !cdiBean.isDependent()) {
            // the contextual reference of a bean that has a scope is the instance of the scope
            return cdiBean.scopedInstance();
        }
        return bean.create((CreationalContext<T>) ctx);
    }

    @Override
    public <T> CreationalContext<T> createCreationalContext(@Nullable Contextual<T> contextual) {
        return new CdiCreationalContext<>(beanContext);
    }

    @Override
    public Set<Bean<?>> getBeans(Type beanType, Annotation... qualifiers) {
        return beansOf(beanType, wellFormed(CdiQualifier.ofInstances(types(), qualifiers)));
    }

    @Override
    public Set<Bean<?>> getBeans(Argument<?> beanType, AnnotationValue<?> qualifier,
                                 AnnotationValue<?>... qualifiers) {
        List<CdiQualifier> all = new ArrayList<>(qualifiers.length + 1);
        all.add(CdiQualifier.ofValue(types(), qualifier));
        all.addAll(qualifiersOf(qualifiers));
        return beansOf((Type) beanType, wellFormed(all));
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public Set<Bean<?>> getBeans(Argument<?> beanType, io.micronaut.context.Qualifier<?> qualifier) {
        // composed with the program's qualifier, which the bean context hands every eligible definition at once and
        // the type that was asked for, as Micronaut's own lookups hand it: a qualifier may choose among the
        // candidates - the closest type arguments - rather than test each on its own
        CdiBeanQualifier<Object> matching = matching(beanType, List.of(CdiQualifier.ANY));
        Set<Bean<?>> beans = new LinkedHashSet<>();
        for (BeanDefinition<?> definition : beanContext.getBeanDefinitions(matching.lookupType(),
            Qualifiers.byQualifiers(matching,
                (io.micronaut.context.Qualifier<Object>) qualifier))) {
            beans.add(beanOf(definition));
        }
        return beans;
    }

    /**
     * The beans of a type as the specification's API hands it over, read into Micronaut's form of it first.
     *
     * @param required           The required type
     * @param requiredQualifiers The required qualifiers
     * @return The beans
     * @throws IllegalArgumentException For a type that is not a class, a parameterized type, a wildcard, a type
     *                                  variable or an array of one
     */
    Set<Bean<?>> beansOf(Type required, List<CdiQualifier> requiredQualifiers) {
        // Micronaut's own form of a type is one of the types a lookup may be made by
        return beansOf(Argument.of(required), requiredQualifiers);
    }

    /**
     * The definition Micronaut's rules resolve a point left to them to ({@link Selection.Unselected#MICRONAUT}),
     * among the beans of Micronaut's own and by the qualifier Micronaut reads off the point.
     *
     * <p>The bean is then created through the definition, as a selected one is: the qualifier the definition was
     * found by is no part of the creation, where it would become part of the key a custom scope holds the instance
     * under, and the instance would be another one than Micronaut's own lookups of the bean find in the scope.
     * A definition declared with Micronaut's {@code @Any} is created through the definition as well, but for the
     * qualifier of the point ({@code getQualifiedBean}), which the bean context creates and holds such a bean for, as a
     * lookup by that qualifier would. A point with no qualifier is created through the definition alone, which the
     * bean context resolves for no qualifier, as a lookup by type alone (Micronaut Core 5.3, #14500): one instance
     * of an {@code @Any} singleton.</p>
     *
     * @param point     The injection point
     * @param qualifier The qualifier Micronaut handed over for it, or {@code null} to read it off the point
     * @param <T>       The bean type
     * @return The definition, or {@code null} where Micronaut's rules find none
     * @throws io.micronaut.context.exceptions.NonUniqueBeanException Where they find more than one
     */
    <T> @Nullable BeanDefinition<T> micronautDefinitionOf(Argument<T> point, @Nullable Qualifier<T> qualifier) {
        return beanContext.findBeanDefinition(point, NonCdiBeanQualifier.forPoint(point, qualifier)).orElse(null);
    }

    /**
     * Resolves a parameter the container selects ({@link #selectionFor}) - a bean's own point, a disposer's or an
     * observer's - creating the bean through whoever owns what is created for it: the bean selected through its
     * definition, a point left to Micronaut through the definition Micronaut's rules find
     * ({@link #micronautDefinitionOf}), and a point nothing satisfies as unsatisfied, or as {@code null} where it may
     * be.
     *
     * @param point       The parameter
     * @param qualifier   The qualifier Micronaut handed over for it, or {@code null} to read it off the point
     * @param nullable    Whether the parameter may be left {@code null}
     * @param creation    What creates the bean
     * @param unsatisfied The failure of a parameter nothing satisfies
     * @return The bean, the default of a primitive where a dependent producer returned {@code null} (section
     * 2.5.2.4)
     */
    @SuppressWarnings("unchecked")
    @Nullable Object resolveSelected(Argument<?> point, @Nullable Qualifier<?> qualifier, boolean nullable,
                                     Creation creation, Supplier<? extends RuntimeException> unsatisfied) {
        Argument<Object> argument = (Argument<Object>) point;
        Object bean = switch (selectionFor(argument)) {
            case Selection.Selected selected -> {
                // the definition CDI chose is resolved as it is, with no candidate lookup of its own: a qualifier
                // narrowing the candidates to it would become part of the key its scope holds the instance under
                BeanDefinition<Object> definition = (BeanDefinition<Object>) selected.definition();
                yield creation.of(definition, CdiInstance.askedAs(beanContext, argument, definition));
            }
            case Selection.Unselected.UNSATISFIED -> {
                if (nullable) {
                    yield null;
                }
                throw unsatisfied.get();
            }
            case Selection.Unselected.MICRONAUT -> {
                // no bean of the specification is a candidate: Micronaut's rules among the beans of Micronaut's own,
                // with the qualifier Micronaut read off the point
                Qualifier<Object> read = (Qualifier<Object>) qualifier;
                BeanDefinition<Object> definition = micronautDefinitionOf(argument, read);
                if (definition != null) {
                    // created through the definition for the qualifier of the point, which a bean of Micronaut's
                    // declared @Any is held and created for, as a lookup by it would, and any other ignores
                    Qualifier<Object> ofPoint = read != null ? read : Qualifiers.forArgument(argument);
                    yield ofPoint != null
                        ? creation.qualified(definition, argument, ofPoint)
                        : creation.of(definition, argument);
                }
                if (nullable) {
                    yield null;
                }
                // reported as Micronaut reports a point it finds no bean for
                yield creation.byLookup(argument, NonCdiBeanQualifier.forPoint(argument, read));
            }
        };
        return CdiResolution.orPrimitiveDefault(bean, point);
    }

    /**
     * What an injection point of a bean of the specification resolves to: a bean's own - a field, a parameter of
     * its constructor, of an initializer or of a producer - an observer's or a disposer's, which the processor
     * marks for this container to resolve ({@code ResolveWith}). The beans it is resolved among are the beans of
     * {@link #beansOf} for the full declared type of the point and the qualifiers it declares, and one is chosen
     * among them as {@link #resolve} chooses: section 5.2 resolves among the beans of the specification, and a
     * bean of Micronaut's own of the same type is no more than one Micronaut also has.
     *
     * <p>Where none of those beans is a bean of the specification - none is of the class of the point, or none of
     * the ones that are qualifies - the point is left to Micronaut's rules among the beans of Micronaut's own
     * ({@link Selection.Unselected#MICRONAUT}, resolved by {@link NonCdiBeanQualifier#forPoint}): a bean of the
     * specification the qualifiers of the point rejected is not admitted again by Micronaut's, by the prefix of its
     * name or by being primary. So is a type with a type variable among its arguments, which no bean type is.</p>
     *
     * <p>The container keeps nothing of it: the selection is made as the bean context looks up the concrete
     * candidate of the class of the point by a {@link SelectionQualifier}, and the bean context keeps what it
     * found and forgets it itself as definitions are registered or a development reload changes them. A qualifier
     * a portable extension added makes the qualifier another one. A point no bean satisfies is selected again each
     * time.</p>
     *
     * @param point The injection point
     * @return What it resolves to
     * @throws AmbiguousResolutionException Where more than one bean remains
     */
    Selection selectionFor(Argument<?> point) {
        CdiBeanQualifier<Object> matching;
        try {
            matching = matching(point, CdiQualifier.declared(point.getAnnotationMetadata()));
        } catch (IllegalArgumentException e) {
            // a type with a variable the declaring class gives a value the definition does not carry
            return Selection.Unselected.MICRONAUT;
        }
        Object added = overlay.state();
        Optional<BeanDefinition<Object>> selected = beanContext.findBeanDefinition(matching.lookupType(),
            new SelectionQualifier<>(this, matching, added, false));
        if (selected.isPresent()) {
            return new Selection.Selected(selected.get());
        }
        if (beanContext.findBeanDefinition(matching.lookupType(),
            new SelectionQualifier<>(this, matching, added, true)).isPresent()) {
            return Selection.Unselected.MICRONAUT;
        }
        // no bean satisfies the point, or there is no candidate of its class at all, which the bean context does
        // not hand a qualifier
        return select(matching);
    }

    /**
     * The selection of {@link #selectionFor} itself, made over the candidates of the class of the point.
     *
     * @param matching The qualifier of the point
     * @return What it resolves to
     * @throws AmbiguousResolutionException Where more than one bean remains
     */
    Selection select(CdiBeanQualifier<Object> matching) {
        Argument<?> point = matching.required();
        // the candidates of the class of the point as the bean context enumerates them, which the qualifier of
        // the specification is then applied to: the same as asking for the definitions with the qualifier
        Collection<BeanDefinition<Object>> ofClass = beanContext.getBeanDefinitions(matching.lookupType());
        Class<?> raw = CdiTypes.classOf(point);
        boolean specification = false;
        boolean micronaut = false;
        for (BeanDefinition<?> definition : ofClass) {
            if (!CdiBeanQualifier.isInjectable(definition) || !hasTypeOfClass(definition, raw)) {
                // an interceptor is a bean of the specification of its class, though never one a point is
                // injected with, and a definition the context only indexes under the class is no bean of it:
                // neither says anything of which rules the point is resolved by
                continue;
            }
            if (CdiResolution.isBeanOfTheSpecification(definition)) {
                specification = true;
            } else {
                micronaut = true;
            }
            if (specification && micronaut) {
                break;
            }
        }
        if (!specification) {
            return Selection.Unselected.MICRONAUT;
        }
        Set<Bean<?>> eligible = new LinkedHashSet<>();
        for (BeanDefinition<Object> definition : matching.filterQualified(Object.class, ofClass)) {
            eligible.add(beanOf(definition));
        }
        if (micronaut && ofTheSpecification(eligible).isEmpty()) {
            // the beans of the specification of the class are not among the ones the qualifiers admit, and the
            // beans of Micronaut's own of it are left to Micronaut's rules
            return Selection.Unselected.MICRONAUT;
        }
        Bean<?> selected = resolve(eligible);
        return selected == null ? Selection.Unselected.UNSATISFIED
            : new Selection.Selected(((CdiBean<?>) selected).definition());
    }

    /**
     * Whether the definition is a bean with a bean type of the class, a primitive and its wrapper taken as one: what
     * a bean type matching a class or a parameterized type of the class requires. The built-in event and lookup
     * answer the classes they are built for, and a type that names no class - an array of a variable - and
     * {@code Object}, which every bean has, are answered by every bean.
     */
    private boolean hasTypeOfClass(BeanDefinition<?> definition, @Nullable Class<?> raw) {
        if (raw == null || raw == Object.class) {
            return true;
        }
        if (definition instanceof AbstractCdiInjectionPointBeanDefinition<?> builtIn) {
            return builtIn.isBeanType(raw);
        }
        Class<?> boxed = CdiTypes.boxedOf(raw);
        for (Argument<?> type : beanOf(definition).types()) {
            Class<?> own = CdiTypes.classOf(type);
            if (own != null && CdiTypes.boxedOf(own) == boxed) {
                return true;
            }
        }
        return false;
    }

    /**
     * The definitions a lookup of the type with the qualifiers resolves among, as {@link #beansOf} has them: what
     * an {@code Instance} enumerates, narrowed further by the Micronaut qualifier a program narrowed it by.
     *
     * @param type       The type looked up
     * @param required   The qualifiers of the specification required
     * @param narrowedBy The Micronaut qualifier, or {@code null}
     * @param <T>        The bean type
     * @return The definitions, the alternatives not yet narrowed
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    <T> Collection<BeanDefinition<T>> definitionsOf(Argument<T> type, List<CdiQualifier> required,
                                                    io.micronaut.context.@Nullable Qualifier<?> narrowedBy) {
        CdiBeanQualifier<T> matching = matching(type, required);
        // the program's qualifier is handed every eligible definition at once, as Micronaut's own lookups hand it
        io.micronaut.context.Qualifier<T> qualifier = narrowedBy == null ? matching
            : Qualifiers.byQualifiers(matching,
                (io.micronaut.context.Qualifier<T>) narrowedBy);
        return beanContext.getBeanDefinitions(matching.lookupType(), qualifier);
    }

    /**
     * The beans of a type with the qualifiers, by the rules of section 2.4.2, before the alternatives have their
     * say: the one candidate selection of the container, which an injection point, an {@code Instance}, the bean
     * manager and the validation of the deployment all make. The bean context enumerates the candidates of the
     * class of the type, as it does for every lookup - less what is disabled, the targets of proxies, and a bean
     * another one replaces with Micronaut's {@code Replaces} - and the {@link CdiBeanQualifier qualifier of the
     * specification} keeps the ones it admits: one of whose recorded bean types matches the type - a type
     * Micronaut only indexes the definition under is none of them - and that has the qualifiers, with what a
     * portable extension added. An interceptor, which is never injected, is left out.
     *
     * @param beanType The required type
     * @param required The required qualifiers, none at all requiring the default qualifier
     * @return The beans
     * @throws IllegalArgumentException For a type with a type variable among its arguments
     */
    Set<Bean<?>> beansOf(Argument<?> beanType, List<CdiQualifier> required) {
        CdiBeanQualifier<Object> matching = matching(beanType, required);
        Set<Bean<?>> beans = new LinkedHashSet<>();
        for (BeanDefinition<?> definition : beanContext.getBeanDefinitions(matching.lookupType(), matching)) {
            beans.add(beanOf(definition));
        }
        return beans;
    }

    private <T> CdiBeanQualifier<T> matching(Argument<?> beanType, List<CdiQualifier> required) {
        CdiAssignability.requireNoTypeVariable(beanType);
        return CdiBeanQualifier.of(this, beanType, required);
    }

    private static Set<Bean<?>> ofTheSpecification(Set<Bean<?>> beans) {
        Set<Bean<?>> kept = new LinkedHashSet<>();
        for (Bean<?> bean : beans) {
            if (bean instanceof CdiBean<?> cdiBean && CdiResolution.isBeanOfTheSpecification(cdiBean.definition())) {
                kept.add(bean);
            }
        }
        return kept;
    }

    private List<CdiQualifier> qualifiersOf(AnnotationValue<?>... qualifiers) {
        List<CdiQualifier> all = new ArrayList<>(qualifiers.length);
        for (AnnotationValue<?> qualifier : qualifiers) {
            all.add(CdiQualifier.ofValue(types(), qualifier));
        }
        return all;
    }

    /**
     * What the specification requires of the qualifiers a lookup names: each is a qualifier, and no qualifier
     * type is named twice unless it is repeatable.
     */
    private List<CdiQualifier> wellFormed(List<CdiQualifier> qualifiers) {
        CdiQualifier.requireWellFormed(types(), List.of(), qualifiers);
        return qualifiers;
    }

    /**
     * The generic hierarchies of the classes the application was compiled with, which types are compared by.
     *
     * @return The index of this container
     */
    RecordedTypeIndex typeIndex() {
        return typeIndex;
    }

    /**
     * The qualifiers portable extensions added, which every bean's qualifiers are read with.
     *
     * @return The overlay
     */
    /**
     * The contexts of the container's scopes.
     *
     * @return The contexts
     */
    CdiContexts contexts() {
        return contexts;
    }

    QualifierOverlay overlay() {
        return overlay;
    }

    /**
     * What the application was compiled with of each qualifier and interceptor binding type.
     */
    private CompiledAnnotationTypes types() {
        return types;
    }

    /**
     * The container's bean for the given definition: the one {@code getBeans} answers with. The definition of the
     * class of a bean in a normal scope - what its client proxy stands in front of, which a resolution creating the
     * instance names - is the bean of the proxy. A bean is equal to every other one of the same definition, and
     * holds nothing of its own: its types are kept on its definition ({@link RecordedTypeIndex#beanTypesOf}), not
     * here.
     *
     * @param definition The definition
     * @return The bean
     */
    public CdiBean<?> beanOf(BeanDefinition<?> definition) {
        return beanOfDefinition(definition);
    }

    private <T> CdiBean<T> beanOfDefinition(BeanDefinition<T> definition) {
        // the definition of the client proxy in front of it, where it is the target of one, which the bean context
        // does not enumerate: the bean is the proxy
        return new CdiBean<>(beanContext, beanContext.findProxyBeanDefinition(definition).orElse(definition), overlay);
    }

    /**
     * Validates the deployment, once, the way {@link DeploymentValidation} has it. It is run as the container
     * starts, after the portable extensions have added what they add and before they are told the deployment
     * validated.
     *
     * @throws jakarta.enterprise.inject.spi.DeploymentException Where the deployment is invalid
     */
    public void validateDeployment() {
        synchronized (this) {
            if (validated) {
                return;
            }
            validated = true;
        }
        new DeploymentValidation(this).validate();
    }

    /**
     * The beans of the specification in the deployment: every bean the bean context enumerates - everything that
     * was compiled, minus what is disabled, minus what an environment narrowed away, and minus the ones another one
     * replaces with Micronaut's {@code Replaces}, which are no beans of it, not of their name and not with
     * dependencies to validate - that was compiled with a scope of the specification ({@link CdiScope}) and is a
     * {@linkplain CdiBeanQualifier#isBean bean of the container}. The scope is read from the reference of each
     * definition, so the definitions of Micronaut's own beans are not loaded.
     *
     * @return The beans
     */
    List<CdiBean<?>> beans() {
        List<CdiBean<?>> beans = new ArrayList<>();
        for (BeanDefinition<Object> definition : beanContext.getBeanDefinitions(
            Qualifiers.byStereotype(CdiScope.class))) {
            if (CdiBeanQualifier.isBean(definition)) {
                beans.add(beanOf(definition));
            }
        }
        return beans;
    }

    @Override
    public Set<Bean<?>> getBeans(String name) {
        // the definitions are read for the exact name the bean was recorded with, and only a bean of the name is
        // described. Micronaut's lookup by name is no narrower: it falls back to the simple name of the class of an
        // unnamed bean, and reads the name Micronaut materialized rather than one a stereotype gave (CdiName). Only
        // the definitions whose references carry a name are loaded
        Set<Bean<?>> beans = new LinkedHashSet<>();
        named(name, Qualifiers.byStereotype(CdiName.class), beans);
        named(name, Qualifiers.byStereotype(AnnotationUtil.NAMED), beans);
        if (!overlay.isEmpty()) {
            // and the beans of the classes a portable extension gave the name to by adding Named
            Set<String> classesNamed = overlay.classesNamed();
            if (!classesNamed.isEmpty()) {
                for (BeanDefinition<?> definition : beanContext.getAllBeanDefinitions()) {
                    Class<?> type = definition instanceof ProxyBeanDefinition<?> proxy ? proxy.getTargetType()
                        : definition.getBeanType();
                    if (classesNamed.contains(type.getName()) && CdiBeanQualifier.isInjectable(definition)) {
                        Bean<?> bean = beanOf(definition);
                        if (name.equals(bean.getName())) {
                            beans.add(bean);
                        }
                    }
                }
            }
        }
        return beans;
    }

    /**
     * Whether a name is a proper prefix of the name of a bean - one a lookup of {@code Object} with {@code Any}
     * finds - that ends where a period separates two identifiers: what the expression language reads as a
     * namespace. Only the definitions whose references carry a name are loaded, and no bean is described.
     *
     * @param prefix The name
     * @return Whether it is a namespace
     */
    public boolean isNamespace(String prefix) {
        String dotted = prefix + '.';
        return hasNameUnder(dotted, Qualifiers.byStereotype(CdiName.class))
            || hasNameUnder(dotted, Qualifiers.byStereotype(AnnotationUtil.NAMED))
            || hasAddedNameUnder(dotted);
    }

    /**
     * Whether a name a portable extension gave a class by adding {@code Named} is under the namespace, which the
     * definitions of the class do not record: the beans of those classes are described and asked, as
     * {@link #getBeans(String)} asks them.
     */
    private boolean hasAddedNameUnder(String dotted) {
        if (overlay.isEmpty()) {
            return false;
        }
        Set<String> classesNamed = overlay.classesNamed();
        if (classesNamed.isEmpty()) {
            return false;
        }
        for (BeanDefinition<?> definition : beanContext.getAllBeanDefinitions()) {
            Class<?> type = definition instanceof ProxyBeanDefinition<?> proxy ? proxy.getTargetType()
                : definition.getBeanType();
            if (classesNamed.contains(type.getName()) && CdiBeanQualifier.isInjectable(definition)) {
                String name = beanOf(definition).getName();
                if (name != null && name.length() > dotted.length() && name.startsWith(dotted)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasNameUnder(String dotted, io.micronaut.context.Qualifier<Object> carrying) {
        for (BeanDefinition<Object> definition : beanContext.getBeanDefinitions(carrying)) {
            String name = CdiBean.nameOf(definition);
            if (name != null && name.length() > dotted.length() && name.startsWith(dotted)
                && CdiBeanQualifier.isInjectable(definition)) {
                return true;
            }
        }
        return false;
    }

    private void named(String name, io.micronaut.context.Qualifier<Object> carrying, Set<Bean<?>> beans) {
        for (BeanDefinition<Object> definition : beanContext.getBeanDefinitions(carrying)) {
            // section 11.3.2: the beans of the name that are available for injection, which no interceptor is
            if (name.equals(CdiBean.nameOf(definition)) && CdiBeanQualifier.isInjectable(definition)) {
                beans.add(beanOf(definition));
            }
        }
    }

    @Override
    public <X> @Nullable Bean<? extends X> resolve(@Nullable Set<Bean<? extends X>> beans) {
        if (beans == null || beans.isEmpty()) {
            return null;
        }
        if (beans.size() == 1) {
            return beans.iterator().next();
        }
        // more than one bean qualifies: a bean of the specification outranks a bean of Micronaut's own of the
        // same type, as at an injection point - among beans of Micronaut's own alone Micronaut's precedence chooses - the
        // alternatives outrank everything else, and among them the one of the highest priority wins. Anything short
        // of a single winner is the ambiguity of section 2.4.2
        List<Bean<? extends X>> narrowed = CdiResolution.narrow(
            CdiResolution.resolvedAmong(beans, CdiBeanContainer::definitionOf, null, null, beanContext),
            Bean::isReserve, Bean::isAlternative, CdiBeanContainer::priorityOf);
        if (narrowed.size() == 1) {
            return narrowed.get(0);
        }
        throw new AmbiguousResolutionException("More than one bean qualifies: " + beans);
    }

    private static @Nullable BeanDefinition<?> definitionOf(Bean<?> bean) {
        // a bean the container did not describe - one a program handed in - has none, and is taken as one of the
        // specification
        return bean instanceof CdiBean<?> cdiBean ? cdiBean.definition() : null;
    }

    private static int priorityOf(Bean<?> bean) {
        if (bean instanceof CdiBean<?> cdiBean) {
            return CdiResolution.priorityOf(cdiBean.definition());
        }
        // a bean a program handed in is selected with the priority it says it has (section 11.1.1)
        return bean instanceof Prioritized prioritized ? prioritized.getPriority() : Integer.MIN_VALUE;
    }

    @Override
    public <T> Set<ObserverMethod<? super T>> resolveObserverMethods(T event, Annotation... qualifiers) {
        return resolveObserverMethods(event, wellFormed(CdiQualifier.ofInstances(types(), qualifiers)));
    }

    @Override
    public <T> Set<ObserverMethod<? super T>> resolveObserverMethods(T event, AnnotationValue<?> qualifier,
                                                                     AnnotationValue<?>... qualifiers) {
        List<CdiQualifier> all = new ArrayList<>(qualifiers.length + 1);
        all.add(CdiQualifier.ofValue(types(), qualifier));
        all.addAll(qualifiersOf(qualifiers));
        return resolveObserverMethods(event, wellFormed(all));
    }

    @SuppressWarnings("unchecked")
    private <T> Set<ObserverMethod<? super T>> resolveObserverMethods(T event, List<CdiQualifier> qualifiers) {
        if (CdiTypes.declaresTypeVariables(typeIndex(), event.getClass())) {
            throw new IllegalArgumentException("The event object's class " + event.getClass().getName()
                + " declares type variables, and its runtime class alone does not resolve them");
        }
        Set<ObserverMethod<? super T>> resolved = new LinkedHashSet<>();
        for (ObserverMethod<?> observer : observers.resolve(Argument.of(event.getClass()), qualifiers, false)) {
            resolved.add((ObserverMethod<? super T>) observer);
        }
        // the resolution the specification describes covers observers of both notifications
        for (ObserverMethod<?> observer : observers.resolve(Argument.of(event.getClass()), qualifiers, true)) {
            resolved.add((ObserverMethod<? super T>) observer);
        }
        return resolved;
    }

    @Override
    public List<Interceptor<?>> resolveInterceptors(InterceptionType type, Annotation... interceptorBindings) {
        if (interceptorBindings.length == 0) {
            throw new IllegalArgumentException("An interceptor is resolved by at least one interceptor binding");
        }
        Set<Class<? extends Annotation>> distinct = new HashSet<>();
        for (Annotation binding : interceptorBindings) {
            if (!isInterceptorBinding(binding.annotationType())) {
                throw new IllegalArgumentException("The annotation " + binding.annotationType().getName()
                    + " is not an interceptor binding");
            }
            // a repeatable binding may be given once for each of its occurrences
            if (!distinct.add(binding.annotationType())
                && !Boolean.TRUE.equals(types().isRepeatable(binding.annotationType().getName()))) {
                throw new IllegalArgumentException("The interceptor binding " + binding.annotationType().getName()
                    + " was given twice");
            }
        }
        // compared as the interceptor chains compare them, so that what is reported here is what runs
        InterceptorBindings given = InterceptorBindings
            .ofValues(bindingValuesOf(CdiQualifier.ofInstances(types(), interceptorBindings)));
        // selected as the interceptors implementation selects the chain of an element bound by these bindings: the
        // enabled interceptor classes bound to them, by priority, then by class name, with the ones the SE bootstrap
        // listed after them in the order of the list (CdiInterceptorEnablement), so that what is reported here is
        // what is invoked
        List<Interceptor<?>> resolved = new ArrayList<>();
        for (BeanDefinition<?> definition : InterceptorBindings
            .boundInterceptors(beanContext, given)) {
            CdiInterceptor<?> interceptor = new CdiInterceptor<>(beanContext, definition, overlay);
            // a chain holds the interceptor classes whatever they interpose on; the question is asked for one kind
            if (interceptor.intercepts(type)) {
                resolved.add(interceptor);
            }
        }
        return List.copyOf(resolved);
    }

    /**
     * The values of interceptor bindings handed over as annotation instances, in the form the Jakarta Interceptors
     * implementation compares bindings in. They are the values the bindings were read into: a member that holds an
     * annotation holds its value already, as compiled metadata records it and as the reflection module reads an
     * instance, so nothing is read again here - core's own reading of an annotation instance would reflect.
     */
    private static List<AnnotationValue<?>> bindingValuesOf(List<CdiQualifier> bindings) {
        List<AnnotationValue<?>> values = new ArrayList<>(bindings.size());
        for (CdiQualifier binding : bindings) {
            values.add(binding.written());
        }
        return values;
    }

    /**
     * What answers a question about an annotation class the build recorded nothing of, which only reading the
     * class can answer.
     */
    private CdiReflection reflection(String what, Class<? extends Annotation> annotationType) {
        return CdiReflection.require(beanContext, what + " of " + annotationType.getName()
            + ", an annotation the application was not compiled with as one,");
    }

    @Override
    public boolean isScope(Class<? extends Annotation> annotationType) {
        return contexts.isScope(annotationType);
    }

    @Override
    public boolean isNormalScope(Class<? extends Annotation> annotationType) {
        return contexts.isNormalScope(annotationType);
    }

    @Override
    public boolean isQualifier(Class<? extends Annotation> annotationType) {
        // the qualifiers of the specification, and the ones the beans of the application were compiled with —
        // an annotation the discovery phase registered as a qualifier among them, though nothing on it says so
        Boolean known = CdiQualifier.isKnownQualifier(types(), annotationType.getName());
        if (known != null) {
            return known;
        }
        return reflection("BeanContainer.isQualifier", annotationType)
            .isAnnotated(annotationType, jakarta.inject.Qualifier.class);
    }

    @Override
    public boolean isStereotype(Class<? extends Annotation> annotationType) {
        if ("jakarta.enterprise.inject.Model".equals(annotationType.getName())) {
            return true;
        }
        Boolean recorded = types().isStereotype(annotationType.getName());
        if (recorded != null) {
            return recorded;
        }
        return reflection("BeanContainer.isStereotype", annotationType)
            .isAnnotated(annotationType, Stereotype.class);
    }

    @Override
    public boolean isInterceptorBinding(Class<? extends Annotation> annotationType) {
        Boolean recorded = types().isInterceptorBinding(annotationType.getName());
        if (recorded != null) {
            return recorded;
        }
        return reflection("BeanContainer.isInterceptorBinding", annotationType)
            .isAnnotated(annotationType, InterceptorBinding.class);
    }

    @Override
    public Context getContext(Class<? extends Annotation> scopeType) {
        if (contexts.of(scopeType).isEmpty() && isScope(scopeType)) {
            // a scope no context is registered for has no active context; an annotation that is no scope at all
            // is refused below as the argument it is
            throw new ContextNotActiveException("No context of " + scopeType.getName()
                + " is registered, so none is active");
        }
        Context active;
        try {
            active = activeContext(scopeType);
        } catch (IllegalStateException e) {
            // more than one active context of the scope, which BeanContainer.getContext names an illegal argument
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        if (active != null) {
            return active;
        }
        throw new ContextNotActiveException("No context of "
            + scopeType.getName() + " is active on the current thread");
    }

    /**
     * The active context of the scope, as {@link #getContext(Class)} finds it, or {@code null} where none is
     * active: for a check made on every event an observer of a bean in a normal scope is notified of, which an
     * exception would make the cost of.
     *
     * @param scopeType The scope
     * @return The active context, or {@code null}
     * @throws IllegalArgumentException where no context of the scope is registered
     */
    @Nullable Context activeContext(Class<? extends Annotation> scopeType) {
        return contexts.active(scopeType);
    }

    @Override
    public Collection<Context> getContexts(Class<? extends Annotation> scopeType) {
        return contexts.of(scopeType);
    }

    /**
     * The scope whose context holds the instances of a bean: the bean's own, except for a normal scope of the
     * application's own that no context is registered for, whose instances the application scope holds in its
     * place - the compiler has such a bean held by the scope's own annotation first and the application scope
     * behind it. What finds, or destroys, the instance a bean has asks the context of this scope.
     *
     * @param bean The bean
     * @return The scope whose context holds its instances
     */
    Class<? extends Annotation> scopeHolding(CdiBean<?> bean) {
        Class<? extends Annotation> scope = bean.getScope();
        if (bean.isNormalScoped() && contexts.of(scope).isEmpty()) {
            return ApplicationScoped.class;
        }
        return scope;
    }

    @Override
    public boolean isMatchingBean(Set<Type> beanTypes,
                                  Set<Annotation> beanQualifiers,
                                  Type requiredType,
                                  Set<Annotation> requiredQualifiers) {
        return CdiAssignability.isMatchingBean(types(), typeIndex, beanTypes, beanQualifiers, requiredType,
            requiredQualifiers);
    }

    @Override
    public boolean isMatchingEvent(Type specifiedType,
                                   Set<Annotation> specifiedQualifiers,
                                   Type observedEventType,
                                   Set<Annotation> observedEventQualifiers) {
        return CdiAssignability.isMatchingEvent(types(), typeIndex, specifiedType, specifiedQualifiers,
            observedEventType, observedEventQualifiers);
    }

    @Override
    public MicronautEvent<Object> getEvent() {
        // the specified type Object and the specified qualifier @Default (section 11.3.10), which an event selected
        // from this one keeps beside the qualifiers it adds
        return new CdiEvent<>(observers, Argument.OBJECT_ARGUMENT, List.of(CdiQualifier.DEFAULT), null);
    }

    @Override
    public MicronautInstance<Object> createInstance() {
        return new CdiInstance<>(beanContext, Argument.OBJECT_ARGUMENT);
    }

    /**
     * The bean context this reads.
     *
     * @return The bean context
     */
    public BeanContext beanContext() {
        return beanContext;
    }

    /**
     * The reference for an injection point, which is the one injected there: the point of a bean of the
     * specification is resolved by the qualifiers it was compiled with, which needs no annotation instance, and
     * a foreign one by the instances it hands over. A dependent bean is created for the point, on behalf of the
     * creational context, so that the bean's own {@link InjectionPoint} is the point it was asked for.
     */
    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public Object getInjectableReference(InjectionPoint injectionPoint, CreationalContext<?> ctx) {
        Bean<?> bean = resolvedFor(injectionPoint);
        if (bean instanceof CdiBean<?> cdiBean && cdiBean.isDependent()
            && ctx instanceof CdiCreationalContext<?> creation) {
            Argument<?> type = injectionPoint instanceof CdiInjectionPoint own
                ? own.argument() : Argument.of(injectionPoint.getType());
            try {
                return creation.created().registrationAt(null, injectionPoint, (BeanDefinition) cdiBean.definition(),
                    (Argument) type).bean();
            } catch (BeanCreationException e) {
                // what the bean threw comes out as Contextual.create has it come out (section 6.1.1)
                throw CdiBean.translated(e);
            }
        }
        return getReference(bean, injectionPoint.getType(), ctx);
    }

    @Override
    public boolean isPassivatingScope(Class<? extends Annotation> annotationType) {
        // a passivating scope belongs to CDI Full, and none of the scopes of CDI Lite is one
        return false;
    }

    @Override
    public Set<Annotation> getInterceptorBindingDefinition(Class<? extends Annotation> bindingType) {
        return definitionOf(bindingType, InterceptorBinding.class,
            "BeanManager.getInterceptorBindingDefinition");
    }

    @Override
    public Set<Annotation> getStereotypeDefinition(Class<? extends Annotation> stereotype) {
        return definitionOf(stereotype, Stereotype.class,
            "BeanManager.getStereotypeDefinition");
    }

    /**
     * What an annotation is itself annotated with, which is what the specification calls the definition of an
     * interceptor binding or of a stereotype.
     *
     * <p>It is read off the annotation the author wrote rather than worked out again: a stereotype is a set of
     * annotations, and the set is the one written on it. The annotations are instances, which reading the
     * annotation class is what hands out.</p>
     */
    private Set<Annotation> definitionOf(Class<? extends Annotation> type, Class<? extends Annotation> required,
                                         String what) {
        CdiReflection reflection = CdiReflection.require(beanContext, what);
        if (!reflection.isAnnotated(type, required)) {
            throw new IllegalArgumentException(type.getName() + " is not annotated " + required.getName());
        }
        return reflection.metaAnnotationsOf(type);
    }

    @Override
    public boolean areQualifiersEquivalent(Annotation one, Annotation other) {
        return CdiAnnotations.areEquivalent(types(), one, other);
    }

    @Override
    public boolean areInterceptorBindingsEquivalent(Annotation one, Annotation other) {
        return CdiAnnotations.areEquivalent(types(), one, other);
    }

    @Override
    public int getQualifierHashCode(Annotation qualifier) {
        return CdiAnnotations.bindingHashCode(types(), qualifier);
    }

    @Override
    public int getInterceptorBindingHashCode(Annotation interceptorBinding) {
        return CdiAnnotations.bindingHashCode(types(), interceptorBinding);
    }

    /**
     * The bean an injection point resolves to.
     *
     * @throws UnsatisfiedResolutionException Where no bean qualifies
     * @throws AmbiguousResolutionException   Where more than one does and nothing chooses among them
     */
    private Bean<?> resolvedFor(InjectionPoint injectionPoint) {
        Set<Bean<?>> beans = injectionPoint instanceof CdiInjectionPoint own
            ? beansOf(own.argument(), own.requiredQualifiers())
            : getBeans(injectionPoint.getType(), injectionPoint.getQualifiers().toArray(new Annotation[0]));
        Bean<?> bean = resolve(beans);
        if (bean == null) {
            throw new UnsatisfiedResolutionException("No bean qualifies for " + injectionPoint);
        }
        return bean;
    }

    /**
     * Validates an injection point a program hands over as the container validates the points of its beans as it
     * starts, by resolving it (section 5.2.2): one no bean satisfies, or more than one does, or one that resolves to
     * a bean in a normal scope that cannot be proxied, is reported as the {@code InjectionException} of that
     * resolution. No bean is created.
     */
    @Override
    public void validate(InjectionPoint injectionPoint) {
        Bean<?> bean = resolvedFor(injectionPoint);
        if (bean instanceof CdiBean<?> cdiBean) {
            // section 3.11: a point that resolves to a bean in a normal scope that cannot be proxied is a
            // deployment problem, which the container reports for the points of its own beans as it starts
            String unproxyable = cdiBean.definition().getAnnotationMetadata()
                .stringValue(CdiUnproxyable.class).orElse(null);
            if (unproxyable != null) {
                throw new UnproxyableResolutionException(unproxyable);
            }
        }
    }

    /**
     * The contextual instance behind a client proxy (CDI 5.0, section 11.3). A client proxy of a bean in a normal
     * scope is the scoped proxy Micronaut generated for it, and that proxy resolves its target from the scope as
     * every invocation does: so an inactive scope answers with its {@code ContextNotActiveException}, and a scope
     * with more than one active context with its {@code IllegalStateException}. Anything else - a proxy of
     * Micronaut's own advice among it - is not a client proxy and is returned as it is.
     */
    @Override
    @SuppressWarnings("unchecked")
    public <T> T unwrapClientProxy(T reference) {
        // a proxy Micronaut generated for advice of its own targets a bean as well, and is no client proxy: only
        // the proxy of a bean compiled into a normal scope is
        if (reference instanceof InterceptedProxy<?> proxy && beanContext.findBeanDefinition(reference.getClass())
            .map(definition -> CdiResolution.isNormalScoped(definition.getAnnotationMetadata()))
            .orElse(false)) {
            return (T) proxy.interceptedTarget();
        }
        return reference;
    }

    @Override
    public @Nullable Bean<?> getPassivationCapableBean(String id) {
        throw belongsToFull("A passivation capable bean");
    }

    @Override
    public List<Decorator<?>> resolveDecorators(Set<Type> types,
                                                Annotation... qualifiers) {
        throw belongsToFull("Decorators");
    }

    @Override
    public ELResolver getELResolver() {
        return expressionLanguage().resolver();
    }

    @Override
    public ExpressionFactory wrapExpressionFactory(ExpressionFactory expressionFactory) {
        return expressionLanguage().wrap(expressionFactory);
    }

    private ExpressionLanguageBridge expressionLanguage() {
        // the expression language is a specification of its own, implemented by the optional module that
        // contributes this bridge; without that module the questions have no answer here
        return beanContext.findBean(ExpressionLanguageBridge.class)
            .orElseThrow(() -> new UnsupportedOperationException("The expression language is implemented by the "
                + "optional micronaut-cdi-el module, which is not on the classpath. See Conformance"));
    }

    @Override
    public <T> AnnotatedType<T> createAnnotatedType(Class<T> type) {
        throw belongsToFull("Building a bean out of an annotated type");
    }

    @Override
    public <T> InjectionTargetFactory<T> getInjectionTargetFactory(
        AnnotatedType<T> annotatedType) {
        throw belongsToFull("Building a bean out of an annotated type");
    }

    @Override
    public <X> ProducerFactory<X> getProducerFactory(
        AnnotatedField<? super X> field, Bean<X> declaringBean) {
        throw belongsToFull("Building a bean out of an annotated type");
    }

    @Override
    public <X> ProducerFactory<X> getProducerFactory(
        AnnotatedMethod<? super X> method, Bean<X> declaringBean) {
        throw belongsToFull("Building a bean out of an annotated type");
    }

    @Override
    public <T> BeanAttributes<T> createBeanAttributes(
        AnnotatedType<T> type) {
        throw belongsToFull("Building a bean out of an annotated type");
    }

    @Override
    public BeanAttributes<?> createBeanAttributes(
        AnnotatedMember<?> type) {
        throw belongsToFull("Building a bean out of an annotated type");
    }

    @Override
    public <T> Bean<T> createBean(BeanAttributes<T> attributes, Class<T> beanClass,
                                  InjectionTargetFactory<T> factory) {
        throw belongsToFull("Building a bean out of an annotated type");
    }

    @Override
    public <T, X> Bean<T> createBean(BeanAttributes<T> attributes,
                                     Class<X> beanClass,
                                     ProducerFactory<X> producerFactory) {
        throw belongsToFull("Building a bean out of an annotated type");
    }

    @Override
    public InjectionPoint createInjectionPoint(AnnotatedField<?> field) {
        throw belongsToFull("Building a bean out of an annotated type");
    }

    @Override
    public InjectionPoint createInjectionPoint(AnnotatedParameter<?> parameter) {
        throw belongsToFull("Building a bean out of an annotated type");
    }

    @Override
    public <T extends Extension> T getExtension(Class<T> extensionClass) {
        // section 11.3.25: the instance of the extension the container runs, which is registered as the
        // container starts (ExtensionContexts.registerExtension)
        return extensionContexts.extension(extensionClass);
    }

    @Override
    public <T> InterceptionFactory<T> createInterceptionFactory(
        CreationalContext<T> ctx, Class<T> clazz) {
        throw belongsToFull("An interception factory");
    }

    private static UnsupportedOperationException belongsToFull(String what) {
        return new UnsupportedOperationException(what + " belongs to CDI Full, which this module does not "
            + "implement. See Conformance");
    }

    /**
     * What an injection point the container resolves resolves to: the definition of the one bean the container
     * selected ({@link Selected}), no bean at all ({@link Unselected#UNSATISFIED}), or whatever Micronaut's rules
     * resolve among the beans of Micronaut's own ({@link Unselected#MICRONAUT}, by the qualifier
     * {@link NonCdiBeanQualifier#forPoint}). A point the processor left unmarked is not one the container selects
     * for at all, and has no selection.
     */
    sealed interface Selection permits Selection.Selected, Selection.Unselected {

        /**
         * The one bean the container selected.
         *
         * @param definition Its definition
         */
        record Selected(BeanDefinition<?> definition) implements Selection {
        }

        /**
         * No bean the container selected.
         */
        enum Unselected implements Selection {
            /**
             * No bean the container selects satisfies the point.
             */
            UNSATISFIED,
            /**
             * The point is resolved by Micronaut's rules among the beans of Micronaut's own.
             */
            MICRONAUT
        }
    }

    /**
     * What creates the bean of a parameter the container selects, on behalf of whoever owns it.
     */
    interface Creation {

        /**
         * Creates the bean of a definition.
         *
         * @param definition The definition
         * @param type       The type it is asked as
         * @param <T>        The bean type
         * @return The bean
         */
        <T> @Nullable Object of(BeanDefinition<T> definition, Argument<T> type);

        /**
         * Creates the bean of a definition for the qualifier of the point, which Micronaut applies to a definition
         * declared with its {@code @Any} alone ({@code getQualifiedBean}).
         *
         * @param definition The definition
         * @param type       The type it is asked as
         * @param qualifier  The qualifier of the point
         * @param <T>        The bean type
         * @return The bean
         */
        <T> @Nullable Object qualified(BeanDefinition<T> definition, Argument<T> type, Qualifier<T> qualifier);

        /**
         * Looks the bean up by Micronaut's rules, which report a point they find no bean for.
         *
         * @param type      The type
         * @param qualifier The qualifier
         * @param <T>       The bean type
         * @return The bean
         */
        <T> @Nullable Object byLookup(Argument<T> type, Qualifier<T> qualifier);
    }
}

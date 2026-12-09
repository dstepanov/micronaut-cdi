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
import io.micronaut.cdi.internal.context.RequestScope;
import io.micronaut.cdi.internal.metadata.CdiBeanTypes;
import io.micronaut.cdi.internal.metadata.CdiDeclaredTypes;
import io.micronaut.cdi.internal.metadata.CdiName;
import io.micronaut.cdi.internal.metadata.CdiProducer;
import io.micronaut.context.BeanRegistration;
import io.micronaut.context.exceptions.BeanContextException;
import io.micronaut.context.exceptions.BeanCreationException;
import io.micronaut.context.scope.CreatedBean;
import io.micronaut.core.annotation.AnnotationValue;
import io.micronaut.core.reflect.exception.InvocationException;
import io.micronaut.core.type.Argument;
import io.micronaut.cdi.internal.metadata.CdiScope;
import io.micronaut.cdi.spi.InjectionSite;
import io.micronaut.context.BeanContext;
import io.micronaut.core.annotation.AnnotationMetadata;
import io.micronaut.core.annotation.Internal;
import io.micronaut.inject.BeanDefinition;
import io.micronaut.inject.BeanIdentifier;
import io.micronaut.inject.ConstructorInjectionPoint;
import io.micronaut.inject.FieldInjectionPoint;
import io.micronaut.inject.MethodInjectionPoint;
import io.micronaut.inject.ProxyBeanDefinition;
import io.micronaut.inject.provider.AbstractProviderDefinition;
import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.context.spi.CreationalContext;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.CreationException;
import jakarta.enterprise.inject.Stereotype;
import jakarta.enterprise.inject.Typed;
import jakarta.enterprise.inject.spi.Bean;
import jakarta.enterprise.inject.spi.InjectionPoint;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.annotation.Annotation;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A bean of the specification, read from the Micronaut bean definition it was compiled into.
 *
 * <p>The two describe the same bean, and mostly in the same terms: a type, a set of qualifiers, a scope, a name.
 * What this adds is the reading of the ones that do not line up. The bean types of the specification are the
 * whole of the class hierarchy rather than the one type Micronaut names, unless the bean narrowed them; and the
 * scope is the one the bean was written with, which was recorded by {@link CdiScope} when it was read as a
 * Micronaut one.</p>
 *
 * <p>A subclass stands for the same bean, equal to it, and changes only how an instance is created: what the
 * context of a scope an extension provides is handed to create the instance through the scope.</p>
 *
 * @param <T> The bean type
 * @author Denis Stepanov
 * @since 1.0
 */
@Internal
public class CdiBean<T> implements Bean<T> {

    private static final Logger LOG = LoggerFactory.getLogger(CdiBean.class);

    private final BeanContext beanContext;
    private final BeanDefinition<T> definition;
    /**
     * The qualifiers portable extensions added, held rather than looked up as the qualifiers are asked for: the
     * overlay is a bean of the container, replaced as a whole by each addition, so holding it still reads what an
     * extension adds after the bean was made.
     */
    private final @Nullable QualifierOverlay overlay;

    /**
     * @param beanContext The context of the container
     * @param definition  The definition the bean is read from
     * @param overlay     The qualifiers portable extensions added, or {@code null} where there are none
     */
    public CdiBean(BeanContext beanContext, BeanDefinition<T> definition, @Nullable QualifierOverlay overlay) {
        this.beanContext = beanContext;
        this.definition = definition;
        this.overlay = overlay;
    }

    /**
     * The Micronaut bean definition this was read from.
     *
     * @return The definition
     */
    public BeanDefinition<T> definition() {
        return definition;
    }

    @Override
    public Class<?> getBeanClass() {
        // the bean class of a produced bean is the class that declares its producer (the specification's
        // Bean.getBeanClass), not the class of what it produces
        Class<?> declaring = definition.getAnnotationMetadata()
            .classValue(CdiProducer.class, "declaringType").orElse(null);
        return declaring != null ? declaring : beanClass();
    }

    /**
     * The definition of the class itself, which for a bean in a normal scope is the proxy's target.
     */
    private BeanDefinition<T> targetDefinition() {
        return beanContext.findProxyTargetBeanDefinition(definition).orElse(definition);
    }

    /**
     * The class the bean was written as.
     *
     * <p>A bean in a normal scope is reached through a client proxy, and the definition Micronaut resolves for it
     * is the one of the proxy: its type is the generated subclass rather than the class the author wrote. The
     * specification reports the class that was written, so the proxy is looked through here.</p>
     */
    private Class<?> beanClass() {
        if (definition instanceof ProxyBeanDefinition<T> proxy) {
            return proxy.getTargetType();
        }
        return definition.getBeanType();
    }

    @Override
    public Set<Type> getTypes() {
        Set<Type> types = new LinkedHashSet<>();
        for (Argument<?> type : types()) {
            types.add(type.asType());
        }
        return types;
    }

    /**
     * The bean types of the bean as resolution compares them.
     *
     * @return The bean types
     */
    public List<Argument<?>> types() {
        // kept on the definition, which Micronaut's own lookups of the bean compare too
        return RecordedTypeIndex.beanTypesOf(beanContext, definition);
    }

    /**
     * The type closure the processor recorded for the bean, where it recorded one and every class of it can
     * be referred to from the definition.
     */
    private static @Nullable List<Argument<?>> recordedClosureOf(BeanDefinition<?> definition) {
        List<AnnotationValue<Annotation>> records = definition
            .getAnnotationMetadata().findAnnotation(CdiBeanTypes.class)
            .map(types -> types.getAnnotations("value")).orElse(List.of());
        if (records.isEmpty()) {
            return null;
        }
        List<Argument<?>> closure = new ArrayList<>(records.size());
        for (AnnotationValue<Annotation> record : records) {
            Argument<?> type = RecordedTypes.find(record);
            if (type == null) {
                return null;
            }
            closure.add(type);
        }
        return closure;
    }

    /**
     * The type a producer declared, as the definition of its bean holds it. The definition of the client proxy of a
     * produced bean in a normal scope is of the subclass Micronaut generates, and holds the type arguments of the
     * type the bean was produced as under that type.
     */
    /**
     * The type a producer declares it produces, with the arguments it was written with.
     *
     * @param definition The definition of the produced bean
     * @return The type
     */
    public static Argument<?> producedType(BeanDefinition<?> definition) {
        return producedTypeOf(definition);
    }

    private static Argument<?> producedTypeOf(BeanDefinition<?> definition) {
        Argument<?> declared = definition.getDeclaredBeanType();
        if (definition instanceof ProxyBeanDefinition<?> proxy && proxy.getTargetType() != declared.getType()) {
            Class<?> target = proxy.getTargetType();
            return Argument.of(target, (String) null,
                definition.getTypeArguments(target).toArray(Argument.ZERO_ARGUMENTS));
        }
        return declared;
    }

    /**
     * Whether a factory method or field produces the bean of the definition: Micronaut names the class that
     * declares what creates the bean, which is the bean class itself for a bean created by its constructor.
     */
    private static boolean isFactoryProduct(BeanDefinition<?> definition) {
        return definition.getDeclaringType().filter(declaring -> declaring != definition.getBeanType()).isPresent();
    }

    /**
     * The bean types of the bean the given definition describes, without an instance of this class around.
     *
     * @param index      The generic hierarchies the processor recorded, or {@code null}
     * @param definition The definition
     * @param beanClass  The class of the bean, with a proxy's target already resolved
     * @return The bean types
     */
    static List<Argument<?>> typesOf(@Nullable RecordedTypeIndex index, BeanDefinition<?> definition,
                                     Class<?> beanClass) {
        if (definition instanceof AbstractProviderDefinition<?>) {
            // Core's infrastructure providers implement Iterable as a lookup convenience. Their helper
            // interfaces are not application beans satisfying an ordinary CDI collection injection.
            return List.of(definition.asArgument(), Argument.OBJECT_ARGUMENT);
        }
        List<Argument<?>> types = new ArrayList<>();
        if (definition.getAnnotationMetadata().hasDeclaredAnnotation(CdiDeclaredTypes.class)) {
            // a synthetic bean (section 2.10.5) is a bean of exactly the types its extension declared, each with
            // the arguments it was declared with, which its definition was registered with: nothing is worked out
            // from the implementation class, whose own supertypes are not bean types unless they were declared
            for (Class<?> exposed : definition.getExposedTypes()) {
                List<Argument<?>> arguments = definition.getTypeArguments(exposed);
                CdiTypes.addDistinct(types, arguments.isEmpty() ? Argument.of(exposed)
                    : Argument.of(exposed, (String) null, arguments.toArray(Argument.ZERO_ARGUMENTS)));
            }
            types.removeIf(type -> !CdiAssignability.isLegalBeanType(type));
            CdiTypes.addDistinct(types, Argument.OBJECT_ARGUMENT);
            return types;
        }
        // the types a bean narrowed itself to are the ones it named with Typed, which is asked for rather than
        // Micronaut's own set of exposed types: those are what Micronaut resolves the bean by, and it exposes an
        // array by its component type as well, which is not a bean type of the array
        boolean produced = definition.getAnnotationMetadata().hasAnnotation(CdiProducer.class);
        // a producer narrows the types of what it produces with a Typed of its own (section 2.2.2): the metadata
        // of a member of a class carries the class's annotations as well, and a Typed of the declaring class
        // narrows the class bean alone
        AnnotationMetadata typedBy = produced ? definition.getAnnotationMetadata().getDeclaredMetadata()
            : definition.getAnnotationMetadata();
        Class<?>[] narrowed = typedBy.classValues(Typed.class);
        List<Argument<?>> closure = new ArrayList<>();
        List<Argument<?>> recorded = index != null
            && index.hasCompleteRecord(produced ? producedTypeOf(definition).getType() : beanClass)
            ? null : recordedClosureOf(definition);
        if (recorded != null) {
            // the closure the processor recorded of the bean as it compiled it, where the type hierarchy record of
            // its class left a supertype out, or there is none
            closure.addAll(recorded);
        } else if (produced) {
            // a produced bean is a bean of the type the producer declared — with the arguments it was written
            // with, its variables kept (section 3.3.2), or raw if it was written raw — not of the produced
            // class's own declaration
            for (Argument<?> type : CdiTypes.beanTypeClosureOf(index, producedTypeOf(definition))) {
                closure.add(CdiTypes.withErasedBounds(type));
            }
        } else {
            // the bean types of a bean are every class and interface its own type is assignable to, with the
            // parameters a generic type was written with: a generic class is a bean of its parameterized form
            // rather than of its erasure. A bean a factory method or field of Micronaut's own produces is, like a
            // producer's, a bean of the type the method declares, with the arguments it was written with
            if (CdiTypes.knowsClosureOf(index, beanClass)) {
                List<Argument<?>> closureOfBean = isFactoryProduct(definition)
                    ? CdiTypes.beanTypeClosureOf(index, producedTypeOf(definition))
                    : CdiTypes.beanTypeClosureOf(index, beanClass);
                for (Argument<?> type : closureOfBean) {
                    closure.add(CdiTypes.withErasedBounds(type));
                }
            } else {
                // a bean compiled without this processor, of which nothing was recorded: it is resolvable by
                // its class and by the raw types Micronaut exposes it as
                closure.add(Argument.of(beanClass));
                for (Class<?> exposed : definition.getExposedTypes()) {
                    closure.add(Argument.of(exposed));
                }
            }
            Set<Class<?>> exposed = definition.getExposedTypes();
            if (!exposed.isEmpty() && !exposed.contains(beanClass)) {
                // a definition that does not expose its own class - a synthetic bean of exactly the types it
                // declared, a bean of Micronaut's own typed to some of its types - is a bean of those alone
                closure.removeIf(type -> {
                    Class<?> raw = CdiTypes.classOf(type);
                    return raw == null || !exposed.contains(raw);
                });
                for (Class<?> type : exposed) {
                    if (closure.stream().noneMatch(known -> CdiTypes.classOf(known) == type)) {
                        closure.add(Argument.of(type));
                    }
                }
            }
        }
        if (typedBy.hasAnnotation(Typed.class)) {
            // the types the bean named with Typed keep the parameters the closure gives them: an Emu typed
            // FlightlessBird is a bean of FlightlessBird<Australian>, which is what it extends
            Set<Class<?>> kept = new LinkedHashSet<>(Arrays.asList(narrowed));
            for (Argument<?> candidate : closure) {
                Class<?> raw = CdiTypes.classOf(candidate);
                if (raw != null && kept.contains(raw)) {
                    CdiTypes.addDistinct(types, candidate);
                }
            }
        } else {
            for (Argument<?> candidate : closure) {
                CdiTypes.addDistinct(types, candidate);
            }
        }
        // a parameterized type containing a wildcard is not a legal bean type (section 2.2.1): a supertype
        // written that way is simply not among the types the bean can be resolved by
        types.removeIf(type -> !CdiAssignability.isLegalBeanType(type));
        // every bean has Object among its types, whatever it narrowed them to
        CdiTypes.addDistinct(types, Argument.OBJECT_ARGUMENT);
        return types;
    }

    @Override
    public Set<Annotation> getQualifiers() {
        List<CdiQualifier> qualifiers = qualifiers();
        if (definition instanceof AbstractCdiInjectionPointBeanDefinition<?> && !qualifiers.contains(CdiQualifier.DEFAULT)) {
            // a built-in bean - Event, Instance, InjectionPoint - is resolved for whatever qualifiers its point
            // declares, and reports the ones the specification gives it: @Any and @Default (CDI 5.0, sections 5.6.1
            // and 9.2)
            qualifiers = new ArrayList<>(qualifiers);
            qualifiers.add(CdiQualifier.DEFAULT);
        }
        return CdiQualifier.instances(beanContext, qualifiers);
    }

    /**
     * The qualifiers of the bean as resolution compares them: the ones it was compiled with, {@code Any}, which
     * every bean has, and what a portable extension added to the bean class, read as they are asked for, so that
     * an addition made after an earlier lookup is seen by the next one.
     *
     * @return The qualifiers
     */
    final List<CdiQualifier> qualifiers() {
        // what a portable extension added, read from the overlay as the qualifiers are asked for
        return qualifiers(overlay);
    }

    /**
     * The qualifiers of the bean, with what a portable extension added as the given overlay holds it: what a caller
     * that holds the overlay asks, rather than looking it up for every bean.
     *
     * @param overlay The qualifiers portable extensions added, or {@code null} where there are none
     * @return The qualifiers
     */
    final List<CdiQualifier> qualifiers(@Nullable QualifierOverlay overlay) {
        List<CdiQualifier> compiled = new ArrayList<>(3);
        compiled.add(CdiQualifier.ANY);
        for (CdiQualifier declared : CdiQualifier.ofBean(definition.getAnnotationMetadata())) {
            if (!declared.isAny()) {
                compiled.add(declared);
            }
        }
        return overlay != null ? overlay.apply(definition, compiled) : compiled;
    }

    @Override
    public Class<? extends Annotation> getScope() {
        AnnotationMetadata metadata = definition.getAnnotationMetadata();
        Class<? extends Annotation> written = metadata.stringValue(CdiScope.class)
            .map(name -> annotationNamed(metadata, name))
            .orElse(null);
        if (written != null) {
            return written;
        }
        // a bean that was not written with a scope of the specification is one of Micronaut's own, and the two
        // scopes it can be in are the ones the specification also has
        return definition.isSingleton() ? Singleton.class : Dependent.class;
    }

    /**
     * The annotation class of the given name: a scope of the specification, which is known by name, or an
     * annotation the bean was compiled with, whose class the compiled metadata refers to.
     */
    private static @Nullable Class<? extends Annotation> annotationNamed(AnnotationMetadata metadata, String name) {
        Class<? extends Annotation> builtIn = CdiContexts.builtInScope(name);
        return builtIn != null ? builtIn : metadata.getAnnotationType(name).orElse(null);
    }

    @Override
    public @Nullable String getName() {
        String name = nameOf(definition);
        if (name == null && overlay != null) {
            // a name a portable extension gave the class by adding Named to it (section 11.5.6)
            name = overlay.nameAdded(definition);
        }
        return name;
    }

    /**
     * The name of the bean of a definition (section 2.6), as it was recorded.
     *
     * @param definition The definition
     * @return The name, or {@code null} for a bean that has none
     */
    static @Nullable String nameOf(BeanDefinition<?> definition) {
        // the stereotype-given name first: where one was recorded, the jakarta annotation beside it is only
        // the default Micronaut materialized, spelled by Micronaut's rules rather than the specification's
        AnnotationMetadata metadata = ownMetadataOf(definition);
        String recorded = metadata.stringValue(CdiName.class)
            .or(() -> metadata.stringValue(Named.class))
            .orElse(null);
        // an empty one records a producer that has no name, where Micronaut materialized the default name of the
        // member from a stereotype its class declares
        return recorded == null || recorded.isEmpty() ? null : recorded;
    }

    /**
     * The metadata of what the bean of a definition declares itself: for a producer, the metadata of the member
     * alone, since the metadata of a member carries what its class declares as well, and the name and the
     * stereotypes of the class are the class bean's (sections 2.6 and 2.7).
     */
    private static AnnotationMetadata ownMetadataOf(BeanDefinition<?> definition) {
        AnnotationMetadata metadata = definition.getAnnotationMetadata();
        return metadata.hasAnnotation(CdiProducer.class) ? metadata.getDeclaredMetadata() : metadata;
    }

    @Override
    public Set<Class<? extends Annotation>> getStereotypes() {
        Set<Class<? extends Annotation>> stereotypes = new LinkedHashSet<>();
        for (String name : ownMetadataOf(definition)
            .getAnnotationNamesByStereotype(Stereotype.class)) {
            Class<? extends Annotation> stereotype = annotationNamed(definition.getAnnotationMetadata(), name);
            if (stereotype != null) {
                stereotypes.add(stereotype);
            }
        }
        return stereotypes;
    }

    @Override
    public boolean isAlternative() {
        return definition.getAnnotationMetadata().hasAnnotation(Alternative.class)
            || definition.getAnnotationMetadata().hasStereotype(Alternative.class);
    }

    @Override
    public boolean isReserve() {
        return CdiResolution.isReserve(definition);
    }

    @Override
    public boolean isEager() {
        return CdiResolution.isEager(definition);
    }

    @Override
    public boolean isAutoClose() {
        return CdiResolution.isAutoClose(definition);
    }

    @Override
    public Set<InjectionPoint> getInjectionPoints() {
        if (definition.hasDeclaredAnnotation(CdiDeclaredTypes.class)) {
            // a synthetic bean: the injection points its extension registered (CDI 5.0)
            return CdiSyntheticInjections.injectionPointsOf(beanContext, this, definition);
        }
        Set<InjectionPoint> points = new LinkedHashSet<>();
        Class<?> declaring = beanClass();
        // a bean in a normal scope resolves to its proxy definition, whose constructor and members are the
        // proxy's; the injection points the specification describes are the class's own
        BeanDefinition<T> described = targetDefinition();
        ConstructorInjectionPoint<T> constructor = described.getConstructor();
        AnnotationValue<CdiProducer> producer =
            described.getAnnotationMetadata().getAnnotation(CdiProducer.class);
        if (producer == null) {
            Argument<?>[] arguments = constructor.getArguments();
            boolean proxy = CdiResolution.isProxyDefinition(described);
            for (Argument<?> argument : arguments) {
                if (proxy && CdiResolution.isGeneratedConstructorParameter(argument)) {
                    // what the container itself passes a generated constructor is not an injection point
                    continue;
                }
                points.add(new CdiInjectionPoint(beanContext, this, argument, CdiInjectionPoint.parameterSite(declaring,
                    InjectionSite.CONSTRUCTOR, arguments, argument, proxy)));
            }
        } else if (!producer.booleanValue("field").orElse(false)) {
            // section 2.2.2.2: all producer method parameters are injection points. The producer method is what
            // Micronaut constructs the bean with, and its parameters are the ones of the method the producer
            // names; a producer field has none
            String member = producer.stringValue("member").orElse(InjectionSite.CONSTRUCTOR);
            Argument<?>[] arguments = constructor.getArguments();
            for (Argument<?> argument : arguments) {
                points.add(new CdiInjectionPoint(beanContext, this, argument,
                    CdiInjectionPoint.parameterSite(getBeanClass(), member, arguments, argument, false)));
            }
        }
        for (FieldInjectionPoint<T, ?> field : described.getInjectedFields()) {
            points.add(new CdiInjectionPoint(beanContext, this, field.asArgument(), InjectionSite.ofField(declaring,
                field.getName())));
        }
        for (MethodInjectionPoint<T, ?> method : described.getInjectedMethods()) {
            if (method.isPostConstructMethod() || method.isPreDestroyMethod()) {
                continue;
            }
            Argument<?>[] arguments = method.getArguments();
            for (Argument<?> argument : arguments) {
                points.add(new CdiInjectionPoint(beanContext, this, argument,
                    CdiInjectionPoint.methodSite(declaring, method, argument)));
            }
        }
        return points;
    }

    @Override
    public T create(CreationalContext<T> creationalContext) {
        try {
            OwnedDependents owner = creationalContext instanceof CdiCreationalContext<T> tracking
                ? tracking.created() : null;
            if (isDependent() && owner != null) {
                // a dependent instance belongs to whoever asked for it, and what was created along with it
                // belongs to it: releasing the creational context destroys both
                return owner.registration(definition, CdiResolution.creationTypeOf(definition)).bean();
            }
            // section 2.5.1: create() creates a new contextual instance. That a scope has one instance is the
            // business of its context, which creates it once and hands the same one out - scopedInstance()
            CreatedBean<T> created = createOutsideOfScope(owner);
            if (created == null) {
                return scopedInstance();
            }
            return created.bean();
        } catch (BeanCreationException e) {
            // section 6.1.1: what the bean itself threw comes out as it was thrown if it is unchecked, and
            // wrapped in a CreationException if it is checked
            throw translated(e);
        }
    }

    /**
     * The instance of the bean its scope holds, created where the scope holds none yet: what a context hands out,
     * and what a contextual reference resolves to.
     *
     * @return The instance of the scope
     */
    T scopedInstance() {
        try {
            if (isNormalScoped()) {
                // the contextual instance the scope holds, not the client proxy in front of it: a producer that
                // misbehaves — returning null, say — is heard from here
                return beanContext.getProxyTargetBean(targetArgument(), definition.getDeclaredQualifier());
            }
            return beanContext.getBean(definition);
        } catch (BeanCreationException e) {
            throw translated(e);
        }
    }

    @SuppressWarnings("unchecked")
    private Argument<T> targetArgument() {
        return definition instanceof ProxyBeanDefinition<T> proxy
            ? (Argument<T>) Argument.of(
                proxy.getTargetType(), definition.asArgument().getTypeParameters())
            : definition.asArgument();
    }

    /**
     * Creates a fresh scoped instance and retains the complete dependency tree for its owner.
     *
     * @param owner What the creational context the instance is created in owns, or {@code null} for a creational
     *              context of another kind, which owns nothing
     * @return The fresh instance and its lifecycle, or {@code null} for a dependent bean
     */
    private @Nullable CreatedBean<T> createOutsideOfScope(
        @Nullable OwnedDependents owner) {
        // every bean but a dependent one: one in a normal scope, a singleton, and one of a pseudo-scope of the
        // application's or of Micronaut's own, whose context would otherwise hand back the instance it holds
        if (!isDependent()) {
            return beanContext.getBean(RequestScope.class)
                .duringCreation(() -> owner != null
                    ? owner.fresh(targetDefinition()) : beanContext.createBeanRegistration(targetDefinition()));
        }
        return null;
    }

    /**
     * What a failure to create a bean comes out as (section 6.1.1): the exception the bean's own code threw, as
     * it was thrown when it is unchecked and wrapped in a {@link jakarta.enterprise.inject.CreationException}
     * when it is checked, or the container's failure itself when nothing else threw.
     *
     * @param failure The failure to create the bean
     * @return The exception to throw
     */
    static RuntimeException translated(BeanCreationException failure) {
        Throwable cause = firstForeignCause(failure);
        if (cause instanceof RuntimeException runtime) {
            return runtime;
        }
        if (cause instanceof Error error) {
            throw error;
        }
        if (cause != null) {
            return new CreationException(cause.getMessage(), cause);
        }
        return failure;
    }

    /**
     * The first cause that is not the container's own wrapping, which is what the bean's code threw: the
     * causes it carries in turn are its own business. The wrapping is told by its type - an exception of the
     * bean context, or the one an executable method wraps a checked exception in - and not by its package, which
     * an application's exception may share.
     */
    private static @Nullable Throwable firstForeignCause(Throwable thrown) {
        // guarded against cause cycles of any length, which the platform permits
        Set<Throwable> walked = Collections.newSetFromMap(new IdentityHashMap<>());
        walked.add(thrown);
        for (Throwable cause = thrown.getCause(); cause != null && walked.add(cause);
             cause = cause.getCause()) {
            if (!(cause instanceof BeanContextException)
                && !(cause instanceof InvocationException)) {
                return cause;
            }
        }
        return null;
    }

    /**
     * The client proxy of a bean in a normal scope, which is what a contextual reference to it is — or
     * {@code null} for a bean whose references are the instances themselves.
     *
     * @return The proxy, or {@code null}
     */
    public @Nullable Object proxyReference() {
        if (!isNormalScoped()) {
            return null;
        }
        return beanContext.getBean(definition);
    }

    final boolean isNormalScoped() {
        return CdiResolution.isNormalScoped(definition.getAnnotationMetadata());
    }

    final boolean isDependent() {
        return !definition.isSingleton() && getScope() == Dependent.class;
    }

    @Override
    public void destroy(T instance, CreationalContext<T> creationalContext) {
        try {
            if (creationalContext instanceof CdiCreationalContext<T> tracking && tracking.hasTracked()) {
                // what was created through this context is destroyed by releasing it, dependents included
                tracking.release();
                return;
            }
            // nothing was created through the context — the instance lives in its own scope, and what was
            // handed over may be the client proxy standing in front of it
            Object held = instance instanceof InterceptedProxy<?> proxy
                ? proxy.interceptedTarget() : instance;
            if (beanContext.findBeanRegistration(held).isPresent()) {
                beanContext.destroyBean(held);
            } else {
                // held by no scope - created by create() in a creational context of another kind - so it is
                // destroyed as an instance of this bean: its class may be the class of other beans as well
                destroyAs(targetDefinition(), held);
            }
        } catch (RuntimeException e) {
            // section 6.1.1: destroy catches what destruction throws, so that one failing pre-destroy does not
            // stop the rest of a context from being destroyed; what it threw is logged rather than lost
            LOG.error("Destroying an instance of the bean {} failed", this, e);
        } finally {
            // whatever destruction did, the creational context is released: dependents go, and whoever handed
            // the context in sees the release
            creationalContext.release();
        }
    }

    @SuppressWarnings("unchecked")
    private <B> void destroyAs(BeanDefinition<B> of, Object instance) {
        beanContext.destroyBean(BeanRegistration.of(beanContext,
            BeanIdentifier.of(of.getName()), of, (B) instance));
    }

    /**
     * What tells this bean from another: its definition, which Micronaut compares as the bean - a compiled
     * definition is equal to every other of its class, and one registered at runtime, as a synthetic bean is, only
     * to itself - or, for a proxy, the class of the definition it stands in front of: the proxy and its target are
     * the same bean.
     */
    private Object identity() {
        if (definition instanceof ProxyBeanDefinition<?> proxy) {
            return proxy.getTargetDefinitionType();
        }
        return definition;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CdiBean<?> other)) {
            return false;
        }
        Object identity = identity();
        Object otherIdentity = other.identity();
        // the class of a proxy's target is the target's compiled definition, which is equal to its class's others
        if (identity instanceof Class<?> type) {
            return otherIdentity instanceof Class<?> ? type == otherIdentity : otherIdentity.getClass() == type;
        }
        if (otherIdentity instanceof Class<?> type) {
            return identity.getClass() == type;
        }
        return identity.equals(otherIdentity);
    }

    @Override
    public int hashCode() {
        // a compiled definition hashes as its class, which is what a proxy's target class hashes as
        return identity().hashCode();
    }

    @Override
    public String toString() {
        return "Bean[" + beanClass().getName() + "]";
    }
}

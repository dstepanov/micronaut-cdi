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
package io.micronaut.cdi.processor.extension;

import io.micronaut.cdi.lang.model.ast.SourceModel;
import io.micronaut.cdi.internal.metadata.CdiAny;
import io.micronaut.cdi.internal.metadata.CdiBeanAttributes;
import io.micronaut.cdi.internal.metadata.CdiName;
import io.micronaut.cdi.lang.model.ast.ElementAnnotationInfo;
import io.micronaut.cdi.lang.model.ast.ElementClassInfo;
import io.micronaut.cdi.lang.model.ast.ElementFieldInfo;
import io.micronaut.cdi.lang.model.ast.ElementMethodInfo;
import io.micronaut.cdi.lang.model.ast.ElementTypes;
import io.micronaut.cdi.internal.metadata.CdiScope;
import io.micronaut.cdi.processor.Cdi;
import io.micronaut.cdi.processor.visitor.BeanTypesVisitor;
import io.micronaut.cdi.processor.visitor.SpecificationBeans;
import io.micronaut.inject.ast.ConstructorElement;
import io.micronaut.inject.ast.ElementQuery;
import io.micronaut.inject.ast.ParameterElement;
import jakarta.enterprise.lang.model.declarations.ParameterInfo;
import io.micronaut.core.annotation.AnnotationMetadata;
import io.micronaut.core.annotation.AnnotationValue;
import io.micronaut.core.annotation.Internal;
import io.micronaut.inject.ast.ClassElement;
import io.micronaut.inject.ast.Element;
import io.micronaut.inject.ast.FieldElement;
import io.micronaut.inject.ast.MemberElement;
import io.micronaut.inject.ast.MethodElement;
import jakarta.enterprise.inject.build.compatible.spi.BeanInfo;
import jakarta.enterprise.inject.build.compatible.spi.DisposerInfo;
import jakarta.enterprise.inject.build.compatible.spi.InjectionPointInfo;
import jakarta.enterprise.inject.build.compatible.spi.ScopeInfo;
import jakarta.enterprise.inject.build.compatible.spi.StereotypeInfo;
import jakarta.enterprise.lang.model.AnnotationInfo;
import jakarta.enterprise.lang.model.declarations.ClassInfo;
import jakarta.enterprise.lang.model.declarations.FieldInfo;
import jakarta.enterprise.lang.model.declarations.MethodInfo;
import jakarta.enterprise.lang.model.types.Type;
import org.jspecify.annotations.Nullable;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

/**
 * One bean, described to an extension while the class that declares it is compiled.
 *
 * <p>The registration phase of section 2.10.4 is invoked once for each bean whose types the extension asked for,
 * which is a description of one bean at a time rather than of the whole container. That is what a compiler can
 * give: the bean is the class in front of it, or a producer that class declares, and everything the phase reports
 * is read off the same element the rest of this module reads.</p>
 *
 * <p>It is therefore described without reading a class back at runtime, which is the whole point of compiling a
 * container: what a bean is was decided here, and this says what was decided.</p>
 *
 * @author Denis Stepanov
 * @since 1.0
 */
@Internal
public sealed class ElementBeanInfo implements BeanInfo permits ElementInterceptorInfo {

    /**
     * The qualifiers a bean is not qualified by as far as the specification goes: what Micronaut writes on a
     * bean of its own accord, and the markers {@code Any} and {@code Default} are read into, which are reported
     * as themselves.
     */
    private static final Set<String> NOT_QUALIFIERS_OF_THE_BEAN = Cdi.withMicronautQualifiers(
        Cdi.ANY,
        CdiAny.class.getName()
    );

    final SourceModel context;
    private final HandedOut handedOut;

    ElementBeanInfo(HandedOut handedOut, SourceModel context) {
        this.handedOut = handedOut;
        this.context = context;
    }

    /**
     * The description of the bean the class or a producer it declares is: an interceptor where the class is one,
     * which an extension may view as one ({@code asInterceptor()}), and any other bean otherwise, which it may not.
     *
     * @param declaringClass The class
     * @param producer       The producer, or {@code null} for the class itself
     * @param context        The visitor context
     * @return The description
     */
    static ElementBeanInfo of(ClassElement declaringClass, @Nullable MemberElement producer, SourceModel context) {
        return of(new HandedOut(declaringClass, producer, context), context);
    }

    /**
     * The description of the bean the class or the member of it handed out is.
     *
     * @param handedOut The class, and the producer of it or none
     * @param context   The visitor context
     * @return The description
     */
    static ElementBeanInfo of(HandedOut handedOut, SourceModel context) {
        return handedOut.member() == null
            && handedOut.declaringClass().hasDeclaredAnnotation("jakarta.interceptor.Interceptor")
            ? new ElementInterceptorInfo(handedOut, context)
            : new ElementBeanInfo(handedOut, context);
    }

    /**
     * The class that declares the bean, as the compilation has it now.
     *
     * @return The class
     */
    ClassElement declaringElement() {
        return handedOut.declaringClass();
    }

    /**
     * The producer of the bean, as the compilation has it now.
     */
    private @Nullable MemberElement producer() {
        return handedOut.member();
    }

    @Override
    public boolean isInterceptor() {
        return false;
    }

    /**
     * The element the bean was declared by: the class itself, or the producer that produces it.
     */
    private Element declaration() {
        MemberElement producer = producer();
        return producer == null ? declaringElement() : producer;
    }

    /**
     * What the bean was declared with: the annotations of the class, or of the producer alone. The metadata of a
     * method carries its class's as well, and the class's scope, name or {@code Typed} are not the producer's.
     */
    private AnnotationMetadata declared() {
        if (producer() instanceof MethodElement method) {
            return method.getMethodAnnotationMetadata();
        }
        return declaration().getAnnotationMetadata();
    }

    /**
     * The type of the bean, which is the class itself or what the producer produces.
     *
     * @return The type
     */
    ClassElement beanType() {
        if (producer() instanceof MethodElement method) {
            return method.getGenericReturnType();
        }
        if (producer() instanceof FieldElement field) {
            return field.getGenericType();
        }
        return declaringElement();
    }

    @Override
    public ScopeInfo scope() {
        String scope = declared().stringValue(CdiScope.class).orElse(Cdi.DEPENDENT);
        boolean normal = declared().booleanValue(CdiScope.class, "normal").orElse(false);
        return new ElementScopeInfo(scope, normal);
    }

    /**
     * The bean types as the container resolves the bean by them (section 2.2): the type and everything above
     * it, each once, narrowed to what the bean named with {@code Typed}, without a parameterized type that holds
     * a wildcard, and with {@code Object}, which every bean has, once and last.
     */
    @Override
    public Collection<Type> types() {
        Set<Type> closure = new LinkedHashSet<>();
        // the closure the container records, the supertypes of a raw type raw
        for (ClassElement type : BeanTypesVisitor.closureOf(beanType())) {
            closure.add(ElementTypes.of(type, context));
        }
        Set<String> narrowed = new HashSet<>(Arrays.asList(
            declared().stringValues(Cdi.TYPED)));
        boolean typed = declared().hasAnnotation(Cdi.TYPED);
        List<Type> types = new ArrayList<>();
        for (Type type : closure) {
            if (typed && !narrowed.contains(nameOf(type))) {
                continue;
            }
            if (!holdsAWildcard(type)) {
                types.add(type);
            }
        }
        context.visitorContext().getClassElement(Object.class).ifPresent(object -> types.add(ElementTypes.of(object, context)));
        return types;
    }

    /**
     * Whether a type of the given class is among the bean types, as a registration method asks for the beans of a
     * type: what {@code Typed} leaves out is not.
     *
     * @param className The binary name of the class
     * @return Whether the bean has a type of the class
     */
    boolean hasTypeOfClass(String className) {
        for (Type type : types()) {
            if (className.equals(nameOf(type))) {
                return true;
            }
        }
        return false;
    }

    private static String nameOf(Type type) {
        if (type.isClass()) {
            return type.asClass().declaration().name();
        }
        if (type.isParameterizedType()) {
            return type.asParameterizedType().declaration().name();
        }
        return type.toString();
    }

    private static boolean holdsAWildcard(Type type) {
        return type.isParameterizedType() && type.asParameterizedType().typeArguments().stream()
            .anyMatch(argument -> argument.isWildcardType() || holdsAWildcard(argument));
    }

    /**
     * The qualifiers as the container resolves the bean by them: {@code Any}, which every bean has, and the ones
     * the bean was compiled with - each occurrence of a repeatable one - without the qualifiers Micronaut writes of
     * its own accord, nor a {@code Named} a stereotype gave rather than the bean. A producer has the ones it
     * declares, not its class's.
     */
    @Override
    public Collection<AnnotationInfo> qualifiers() {
        List<AnnotationInfo> qualifiers = new ArrayList<>();
        qualifiers.add(new ElementAnnotationInfo(
            AnnotationValue.builder(Cdi.ANY).build(), context));
        MemberElement producer = producer();
        AnnotationMetadata metadata = producer == null
            ? declaringElement().getAnnotationMetadata() : producer.getAnnotationMetadata().getDeclaredMetadata();
        for (String name : metadata.getAnnotationNamesByStereotype(Cdi.QUALIFIER)) {
            if (NOT_QUALIFIERS_OF_THE_BEAN.contains(name)
                || ("jakarta.inject.Named".equals(name) && metadata.hasAnnotation(CdiName.class))) {
                continue;
            }
            List<AnnotationValue<Annotation>> occurrences =
                metadata.getAnnotationValuesByName(name);
            for (AnnotationValue<?> annotation : occurrences) {
                qualifiers.add(new ElementAnnotationInfo(annotation, context));
            }
        }
        return qualifiers;
    }

    @Override
    public ClassInfo declaringClass() {
        return new ElementClassInfo(declaringElement(), context);
    }

    @Override
    public boolean isClassBean() {
        return !handedOut.isMember();
    }

    @Override
    public boolean isProducerMethod() {
        return producer() instanceof MethodElement;
    }

    @Override
    public boolean isProducerField() {
        return producer() instanceof FieldElement;
    }

    @Override
    public boolean isSynthetic() {
        // a bean described here is one the compiler saw; a synthetic bean has no class to have been compiled
        return false;
    }

    @Override
    public @Nullable MethodInfo producerMethod() {
        return producer() instanceof MethodElement method
            ? new ElementMethodInfo(method, declaringClass(), context) : null;
    }

    @Override
    public @Nullable FieldInfo producerField() {
        return producer() instanceof FieldElement field
            ? new ElementFieldInfo(field, declaringClass(), context) : null;
    }

    /**
     * Whether the bean is an alternative, written so or through a stereotype, as the container reads it: a
     * producer is one where it is declared one or its class is.
     */
    @Override
    public boolean isAlternative() {
        boolean declaredOne = declared().hasAnnotation(Cdi.ALTERNATIVE) || declared().hasStereotype(Cdi.ALTERNATIVE);
        return isClassBean() ? declaredOne
            : declaredOne || declaringElement().getAnnotationMetadata().hasStereotype(Cdi.ALTERNATIVE);
    }

    /**
     * The priority of the bean: the one it declares, or for a producer the one of the class that declares it,
     * which is what selects an alternative producer (section 2.7.2).
     */
    @Override
    public @Nullable Integer priority() {
        OptionalInt declared = declared().intValue(Cdi.PRIORITY, "value");
        if (declared.isEmpty() && !isClassBean()) {
            declared = declaringElement().getAnnotationMetadata().intValue(Cdi.PRIORITY, "value");
        }
        return declared.isPresent() ? declared.getAsInt() : null;
    }

    /**
     * Whether the bean is a reserve (section 2.8), as the processor recorded it: on the class, or on the producer
     * itself, which does not inherit it from its class.
     */
    @Override
    public boolean isReserve() {
        return attribute("reserve");
    }

    @Override
    public boolean isEager() {
        return attribute("eager");
    }

    @Override
    public boolean isAutoClose() {
        return attribute("autoClose");
    }

    private boolean attribute(String member) {
        return declared().booleanValue(CdiBeanAttributes.class, member).orElse(false);
    }

    @Override
    public @Nullable String name() {
        return declared().stringValue("jakarta.inject.Named")
            // a stereotype-supplied default name is recorded as CdiName, with no Named materialized
            .or(() -> declared().stringValue(CdiName.class))
            // an empty one records a producer that has no name, its class being named by a stereotype
            .filter(name -> !name.isEmpty())
            .orElse(null);
    }

    @Override
    public @Nullable DisposerInfo disposer() {
        MemberElement producer = producer();
        if (producer == null) {
            return null;
        }
        SpecificationBeans.Disposer disposer =
            SpecificationBeans.disposerOf(declaringElement(), producer, context.visitorContext());
        if (disposer == null) {
            return null;
        }
        MethodInfo method = new ElementMethodInfo(disposer.method(), declaringClass(), context);
        return new ElementDisposerInfo(method, method.parameters().get(disposer.disposedParameter()));
    }

    /**
     * The stereotypes the bean declares, directly or through another stereotype (section 2.7.1), each read off
     * its annotation type. A producer declares its own, not its class's.
     */
    @Override
    public Collection<StereotypeInfo> stereotypes() {
        List<StereotypeInfo> stereotypes = new ArrayList<>();
        for (String name : declared().getAnnotationNamesByStereotype(Cdi.STEREOTYPE)) {
            if (name.startsWith("io.micronaut.")) {
                continue;
            }
            context.visitorContext().getClassElement(name).ifPresent(annotation ->
                stereotypes.add(new ElementStereotypeInfo(name, annotation.getAnnotationMetadata(), context)));
        }
        return stereotypes;
    }

    /**
     * The injection points of the bean (section 5.1): the injected fields, the parameters of the bean constructor
     * and of the initializer methods of a class bean, its superclasses' included; the parameters of a producer
     * method, and the parameters of its disposer method other than the disposed one.
     */
    @Override
    public Collection<InjectionPointInfo> injectionPoints() {
        List<InjectionPointInfo> points = new ArrayList<>();
        MemberElement producer = producer();
        if (producer == null) {
            ClassElement bean = declaringElement();
            for (FieldElement field : bean.getEnclosedElements(ElementQuery.ALL_FIELDS)) {
                if (SpecificationBeans.isInjected(field)) {
                    points.add(new ElementInjectionPointInfo(ElementTypes.of(field.getGenericType(), context),
                        qualifiersOf(field), new ElementFieldInfo(field, classInfoOf(field), context)));
                }
            }
            for (ConstructorElement constructor : bean.getEnclosedElements(ElementQuery.CONSTRUCTORS)) {
                if (SpecificationBeans.isInjected(constructor)) {
                    addParameters(points, constructor, -1);
                }
            }
            for (MethodElement method : bean.getEnclosedElements(ElementQuery.ALL_METHODS)) {
                if (SpecificationBeans.isInjected(method)) {
                    addParameters(points, method, -1);
                }
            }
        } else {
            // the parameters of the producer method; those of its disposer are told through disposer(), as the bean's
            // Bean has them at runtime and as ArC describes a producer
            if (producer instanceof MethodElement method) {
                addParameters(points, method, -1);
            }
        }
        return points;
    }

    private void addParameters(List<InjectionPointInfo> points, MethodElement method, int skipped) {
        List<ParameterInfo> parameters = new ElementMethodInfo(method, classInfoOf(method), context).parameters();
        ParameterElement[] elements = method.getParameters();
        for (int i = 0; i < elements.length; i++) {
            if (i != skipped) {
                points.add(new ElementInjectionPointInfo(ElementTypes.of(elements[i].getGenericType(), context),
                    qualifiersOf(elements[i]), parameters.get(i)));
            }
        }
    }

    private ClassInfo classInfoOf(MemberElement member) {
        return member.getDeclaringType().getName().equals(declaringElement().getName())
            ? declaringClass() : new ElementClassInfo(member.getDeclaringType(), context);
    }

    /**
     * The qualifiers an injection point declares, or {@code Default} where it declares none (section 2.3.4).
     */
    private List<AnnotationInfo> qualifiersOf(Element point) {
        List<AnnotationInfo> qualifiers = new ArrayList<>();
        AnnotationMetadata metadata = point.getAnnotationMetadata().getDeclaredMetadata();
        for (String name : metadata.getAnnotationNamesByStereotype(Cdi.QUALIFIER)) {
            if (NOT_QUALIFIERS_OF_THE_BEAN.contains(name) && !Cdi.ANY.equals(name)) {
                continue;
            }
            for (AnnotationValue<?> annotation : metadata.getAnnotationValuesByName(name)) {
                qualifiers.add(new ElementAnnotationInfo(annotation, context));
            }
        }
        if (qualifiers.isEmpty()) {
            qualifiers.add(new ElementAnnotationInfo(AnnotationValue.builder(Cdi.DEFAULT).build(), context));
        }
        return qualifiers;
    }

    @Override
    public String toString() {
        return "Bean[" + beanType().getName() + "]";
    }
}

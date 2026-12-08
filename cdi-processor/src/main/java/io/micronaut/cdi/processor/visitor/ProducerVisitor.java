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
import io.micronaut.cdi.internal.metadata.CdiScope;
import io.micronaut.cdi.internal.metadata.CdiDisposer;
import io.micronaut.cdi.internal.metadata.CdiProducer;
import io.micronaut.cdi.processor.Cdi;
import io.micronaut.cdi.processor.CdiScopes;
import io.micronaut.context.annotation.Bean;
import io.micronaut.context.annotation.Executable;
import io.micronaut.context.annotation.Factory;
import io.micronaut.context.annotation.Prototype;
import io.micronaut.context.annotation.Requires;
import io.micronaut.core.annotation.AnnotationClassValue;
import io.micronaut.core.annotation.AnnotationMetadata;
import io.micronaut.core.annotation.AnnotationUtil;
import io.micronaut.core.annotation.AnnotationValue;
import io.micronaut.core.annotation.Internal;
import io.micronaut.core.annotation.ReflectiveAccess;
import io.micronaut.inject.ast.ClassElement;
import io.micronaut.inject.ast.ElementQuery;
import io.micronaut.inject.ast.FieldElement;
import io.micronaut.inject.ast.MemberElement;
import io.micronaut.inject.ast.MethodElement;
import io.micronaut.inject.ast.ParameterElement;
import io.micronaut.inject.ast.WildcardElement;
import io.micronaut.inject.visitor.TypeElementQuery;
import io.micronaut.inject.visitor.TypeElementVisitor;
import io.micronaut.inject.visitor.VisitorContext;

import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Reads the producer methods and the producer fields of a class as the Micronaut factory it is.
 *
 * <p>A class that produces a bean rather than being one is what Micronaut calls a factory, and the member that
 * produces it is what Micronaut calls a bean method or a bean field. The two models line up closely enough that
 * the whole of the reading is done here, while the class is compiled: the class is annotated as a factory, each
 * producer as a bean of the scope it declares — the dependent pseudo-scope when it declares none, as the
 * specification says — and Micronaut generates a bean definition for each of them as it would for one written its
 * own way.</p>
 *
 * <p>A disposer method is resolved here too. The specification declares it beside the producer, on the same class,
 * and matches it to the producer by the type and the qualifiers of its {@code Disposes} parameter; that search is
 * done now rather than at runtime, and what it found is recorded on the producer with {@link CdiDisposer} for
 * {@code io.micronaut.cdi.internal.runtime.DisposerInvoker} to invoke as the produced bean is destroyed.</p>
 *
 * @author Denis Stepanov
 * @since 1.0
 */
@Internal
public final class ProducerVisitor implements TypeElementVisitor<Object, Object> {

    /**
     * The Micronaut scopes a producer may carry, which is what the scope of the specification it declares has
     * already been read as by the time this runs.
     */
    private static final Set<String> SCOPES = Set.of(
        "io.micronaut.context.annotation.Prototype",
        CdiScope.class.getName(),
        CdiApplicationScope.class.getName(),
        CdiRequestScope.class.getName(),
        "jakarta.inject.Singleton",
        "io.micronaut.context.annotation.Context"
    );

    @Override
    public TypeElementQuery query() {
        return TypeElementQuery.onlyClass();
    }

    @Override
    public VisitorKind getVisitorKind() {
        return VisitorKind.ISOLATING;
    }

    /**
     * Runs after a class has been decided to be a bean, and before what qualifies it is worked out.
     *
     * @return The order
     */
    @Override
    public int getOrder() {
        return LOWEST_PRECEDENCE - 300;
    }

    @Override
    public Set<String> getSupportedAnnotationNames() {
        return Set.of(Cdi.PRODUCES, Cdi.DISPOSES);
    }

    @Override
    public void visitClass(ClassElement element, VisitorContext context) {
        // section 3.3.6: a producer or disposer is not inherited — it belongs to the class that declares it,
        // and a subclass that wants one declares its own
        List<MethodElement> methods = element.getEnclosedElements(ElementQuery.ALL_METHODS.onlyDeclared());
        List<MemberElement> producers = SpecificationBeans.producersOf(element);

        List<MethodElement> disposers = methods.stream()
            .filter(ProducerVisitor::isDisposer)
            .toList();

        if (SpecificationBeans.isVetoed(element) || !isABean(element)) {
            // a producer declared by a class that is not a bean is not a producer, and what it would have
            // produced is not a bean either. A vetoed class is none (Vetoed): its definition is kept under the
            // NotABean condition, which lets through whatever carries CdiProducer, so its producers are left
            // unmarked here
            return;
        }
        boolean interceptorClass = element.hasDeclaredAnnotation("jakarta.interceptor.Interceptor");
        for (MethodElement disposer : disposers) {
            checkDisposer(disposer, interceptorClass, context);
        }
        if (producers.isEmpty() && excludeInheritedProducers(element)) {
            // a subclass of a class with producers: Micronaut would take each producer field, which carries the
            // qualifiers of its product, for a field to inject, and each producer method of a normal scope, which
            // carries the client proxy of its product, for a method to intercept, making the subclass a proxy that
            // is never destroyed as itself. As a factory it claims them as producers instead, whose products the
            // class's condition takes out, a producer being no member a subclass inherits (section 4.2)
            element.annotate(Factory.class);
        }
        if (producers.isEmpty()) {
            if (!interceptorClass && !disposers.isEmpty()) {
                // section 3.3.7: a disposer belongs to a producer of the same class, and this class has none
                context.fail("No producer of this class produces what this disposer method disposes of "
                    + "(section 3.3.7)", disposers.get(0));
            }
            return;
        }

        // the class produces beans rather than only being one, which is what Micronaut calls a factory
        element.annotate(Factory.class);
        excludeInheritedProducers(element);

        DisposerMatcher disposerMatcher = DisposerMatcher.of(disposers);
        Set<MethodElement> matchedDisposers = new HashSet<>();
        // what the class bean itself is: a producer does not inherit it, but shadows its record
        BeanAttributes classAttributes = BeanAttributes.ofClass(element);
        for (MemberElement producer : producers) {
            if (interceptorClass) {
                // section 3.3.2/3.4.2: an interceptor declares no producers
                context.fail("An interceptor may not declare a producer", producer);
            }
            checkProducedType(producer, context);
            checkTyped(producer, context);
            if (producer instanceof MethodElement producerMethod) {
                for (ParameterElement parameter : producerMethod.getParameters()) {
                    if (parameter.hasDeclaredAnnotation(Cdi.OBSERVES)
                        || parameter.hasDeclaredAnnotation(Cdi.OBSERVES_ASYNC)
                        || parameter.hasDeclaredAnnotation(Cdi.DISPOSES)) {
                        // section 3.3.6: a producer method's parameters are injection points, and one that
                        // tries to observe or dispose is the definition error the kit deploys
                        context.fail("A producer method parameter may not be annotated Observes, "
                            + "ObservesAsync or Disposes (section 3.3.6)", parameter);
                    }
                }
            }
            producer.annotate(Bean.class);
            if (producer instanceof FieldElement field && element.hasDeclaredAnnotation(Cdi.TYPED)) {
                // the Typed of the class narrows the class bean alone (section 2.2.2), but the metadata of a producer
                // field carries the class's, and Micronaut would expose the product only by the types the class is
                // narrowed to: the types of the product itself, written on the member, go before them
                writeProducerTypes(producer, typesOfProduct(producer, field.getGenericType()), element);
            }
            selectIfAlternative(producer, element);
            // what produced the bean is recorded so that the container can report it without working it out
            boolean isField = producer instanceof FieldElement;
            producer.annotate(CdiProducer.class, builder -> builder
                .member("declaringType", new AnnotationClassValue<>(element.getName()))
                .member("member", producer.getName())
                .member("field", isField));
            // a producer is dependent scoped unless it declares a scope of its own, and a Micronaut prototype is
            // the dependent pseudo-scope. The scope is written onto the producer rather than left to default to
            // it, because the annotation metadata of a producer carries what its class declares as well: without
            // one of its own the produced bean would be resolved in the scope of the class that produces it
            AnnotationValue<CdiScope> declaredScope =
                CdiScopeVisitor.scopeRecordOf(producer, context);
            if (!declaresAScope(producer) && declaredScope == null) {
                producer.annotate(Prototype.class);
                // written on the member so that it shadows the scope of the class that declares the producer,
                // which the produced bean's metadata carries as well
                producer.annotate(CdiScopes.recordOf(Cdi.DEPENDENT, false));
            } else if (!producer.hasDeclaredAnnotation(CdiScope.class)) {
                // the scope came through a stereotype the producer declares: written onto the member itself so
                // that it shadows the scope of the class that declares the producer (section 2.6.1). It is resolved
                // as the scope of a class is: what the mappers add for a normal scope - the application scope
                // Micronaut holds one of the application's own in - is not what was written, and a pseudo-scope of
                // the application's own is one no mapper reads
                if (declaredScope != null && !CdiScopeVisitor.writeScopeServedByItsOwnContext(producer,
                    declaredScope.stringValue().orElse(""), declaredScope.booleanValue("normal").orElse(false))) {
                    producer.annotate(declaredScope);
                }
            }
            if (declaredScope != null && !declaredScope.booleanValue("normal").orElse(false)) {
                // a pseudo-scope written on the producer wins over a normal scope a stereotype it declares carries
                // (section 2.7.2), and what the mappers read that one into - the scope it is held in, the client
                // proxy - goes with it
                CdiScopeVisitor.takeOffTheNormalScopeItOverrides(producer);
            }
            if (producer instanceof MethodElement method && element.hasDeclaredAnnotation(Cdi.TYPED)
                && isNormalScoped(producer)) {
                // the client proxy of a normal scoped product is exposed by the types of the producer method followed
                // by those of its class, as the product of a field is, rather than by the method's alone: the types
                // of the product itself, written on the method, go before those the class is narrowed to
                writeProducerTypes(producer, typesOfProduct(producer, method.getGenericReturnType()), element);
            }
            if (producer.getAnnotationMetadata().getDeclaredMetadata()
                .booleanValue(CdiScope.class, "normal").orElse(false)) {
                // a product in a normal scope is reached through a client proxy of its type (section 3.11)
                ProxyabilityVisitor.checkProducer(producer, producedType(producer));
            }
            recordAttributes(producer, element, classAttributes, context);
            // section 3.2.2: a producer of a dependent instance may return null, and the null is what is
            // injected — the definition says so, so that resolution hands the null on instead of failing
            producer.annotate(AnnotationUtil.NULLABLE);
            allowReflectionIfNeeded(producer);
            DisposerMatcher.DisposerCandidate matched = disposerMatcher.find(producer, context);
            if (matched != null) {
                MethodElement disposer = matched.method();
                matchedDisposers.add(disposer);
                // the disposer is invoked through the executable method Micronaut generates for it — a
                // static one included, which is invoked without an instance of the class declaring it
                disposer.annotate(Executable.class);
                allowReflectionIfNeeded(disposer);
                boolean staticDisposer = disposer.isStatic();
                boolean publicDisposer = disposer.isPublic();
                producer.annotate(CdiDisposer.class, builder -> builder
                    .member("declaringType", new AnnotationClassValue<>(element.getName()))
                    .member("method", disposer.getName())
                    .member("disposedParameter", matched.disposedParameter())
                    .member("staticMethod", staticDisposer)
                    .member("publicMethod", publicDisposer)
                    .member("parameterTypes", erasedParameterTypes(disposer)));
            }
        }
        for (MethodElement disposer : disposers) {
            if (!matchedDisposers.contains(disposer)) {
                // section 3.3.7: every disposer belongs to a producer of the same class, and one that matches
                // none disposes of nothing
                context.fail("No producer of this class produces what this disposer method disposes of "
                    + "(section 3.3.7)", disposer);
            }
        }
    }

    /**
     * The definition rules a disposer carries on its own: one disposed parameter, and not an initializer.
     */
    private static void checkDisposer(MethodElement disposer, boolean interceptorClass, VisitorContext context) {
        if (interceptorClass) {
            context.fail("An interceptor may not declare a disposer method", disposer);
        }
        int disposed = 0;
        for (ParameterElement parameter : disposer.getParameters()) {
            if (parameter.hasDeclaredAnnotation(Cdi.DISPOSES)) {
                disposed++;
            }
        }
        if (disposed > 1) {
            context.fail("A disposer method declares exactly one disposed parameter (section 3.3.7)", disposer);
        }
    }

    /**
     * The rules of sections 3.3.2 and 3.4.2 on what a producer may say it produces: never a type variable or
     * anything containing a wildcard, and a type containing a variable only for a dependent instance —
     * anything else is compiled with variables it will never learn the values of.
     */
    private static void checkProducedType(MemberElement producer, VisitorContext context) {
        ClassElement produced = producedType(producer);
        String what = producer instanceof FieldElement ? "field" : "method";
        if (produced.isGenericPlaceholder()) {
            context.fail("A producer " + what + " type may not be a type variable (section 3.3.2)", producer);
            return;
        }
        ClassElement component = produced;
        while (component.isArray()) {
            component = component.fromArray();
        }
        if (component.isGenericPlaceholder()) {
            context.fail("A producer " + what + " may not produce an array of a type variable "
                + "(section 3.3.2)", producer);
            return;
        }
        if (produced.isRawType()) {
            return;
        }
        if (containsWildcard(component)) {
            context.fail("A producer " + what + " type may not contain a wildcard (section 3.3.2)", producer);
            return;
        }
        if (containsVariable(component)) {
            if (declaresAScopeOtherThanDependent(producer)) {
                context.fail("A producer " + what + " whose type contains a type variable produces a "
                    + "dependent instance or nothing (section 3.3.2)", producer);
                return;
            }
            // legal: the compiled bean type keeps the variables, which resolution reads (section 2.4.2.1)
        }
    }

    /**
     * Section 2.2.2: every type a producer's own {@code Typed} names must be a bean type of what it produces, as it
     * must be of a bean class.
     */
    private static void checkTyped(MemberElement producer, VisitorContext context) {
        AnnotationValue<?> typed = producer.getDeclaredAnnotation(Cdi.TYPED);
        if (typed == null) {
            return;
        }
        ClassElement produced = producer instanceof MethodElement method ? method.getGenericReturnType()
            : ((FieldElement) producer).getGenericType();
        for (AnnotationClassValue<?> type : typed.annotationClassValues(AnnotationMetadata.VALUE_MEMBER)) {
            String typedName = type.getName();
            if (typedName.startsWith("[") || typedName.endsWith("[]")) {
                // an array type is a bean type of a producer of exactly that array (section 3.2.1)
                if (!produced.isArray() || !arrayName(produced).equals(sourceArrayName(typedName))) {
                    context.fail("The producer " + producer.getName() + " restricts its bean types to "
                        + sourceArrayName(typedName) + ", which is not one of its types (section 2.2.2)", producer);
                }
                continue;
            }
            // the metadata holds binary names, in which a nested type is Outer$Inner; assignability is asked with the
            // source form
            if (!"java.lang.Object".equals(typedName) && !produced.isAssignable(typedName)
                && !produced.isAssignable(typedName.replace('$', '.'))) {
                context.fail("The producer " + producer.getName() + " restricts its bean types to " + typedName
                    + ", which is not one of its types (section 2.2.2)", producer);
            }
        }
    }

    /**
     * Takes out of a class that produces the products Micronaut would build under it of the producers it inherits:
     * Micronaut builds the products of every producer field and producer method of a factory, those it inherits
     * included, and a producer is no member a subclass inherits (section 4.2). The producers are recorded on the
     * class, and its condition ({@code InheritedProducer}) leaves out the products of the recorded ones. What is written
     * on a member read through this class reaches the products Micronaut builds of it under this class and not those
     * of the class declaring it: each inherited producer is given the record of its producer, which the condition
     * reads, and a producer field the types of its own that its class does not name, which Micronaut compiles with
     * those of the class.
     *
     * @return Whether the class inherits producers
     */
    private static boolean excludeInheritedProducers(ClassElement element) {
        List<String> inherited = new ArrayList<>();
        List<MemberElement> members = new ArrayList<>();
        for (FieldElement field : element.getEnclosedElements(ElementQuery.ALL_FIELDS.includeHiddenElements())) {
            if (field.hasDeclaredAnnotation(Cdi.PRODUCES) && !field.getDeclaringType().getName().equals(element.getName())) {
                members.add(field);
            }
        }
        for (MethodElement method : element.getEnclosedElements(ElementQuery.ALL_METHODS)) {
            if (method.hasDeclaredAnnotation(Cdi.PRODUCES) && !method.getDeclaringType().getName().equals(element.getName())) {
                members.add(method);
            }
        }
        if (members.isEmpty()) {
            return false;
        }
        for (MemberElement member : members) {
            String declaring = member.getDeclaringType().getName();
            inherited.add(declaring + "#" + member.getName());
            // what is written on a member read through this class is written for the products Micronaut builds of
            // it under this class alone, which the condition is to recognise: the record its declaring class writes
            // is not seen through this one
            boolean isField = member instanceof FieldElement;
            member.removeAnnotation(CdiProducer.class);
            member.annotate(CdiProducer.class, builder -> builder
                .member("declaringType", new AnnotationClassValue<>(declaring))
                .member("member", member.getName())
                .member("field", isField));
            // Micronaut exposes the product of a field, and the client proxy of a product, by the types the producer
            // names followed by those its class names, and compiles no type named twice
            AnnotationValue<Bean> own = member.getDeclaredAnnotation(Bean.class);
            if (own != null && own.stringValues("typed").length > 0) {
                writeProducerTypes(member, new LinkedHashSet<>(java.util.Arrays.asList(own.stringValues("typed"))),
                    element);
            }
        }
        element.annotate(io.micronaut.cdi.internal.metadata.CdiInheritedProducers.class,
            builder -> builder.values(inherited.toArray(new String[0])));
        element.annotate(io.micronaut.context.annotation.Requires.class, builder -> builder.member("condition",
            new AnnotationClassValue<>("io.micronaut.cdi.internal.runtime.InheritedProducer")));
        return true;
    }

    /**
     * The source name of an array type, as {@code java.lang.String[][]}.
     */
    private static String arrayName(ClassElement array) {
        StringBuilder name = new StringBuilder();
        ClassElement component = array;
        int dimensions = 0;
        while (component.isArray()) {
            component = component.fromArray();
            dimensions++;
        }
        name.append(component.getName().replace('$', '.'));
        name.append("[]".repeat(dimensions));
        return name.toString();
    }

    /**
     * The source name of an array type recorded by its binary name, {@code [Ljava.lang.String;}, or already in source
     * form.
     */
    private static String sourceArrayName(String recorded) {
        if (!recorded.startsWith("[")) {
            return recorded.replace('$', '.');
        }
        int dimensions = 0;
        while (recorded.charAt(dimensions) == '[') {
            dimensions++;
        }
        String component = recorded.substring(dimensions);
        component = switch (component) {
            case "Z" -> "boolean";
            case "B" -> "byte";
            case "C" -> "char";
            case "S" -> "short";
            case "I" -> "int";
            case "J" -> "long";
            case "F" -> "float";
            case "D" -> "double";
            default -> component.substring(1, component.length() - 1);
        };
        return component.replace('$', '.') + "[]".repeat(dimensions);
    }

    /**
     * Keeps a class whose {@code Typed} leaves the class out of its bean types resolvable by the class to Micronaut:
     * the definition of each product resolves the bean declaring its producer by the declaring class
     * ({@code BeanResolutionContext.getFactoryBean}), and the interceptors runtime finds the definition describing the
     * around-invoke methods a class declares or inherits by the class, and such a bean still declares its producers
     * (section 3.2) and is still its own interceptor class. The
     * container reads the bean types of a bean of the specification from its {@code Typed}, which this leaves as it
     * is, so the class is still no bean type of it; Micronaut's own lookup of the class finds it.
     */
    static void keepResolvableByItsClass(ClassElement element) {
        AnnotationValue<?> typedAnnotation = element.getDeclaredAnnotation(Cdi.TYPED);
        if (typedAnnotation == null) {
            return;
        }
        AnnotationClassValue<?>[] typed = typedAnnotation.annotationClassValues(AnnotationMetadata.VALUE_MEMBER);
        for (AnnotationClassValue<?> type : typed) {
            if (type.getName().equals(element.getName())) {
                return;
            }
        }
        AnnotationClassValue<?>[] written = classTypesOf(element).stream()
            .map(AnnotationClassValue::new)
            .toArray(AnnotationClassValue<?>[]::new);
        element.removeAnnotation(io.micronaut.context.annotation.Bean.class);
        element.annotate(io.micronaut.context.annotation.Bean.class, builder -> builder.member("typed", written));
    }

    /**
     * The types Micronaut exposes a class bean by once its {@code Typed} is read: those the {@code Typed} annotation
     * mapper wrote, Object standing for a Typed naming nothing, and the class itself where the Typed leaves it out
     * ({@link #keepResolvableByItsClass}). Object goes without saying to Micronaut, which finds every bean by it, and
     * is left out where the Typed names nothing.
     *
     * @param element The class
     * @return The types, none where the class declares no Typed
     */
    private static Set<String> classTypesOf(ClassElement element) {
        Set<String> types = new LinkedHashSet<>();
        AnnotationValue<?> typedAnnotation = element.getDeclaredAnnotation(Cdi.TYPED);
        if (typedAnnotation == null) {
            return types;
        }
        for (AnnotationClassValue<?> type : typedAnnotation.annotationClassValues(AnnotationMetadata.VALUE_MEMBER)) {
            types.add(type.getName());
        }
        types.add(element.getName());
        return types;
    }

    /**
     * The types of the product of a producer: those its own {@code Typed} names, or else its type and the closure of
     * its supertypes.
     *
     * @param producer The producer
     * @param produced The type it produces
     * @return The types
     */
    private static Set<String> typesOfProduct(MemberElement producer, ClassElement produced) {
        Set<String> types = new LinkedHashSet<>();
        if (producer.hasDeclaredAnnotation(Cdi.TYPED)) {
            AnnotationValue<Bean> own = producer.getDeclaredAnnotation(Bean.class);
            if (own != null) {
                types.addAll(java.util.Arrays.asList(own.stringValues("typed")));
            }
            return types;
        }
        types.add(produced.getName());
        for (ClassElement supertype : BeanTypesVisitor.closureOf(produced)) {
            types.add(supertype.getName());
        }
        return types;
    }

    /**
     * Whether a producer's product is of a normal scope, as the record of its scope written on it says.
     */
    private static boolean isNormalScoped(MemberElement producer) {
        AnnotationValue<CdiScope> scope = producer.getDeclaredAnnotation(CdiScope.class);
        return scope != null && scope.booleanValue("normal").orElse(false);
    }

    /**
     * Writes the types of the product of a producer field, or of the client proxy of the product of a producer
     * method: Micronaut exposes it by the types the producer names followed by those its class names, and fails to
     * compile a type named twice, so a type the class is exposed by is left to the class. What the class names that
     * the product is not an instance of is no type of the product to the container, which leaves it out of the
     * candidates of a lookup by it ({@code CdiResolutionCustomizer}).
     *
     * @param producer The producer, as read through the class
     * @param types    The types of the product
     * @param owner    The class the producer is read through
     */
    private static void writeProducerTypes(MemberElement producer, Set<String> types, ClassElement owner) {
        Set<String> own = new LinkedHashSet<>(types);
        own.removeAll(classTypesOf(owner));
        if (own.isEmpty()) {
            // every type of the product is one the class is exposed by, which Micronaut merges in: the producer
            // names none of its own, or Object where the class does not name it
            if (classTypesOf(owner).contains("java.lang.Object")) {
                producer.removeAnnotation(Bean.class);
                producer.annotate(Bean.class);
                return;
            }
            own.add("java.lang.Object");
        }
        AnnotationClassValue<?>[] written = own.stream()
            .map(AnnotationClassValue::new)
            .toArray(AnnotationClassValue<?>[]::new);
        producer.removeAnnotation(Bean.class);
        producer.annotate(Bean.class, builder -> builder.member("typed", written));
    }

    private static boolean containsWildcard(ClassElement type) {
        for (ClassElement argument : type.getTypeArguments().values()) {
            if (argument instanceof WildcardElement) {
                return true;
            }
            if (!argument.isGenericPlaceholder() && !argument.isRawType() && containsWildcard(argument)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsVariable(ClassElement type) {
        for (ClassElement argument : type.getTypeArguments().values()) {
            if (argument.isGenericPlaceholder()) {
                return true;
            }
            if (!argument.isRawType() && containsVariable(argument)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Selects a producer that is an alternative, the way section 2.1.7 selects a bean.
     *
     * <p>A producer is an alternative when it says so itself, when a stereotype it declares does, or when the
     * class that declares it is one, and it is selected by a priority: its own, or failing that the class's. A selected one is ordered by that
     * priority so that the highest wins resolution; an alternative producer that is not selected produces
     * nothing at all.</p>
     */
    private static void selectIfAlternative(MemberElement producer, ClassElement element) {
        boolean alternative = producer.hasDeclaredAnnotation(Cdi.ALTERNATIVE)
            || producer.hasDeclaredStereotype(Cdi.ALTERNATIVE)
            || element.getAnnotationMetadata().hasStereotype(Cdi.ALTERNATIVE);
        if (!alternative) {
            return;
        }
        Integer priority = Cdi.priorityOf(producer.getAnnotationMetadata());
        if (priority == null) {
            // a field's metadata carries only what the field declares, so the class the producer belongs to is
            // asked as well: its priority selects its producers, the specification says
            priority = Cdi.priorityOf(element.getAnnotationMetadata());
        }
        if (priority == null) {
            // an alternative producer that no priority selected produces nothing here, but the SE bootstrap
            // may still select it as the container is built; the class's own selection has already decided
            // whether the whole factory is a bean, so only the member is made conditional here
            if (!element.getAnnotationMetadata().hasStereotype(Cdi.ALTERNATIVE)) {
                Alternatives.leaveUnselected(producer, element.getName(), true);
            }
            return;
        }
        // not made primary here: a producer that declares no qualifier is primary already, as the default bean
        // of its type (DefaultQualifierVisitor)
        Alternatives.select(producer, priority);
    }

    /**
     * Reads, checks and records the attributes of CDI 5.0 a producer declares (sections 2.8 to 2.10): the record is
     * written on every producer, every member of it, because what a producer is read with is the metadata of the
     * class it produces merged with its own, and the produced class may carry a record of its own. A reserve producer
     * is selected by a priority of its own only - unlike an alternative producer, it does not take the one of the
     * class (section 5.1.2.1) - and one that declares none produces nothing.
     */
    private static void recordAttributes(MemberElement producer, ClassElement element,
                                         BeanAttributes classAttributes, VisitorContext context) {
        boolean alternative = producer.hasDeclaredAnnotation(Cdi.ALTERNATIVE)
            || producer.hasDeclaredStereotype(Cdi.ALTERNATIVE);
        if (classAttributes.reserve() && alternative) {
            context.fail("A reserve may not declare an alternative producer (section 2.8.1)", producer);
            return;
        }
        if (classAttributes.reserve() && Cdi.priorityOf(element.getAnnotationMetadata()) == null) {
            // a producer of a disabled bean is disabled (section 5.1.3), and a reserve no priority selected is
            // disabled: the condition the class was given is not one its producers are held to
            disable(producer);
            return;
        }
        BeanAttributes attributes = BeanAttributes.ofProducer(producer);
        if (!attributes.check(producer, alternative || element.getAnnotationMetadata().hasStereotype(Cdi.ALTERNATIVE),
            BeanAttributes.scopeOf(producer), BeanAttributes.isNormalScoped(producer), context)
            || (attributes.eager() && !BeanAttributes.checkEagerStereotypes(producer, context))) {
            return;
        }
        attributes.recordOn(producer);
        // the producer's own priority: a method's metadata carries its class's behind its own
        AnnotationMetadata own = producer instanceof MethodElement method
            ? method.getMethodAnnotationMetadata() : producer.getAnnotationMetadata();
        if (attributes.reserve() && Cdi.priorityOf(own) == null) {
            disable(producer);
        }
    }

    private static void disable(MemberElement producer) {
        producer.annotate(Requires.class, builder -> builder
            .member("condition", new AnnotationClassValue<>("io.micronaut.cdi.internal.runtime.UnselectedReserve")));
    }

    /**
     * Whether the class that declares the producers is a bean.
     *
     * <p>Section 2.2.5 has a managed bean declare either a constructor taking no parameters or one annotated
     * {@code Inject}, and a class that declares neither is not a bean however it is annotated. That matters here
     * because a producer belongs to the bean that declares it: where there is no bean, there is no producer, and
     * nothing it would have produced.</p>
     */
    private static boolean isABean(ClassElement element) {
        // deliberately more lenient than Lite's annotated discovery: a producer compiles wherever it is
        // declared, because whether its class is a bean of a given deployment is decided per deployment — the
        // SE bootstrap's addBeanClasses makes a class with no bean defining annotation a bean by fiat
        return SpecificationBeans.hasABeanConstructor(element);
    }

    /**
     * Whether the producer declares a scope the dependent pseudo-scope is not, which is the scope section 3.3.2
     * allows a producer of a type containing a variable: writing the dependent scope down says what the producer
     * would have been without it, so a producer that declares it declares nothing the rule is about.
     */
    private static boolean declaresAScopeOtherThanDependent(MemberElement producer) {
        if (Cdi.DEPENDENT.equals(producer.getAnnotationMetadata()
            .stringValue(CdiScope.class).orElse(null))) {
            return false;
        }
        return declaresAScope(producer);
    }

    private static boolean declaresAScope(MemberElement producer) {
        for (String scope : SCOPES) {
            if (producer.hasDeclaredAnnotation(scope)) {
                return true;
            }
            // a stereotype the producer declares carries its scope with it (section 2.6.1)
            if (producer.getAnnotationMetadata().hasDeclaredStereotype(scope)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Lets a producer that is not accessible be read anyway.
     *
     * <p>The specification allows a producer to be private, and a private member cannot be read from the bean
     * definition Micronaut generates beside it. Saying so is what {@code ReflectiveAccess} is for: the member is
     * read reflectively, and only that member is. Everything else about the bean goes on being resolved the way
     * it was compiled, so what the author wrote decides where reflection is used rather than the module deciding
     * it for them.</p>
     */
    private static void allowReflectionIfNeeded(MemberElement producer) {
        if (producer.isPrivate() && !producer.hasDeclaredAnnotation(ReflectiveAccess.class)) {
            producer.annotate(ReflectiveAccess.class);
        }
    }

    /**
     * The type a producer produces: the return type of a method, the type of a field.
     */
    static ClassElement producedType(MemberElement producer) {
        if (producer instanceof MethodElement method) {
            return method.getGenericReturnType();
        }
        return ((FieldElement) producer).getGenericType();
    }

    private static boolean isDisposer(MethodElement method) {
        for (ParameterElement parameter : method.getParameters()) {
            if (parameter.hasDeclaredAnnotation(Cdi.DISPOSES)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The erased types of the parameters of a disposer, which the runtime finds its executable method by, so that
     * of two overloads of one name each producer is disposed of by its own.
     */
    private static String[] erasedParameterTypes(MethodElement disposer) {
        ParameterElement[] parameters = disposer.getParameters();
        String[] types = new String[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            types[i] = RecordedTypeValues.erasedName(parameters[i].getType());
        }
        return types;
    }
}

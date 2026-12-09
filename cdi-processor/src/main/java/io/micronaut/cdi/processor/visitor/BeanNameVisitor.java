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

import io.micronaut.cdi.internal.metadata.CdiName;
import io.micronaut.core.annotation.AnnotationMetadata;
import io.micronaut.core.annotation.Internal;
import io.micronaut.inject.ast.ClassElement;
import io.micronaut.inject.ast.Element;
import io.micronaut.inject.ast.ElementModifier;
import io.micronaut.inject.ast.ElementQuery;
import io.micronaut.inject.ast.MemberElement;
import io.micronaut.inject.ast.MethodElement;
import io.micronaut.inject.visitor.TypeElementQuery;
import io.micronaut.inject.visitor.TypeElementVisitor;
import io.micronaut.inject.visitor.VisitorContext;

/**
 * Writes the default name onto a bean that asked for one, the way sections 2.1.6 and 2.2.9 spell it.
 *
 * <p>A bean has a name when it declares {@code Named}, or carries it through a stereotype, and the name it has
 * when none was given is spelled out by the specification: the simple class name with its first character made
 * lower case — only the first, whatever follows it — the field name for a producer field, and the method name
 * for a producer method, read as a property name when the method is a getter.</p>
 *
 * <p>The name is written while the bean is compiled rather than derived when it is asked for, so that resolving
 * a bean by name is the same lookup whichever way the name arose.</p>
 *
 * @author Denis Stepanov
 * @since 1.0
 */
@Internal
public final class BeanNameVisitor implements TypeElementVisitor<Object, Object> {

    private static final String NAMED = "jakarta.inject.Named";
    private static final String EXPRESSION_LANGUAGE = "io.micronaut.cdi.el.CdiExpressionLanguage";

    @Override
    public TypeElementQuery query() {
        return TypeElementQuery.onlyClass();
    }

    @Override
    public VisitorKind getVisitorKind() {
        return VisitorKind.ISOLATING;
    }

    /**
     * Runs after the scope of the bean has been decided, since only a bean of the specification is named this
     * way.
     *
     * @return The order
     */
    @Override
    public int getOrder() {
        return LOWEST_PRECEDENCE - 150;
    }

    @Override
    public void visitClass(ClassElement element, VisitorContext context) {
        // the singleton pseudo-scope is read as Micronaut's own rather than into a CdiScope, and a class written
        // with it is a bean that may ask for the default name like any other
        if (SpecificationBeans.isBean(element)) {
            nameIfAskedFor(element, element.getAnnotationMetadata(), defaultClassName(unqualified(element)));
            if (element.getAnnotationMetadata().hasStereotype(NAMED) && reachableFromAnExpression(context)) {
                // a bean with a name is what an expression reaches, and an expression invokes a method through
                // the executable metadata compiled for it rather than reflectively: the public methods of the
                // bean, and no others, are compiled as executable ones
                element.getEnclosedElements(ElementQuery.ALL_METHODS.onlyInstance().onlyConcrete()
                        .modifiers(modifiers -> modifiers.contains(ElementModifier.PUBLIC)))
                    .forEach(method -> method.annotate("io.micronaut.context.annotation.Executable"));
            }
        }
        for (MemberElement producer : SpecificationBeans.producersOf(element)) {
            // the metadata of a member carries what its class declares as well, and a Named the stereotype of the
            // class carries names the class bean alone: a producer is named by what it declares itself
            nameIfAskedFor(producer, producer.getAnnotationMetadata().getDeclaredMetadata(),
                producer instanceof MethodElement method ? defaultMethodName(method) : producer.getName());
            leaveUnnamedByItsClass(element, producer);
        }
    }

    /**
     * Whether the application is compiled with the expression language of this container, the optional
     * {@code micronaut-cdi-el} module: only then is there anything to invoke a bean by its name.
     */
    private static boolean reachableFromAnExpression(VisitorContext context) {
        return context.getClassElement(EXPRESSION_LANGUAGE).isPresent();
    }

    /**
     * Writes the default name where {@code Named} was declared, or carried by a stereotype, without one.
     */
    private static void nameIfAskedFor(Element element, AnnotationMetadata read, String defaultName) {
        if (!read.hasStereotype(NAMED)) {
            return;
        }
        if (read.stringValue(NAMED).filter(name -> !name.isEmpty()).isPresent()) {
            return;
        }
        if (element.hasDeclaredAnnotation(NAMED)) {
            element.annotate(NAMED, builder -> builder.value(defaultName));
            return;
        }
        // the name came through a stereotype: the bean has the name, but not the Named qualifier — writing
        // the jakarta annotation would put Named among the bean's qualifiers, which section 2.6 does not
        element.annotate(CdiName.class, builder -> builder.value(defaultName));
    }

    /**
     * Records that a producer has no name where only the class declaring it has one. Micronaut reads the metadata of
     * a producer together with the metadata of its class, finds the {@code Named} of the class - the one a stereotype
     * carries, without a value - and writes the default name of the member on it, which is no name of the producer
     * (section 2.6). An empty {@link CdiName} says so: the name stereotypes give is the one read
     * first, and the {@code Named} beside it is not taken for a qualifier of the bean.
     */
    private static void leaveUnnamedByItsClass(ClassElement declaring, MemberElement producer) {
        if (declaring.getAnnotationMetadata().hasStereotype(NAMED)
            && !producer.getAnnotationMetadata().getDeclaredMetadata().hasStereotype(NAMED)) {
            producer.annotate(CdiName.class, builder -> builder.value(""));
        }
    }

    /**
     * The unqualified name of a class, which for a nested one is its own name and not its outer class's.
     *
     * <p>Section 2.6.3 gives a bean the unqualified name of its class, and the simple name Micronaut reports for a
     * nested class is the binary one, with the outer class in front of a dollar: {@code Outer$Inner} where the
     * language calls it {@code Inner}. A dollar the class was named with is part of its name: a top level class
     * called {@code $Money} is named {@code $money} and one called {@code Price$USD} is named {@code price$USD}, so
     * only the name of the enclosing class and the dollar after it are taken off a nested class's name.</p>
     */
    private static String unqualified(ClassElement element) {
        String simpleName = element.getSimpleName();
        ClassElement enclosing = element.getEnclosingType().orElse(null);
        if (enclosing == null) {
            // a top level class: a dollar it was named with, anywhere in the name, is part of it
            return simpleName;
        }
        String outer = enclosing.getSimpleName() + '$';
        if (simpleName.startsWith(outer)) {
            return simpleName.substring(outer.length());
        }
        int nested = simpleName.lastIndexOf('$');
        return nested < 1 ? simpleName : simpleName.substring(nested + 1);
    }

    /**
     * The default name of a class: its simple name, first character made lower case and nothing else touched.
     */
    private static String defaultClassName(String simpleName) {
        return Character.toLowerCase(simpleName.charAt(0)) + simpleName.substring(1);
    }

    /**
     * The default name of a producer method (section 2.6.3): the name of the property when the method is a getter
     * of one in the sense of JavaBeans - it takes nothing, and is named {@code get} or, returning a
     * {@code boolean}, {@code is}, followed by the property's name - and the method name itself otherwise.
     */
    private static String defaultMethodName(MethodElement method) {
        String name = method.getName();
        if (method.getParameters().length == 0) {
            if (name.startsWith("get") && name.length() > 3) {
                return propertyName(name.substring(3));
            }
            if (name.startsWith("is") && name.length() > 2
                && method.getReturnType().getName().equals("boolean")) {
                return propertyName(name.substring(2));
            }
        }
        return name;
    }

    /**
     * The name of a property as JavaBeans derives it from what follows {@code get} or {@code is}: the first
     * character made lower case, unless the second is upper case too, which keeps an acronym as it is -
     * {@code getURL} names the property {@code URL}.
     */
    private static String propertyName(String capitalized) {
        if (capitalized.length() > 1 && Character.isUpperCase(capitalized.charAt(1))
            && Character.isUpperCase(capitalized.charAt(0))) {
            return capitalized;
        }
        return defaultClassName(capitalized);
    }
}

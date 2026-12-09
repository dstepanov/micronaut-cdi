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
package io.micronaut.cdi.reflection;

import io.micronaut.cdi.internal.metadata.CdiProducer;
import io.micronaut.cdi.internal.runtime.CdiAssignability;
import io.micronaut.cdi.internal.runtime.CdiBean;
import io.micronaut.cdi.internal.runtime.CdiBeanContainer;
import io.micronaut.cdi.internal.runtime.CdiQualifier;
import io.micronaut.cdi.internal.runtime.CompiledAnnotationTypes;
import io.micronaut.cdi.internal.runtime.ObserverRegistry;
import io.micronaut.cdi.internal.runtime.QualifierOverlay;
import io.micronaut.cdi.internal.extension.ExtensionComponents;
import io.micronaut.cdi.internal.extension.ExtensionContexts;
import io.micronaut.cdi.internal.runtime.RecordedTypeIndex;
import io.micronaut.cdi.spi.PortableExtensions;
import io.micronaut.context.RuntimeBeanDefinition;
import io.micronaut.context.BeanContext;
import io.micronaut.core.annotation.AnnotationValue;
import io.micronaut.core.annotation.Internal;
import io.micronaut.core.io.service.ServiceDefinition;
import io.micronaut.core.io.service.SoftServiceLoader;
import io.micronaut.core.reflect.InstantiationUtils;
import io.micronaut.core.reflect.ReflectionUtils;
import io.micronaut.core.reflect.exception.InstantiationException;
import io.micronaut.core.reflect.exception.InvocationException;
import io.micronaut.core.type.Argument;
import io.micronaut.inject.BeanDefinition;
import io.micronaut.inject.qualifiers.Qualifiers;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.spi.AfterBeanDiscovery;
import jakarta.enterprise.inject.spi.AfterDeploymentValidation;
import jakarta.enterprise.inject.spi.AfterTypeDiscovery;
import jakarta.enterprise.inject.spi.Annotated;
import jakarta.enterprise.inject.spi.AnnotatedType;
import jakarta.enterprise.inject.spi.Bean;
import jakarta.enterprise.inject.spi.BeanContainer;
import jakarta.enterprise.inject.spi.BeforeBeanDiscovery;
import jakarta.enterprise.inject.spi.BeforeShutdown;
import jakarta.enterprise.inject.spi.DefinitionException;
import jakarta.enterprise.inject.spi.DeploymentException;
import jakarta.enterprise.inject.spi.Extension;
import jakarta.enterprise.inject.spi.ProcessAnnotatedType;
import jakarta.enterprise.inject.spi.ProcessBean;
import jakarta.enterprise.inject.spi.ProcessBeanAttributes;
import jakarta.enterprise.inject.spi.ProcessInjectionPoint;
import jakarta.enterprise.inject.spi.ProcessInjectionTarget;
import jakarta.enterprise.inject.spi.ProcessManagedBean;
import jakarta.enterprise.inject.spi.ProcessObserverMethod;
import jakarta.enterprise.inject.spi.ProcessProducer;
import jakarta.enterprise.inject.spi.ProcessProducerField;
import jakarta.enterprise.inject.spi.ProcessProducerMethod;
import jakarta.enterprise.inject.spi.ProcessSessionBean;
import jakarta.enterprise.inject.spi.ProcessSyntheticAnnotatedType;
import jakarta.enterprise.inject.spi.ProcessSyntheticBean;
import jakarta.enterprise.inject.spi.ProcessSyntheticObserverMethod;
import jakarta.enterprise.inject.spi.WithAnnotations;
import jakarta.inject.Singleton;
import jakarta.interceptor.Interceptor;
import org.jspecify.annotations.Nullable;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Runs the portable extensions of an SE bootstrap over a container of compiled beans.
 *
 * <p>The beans exist before the container starts, so the events of the lifecycle (section 3.10.2) describe them
 * rather than discover them. The observer methods of an extension are found by reading its class, and the events
 * are fired in the order of the specification: {@code BeforeBeanDiscovery}; a {@code ProcessAnnotatedType} for
 * each bean class; {@code AfterTypeDiscovery}; for each bean its {@code ProcessInjectionTarget}, where it is a
 * managed bean, its {@code ProcessBeanAttributes} and its {@code ProcessBean}; {@code AfterBeanDiscovery}; and
 * {@code AfterDeploymentValidation}. What an extension can still add as the container starts - a qualifier on a
 * bean class, a context, an observer method - is registered with the container, and what would change a compiled
 * bean is refused by the event, with an {@code UnsupportedOperationException}.</p>
 *
 * @author Denis Stepanov
 * @since 1.0
 */
@Singleton
@Internal
public final class ReflectivePortableExtensions implements PortableExtensions {

    @Override
    public void run(BeanContext context, Request request) {
        List<Extension> extensions = extensionsOf(request);
        if (extensions.isEmpty()) {
            return;
        }
        CdiBeanContainer container = context.getBean(CdiBeanContainer.class);
        ExtensionContexts contexts = context.getBean(ExtensionContexts.class);
        for (Extension extension : extensions) {
            contexts.registerExtension(extension);
        }
        List<Observer> observers = new ArrayList<>();
        for (Extension extension : extensions) {
            observers.addAll(Observer.of(extension, container));
        }
        observers.sort(Comparator.comparingInt(Observer::priority));
        List<Throwable> problems = new ArrayList<>();

        fire(observers, new PortableEvents.BeforeDiscovery(contexts), Argument.of(BeforeBeanDiscovery.class),
            problems);

        QualifierOverlay overlay = context.getBean(QualifierOverlay.class);
        CompiledAnnotationTypes types = CompiledAnnotationTypes.of(context);
        // the classes that were discovered, each with what the observers added to it, which AfterBeanDiscovery
        // describes and no other
        Map<Class<?>, List<Annotation>> discovered = new LinkedHashMap<>();
        Set<Class<?>> discoveredTypes = beanClassesOf(applicationBeans(container, extensions));
        // an interceptor is a type the container discovers as well, though it is never injected (section 11.5.6)
        discoveredTypes.addAll(interceptorClassesOf(container));
        for (Class<?> type : discoveredTypes) {
            PortableEvents.AnnotatedTypeEvent<?> event = new PortableEvents.AnnotatedTypeEvent<>(type, types);
            fire(observers, event, Argument.of(ProcessAnnotatedType.class, Argument.of(type)), problems);
            discovered.put(type, List.copyOf(event.added()));
            for (Annotation added : event.added()) {
                overlay.add(type.getName(), CdiQualifier.ofInstance(types, added));
            }
            for (Annotation written : type.getDeclaredAnnotations()) {
                // an annotation BeforeBeanDiscovery made a qualifier qualifies the class that was written with it,
                // which was compiled before it was one (section 11.5.1)
                String name = written.annotationType().getName();
                if (Boolean.TRUE.equals(types.isQualifier(name)) && !compiledAsAQualifier(written)) {
                    overlay.add(type.getName(), CdiQualifier.ofInstance(types, written));
                }
            }
        }
        // the beans are read again, with what was added
        List<Bean<?>> beans = applicationBeans(container, extensions);

        List<Class<?>> alternatives = new ArrayList<>();
        List<Class<?>> reserves = new ArrayList<>();
        for (Bean<?> bean : beans) {
            if (bean.isAlternative() && !alternatives.contains(bean.getBeanClass())) {
                alternatives.add(bean.getBeanClass());
            }
            if (bean.isReserve() && !reserves.contains(bean.getBeanClass())) {
                reserves.add(bean.getBeanClass());
            }
        }
        fire(observers, new PortableEvents.AfterTypes(alternatives, reserves), Argument.of(AfterTypeDiscovery.class),
            problems);

        for (Bean<?> bean : beans) {
            describe(bean, observers, discovered, problems);
        }

        fire(observers, new PortableEvents.AfterBeans(contexts, context.getBean(ObserverRegistry.class),
            container::isNormalScope, discovered, problems), Argument.of(AfterBeanDiscovery.class), problems);
        if (!problems.isEmpty()) {
            throw withTheRest(new DefinitionException(problems.get(0)), problems);
        }
        // the container validates the deployment before the extensions are told it did (section 11.5.4)
        container.validateDeployment();
        fire(observers, new PortableEvents.AfterValidation(problems,
            container.beanContext().getClassLoader()), Argument.of(AfterDeploymentValidation.class),
            problems);
        if (!problems.isEmpty()) {
            throw withTheRest(new DeploymentException(problems.get(0)), problems);
        }
    }

    private static <E extends RuntimeException> E withTheRest(E failure, List<Throwable> problems) {
        for (int i = 1; i < problems.size(); i++) {
            failure.addSuppressed(problems.get(i));
        }
        return failure;
    }

    /**
     * The extensions of the bootstrap, one of each class: the instances it was handed, an instance of each class
     * it named, and what the service loader finds through the class loader it was given.
     */
    private static List<Extension> extensionsOf(Request request) {
        Map<String, Extension> extensions = new LinkedHashMap<>();
        for (Extension instance : request.instances()) {
            extensions.putIfAbsent(instance.getClass().getName(), instance);
        }
        for (Class<? extends Extension> type : request.classes()) {
            if (!extensions.containsKey(type.getName())) {
                extensions.put(type.getName(), instantiate(type));
            }
        }
        // the entries are read in the order the service files list them, not forked, so that the extensions are
        // notified in the same order on every start
        SoftServiceLoader<Extension> loader = SoftServiceLoader.load(Extension.class, request.classLoader(),
            request.admitted()).disableFork();
        for (ServiceDefinition<Extension> provider : loader) {
            if (provider.isPresent() && !extensions.containsKey(provider.getName())) {
                extensions.put(provider.getName(), provider.load());
            }
        }
        return new ArrayList<>(extensions.values());
    }

    private static Extension instantiate(Class<? extends Extension> type) {
        try {
            return InstantiationUtils.instantiate(type);
        } catch (InstantiationException e) {
            throw new DeploymentException("The extension " + type.getName() + " could not be created", e);
        }
    }

    /**
     * The beans of the application: every bean but the extensions themselves and what the container and
     * Micronaut bring of their own.
     */
    private static List<Bean<?>> applicationBeans(CdiBeanContainer container, List<Extension> extensions) {
        Set<Class<?>> extensionClasses = new LinkedHashSet<>();
        for (Extension extension : extensions) {
            extensionClasses.add(extension.getClass());
        }
        List<Bean<?>> beans = new ArrayList<>();
        for (Bean<?> bean : container.getBeans(Object.class, Any.Literal.INSTANCE)) {
            // the rule the SE bootstrap selects the beans of an archive by: a bean of the specification is the
            // application's whatever its package
            if (extensionClasses.contains(bean.getBeanClass())) {
                continue;
            }
            // a synthetic bean a build compatible extension registered is no class of the application, and has
            // no annotated type to process
            boolean infrastructure = bean instanceof CdiBean<?> described
                ? described.definition() instanceof RuntimeBeanDefinition<?>
                    || ExtensionComponents.isInfrastructure(described.definition())
                : ExtensionComponents.isInfrastructure(bean.getBeanClass());
            if (!infrastructure) {
                beans.add(bean);
            }
        }
        return beans;
    }

    /**
     * The classes of the managed beans among the given beans, each once.
     */
    private static Set<Class<?>> beanClassesOf(List<Bean<?>> beans) {
        Set<Class<?>> types = new LinkedHashSet<>();
        for (Bean<?> bean : beans) {
            if (producerOf(bean) == null) {
                types.add(bean.getBeanClass());
            }
        }
        return types;
    }

    /**
     * Whether the annotation type was a qualifier as the application compiled: meta-annotated {@code Qualifier}.
     */
    private static boolean compiledAsAQualifier(Annotation annotation) {
        return annotation.annotationType().isAnnotationPresent(jakarta.inject.Qualifier.class);
    }

    /**
     * The classes of the interceptors of the application.
     */
    private static Set<Class<?>> interceptorClassesOf(CdiBeanContainer container) {
        Set<Class<?>> types = new LinkedHashSet<>();
        for (BeanDefinition<Object> definition : container.beanContext().getBeanDefinitions(
            Qualifiers.byStereotype(Interceptor.class))) {
            if (!definition.isAbstract() && !ExtensionComponents.isInfrastructure(definition)) {
                types.add(definition.getBeanType());
            }
        }
        return types;
    }

    private static @Nullable AnnotationValue<CdiProducer> producerOf(Bean<?> bean) {
        return bean instanceof CdiBean<?> compiled
            ? compiled.definition().getAnnotationMetadata().getAnnotation(CdiProducer.class) : null;
    }

    /**
     * Fires the events that describe one bean, in the order bean discovery has them (section 3.10.4.4).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void describe(Bean<?> bean, List<Observer> observers,
                                 Map<Class<?>, List<Annotation>> discovered, List<Throwable> problems) {
        Class<?> beanClass = bean.getBeanClass();
        AnnotationValue<CdiProducer> producer = producerOf(bean);
        if (producer == null) {
            // the class as the observers of ProcessAnnotatedType left it (section 11.5.6): what they added is read
            // as the class's own by the events that follow
            AnnotatedType<?> type = new ReflectiveAnnotatedType<>(beanClass,
                discovered.getOrDefault(beanClass, List.of()));
            fire(observers, new PortableEvents.InjectionTargetEvent<>(type, problems),
                Argument.of(ProcessInjectionTarget.class, Argument.of(beanClass)), problems);
            fire(observers, new PortableEvents.BeanAttributesEvent(bean, type, problems),
                Argument.of(ProcessBeanAttributes.class, Argument.of(beanClass)), problems);
            fire(observers, new PortableEvents.ManagedBeanEvent(bean, type, problems),
                Argument.of(ProcessManagedBean.class, Argument.of(beanClass)), problems);
            return;
        }
        // a produced bean: its attributes are of the type it produces, and the bean is of the class that
        // declares the producer
        Annotated annotated = producerOf((CdiBean<?>) bean, producer.stringValue("member").orElse(""),
            producer.booleanValue("field").orElse(false));
        // the type the producer declares, with its arguments: an observer of ProcessBeanAttributes<List<String>> is
        // told of a producer of List<String>, and not of one of List<Integer>
        Argument<?> produced = CdiBean.producedType(((CdiBean<?>) bean).definition());
        fire(observers, new PortableEvents.BeanAttributesEvent(bean, annotated, problems),
            Argument.of(ProcessBeanAttributes.class, produced), problems);
        fire(observers, new PortableEvents.BeanEvent("ProcessBean", bean, annotated, problems),
            Argument.of(ProcessBean.class, Argument.of(beanClass)), problems);
    }

    /**
     * What is annotated where a bean is produced: the producer field. A producer method is not among what the
     * annotated model of this module describes, and asking for it says so.
     *
     * @param bean   The produced bean
     * @param member The name of the producer
     * @param field  Whether the producer is a field
     * @return The annotated producer field, or {@code null} for a producer method
     */
    private static @Nullable Annotated producerOf(CdiBean<?> bean, String member, boolean field) {
        if (!field) {
            return null;
        }
        return ReflectionUtils.findField(bean.getBeanClass(), member)
            .map(ReflectiveAnnotatedField::new)
            .orElse(null);
    }

    /**
     * Notifies the observers of an event, in the order of their priority. What an observer throws is a problem
     * of the deployment (section 3.9.5), except a refusal of this container's, which comes out as it is.
     */
    private static void fire(List<Observer> observers, PortableEvent event, Argument<?> eventType,
                             List<Throwable> problems) {
        try {
            for (Observer observer : observers) {
                if (observer.observes(eventType)) {
                    try {
                        observer.notify(event);
                    } catch (UnsupportedOperationException e) {
                        throw e;
                    } catch (RuntimeException e) {
                        problems.add(e);
                    }
                }
            }
        } finally {
            event.delivered();
        }
    }

    /**
     * An observer method of an extension, found by reading the class of the extension.
     *
     * @param extension  The extension
     * @param method     The method
     * @param eventIndex The position of the event parameter
     * @param observed   The type the event parameter observes
     * @param priority   The priority the event parameter declares, or the default one
     * @param container  The container, which an observer may ask for beside the event
     */
    private record Observer(Extension extension, Method method, int eventIndex, Argument<?> observed, int priority,
                            CdiBeanContainer container) {

        private static final int DEFAULT_PRIORITY = Interceptor.Priority.APPLICATION + 500;

        /**
         * The container lifecycle events of section 11.5.
         */
        private static final List<Class<?>> CONTAINER_LIFECYCLE_EVENTS = List.of(
            BeforeBeanDiscovery.class, AfterTypeDiscovery.class, AfterBeanDiscovery.class,
            AfterDeploymentValidation.class, BeforeShutdown.class, ProcessAnnotatedType.class,
            ProcessSyntheticAnnotatedType.class, ProcessInjectionPoint.class, ProcessInjectionTarget.class,
            ProcessBeanAttributes.class, ProcessBean.class, ProcessManagedBean.class, ProcessSessionBean.class,
            ProcessProducerMethod.class, ProcessProducerField.class, ProcessSyntheticBean.class,
            ProcessProducer.class, ProcessObserverMethod.class, ProcessSyntheticObserverMethod.class);

        static List<Observer> of(Extension extension, CdiBeanContainer container) {
            List<Observer> found = new ArrayList<>();
            // the methods of the classes below the one being read, which override what it declares
            List<Method> below = new ArrayList<>();
            for (Class<?> type = extension.getClass(); type != null && type != Object.class;
                 type = type.getSuperclass()) {
                Method[] methods = type.getDeclaredMethods();
                for (Method method : methods) {
                    if (method.isBridge() || method.isSynthetic() || isOverridden(method, below)) {
                        // an observer method is inherited only where it is not overridden (section 10.4): an
                        // override is the observer, or no observer at all where it does not observe
                        continue;
                    }
                    Annotation[][] annotations = method.getParameterAnnotations();
                    for (int i = 0; i < annotations.length; i++) {
                        if (has(annotations[i], jakarta.enterprise.event.ObservesAsync.class)
                            && isContainerLifecycleEvent(method.getParameterTypes()[i])) {
                            // section 11.5: a container lifecycle event is observed synchronously, and an
                            // asynchronous observer of one is a definition error rather than one never notified
                            throw new DefinitionException("The observer method " + method + " of the extension "
                                + "observes the container lifecycle event "
                                + method.getParameterTypes()[i].getName() + " asynchronously (section 11.5)");
                        }
                        if (!has(annotations[i], Observes.class)) {
                            continue;
                        }
                        Class<?> raw = method.getParameterTypes()[i];
                        if (!isLifecycleEvent(raw)) {
                            // an extension observing an event of the application, which this subset does not
                            // deliver to it, must not be left waiting for it silently
                            throw new UnsupportedOperationException("The observer method " + method + " of the "
                                + "extension observes " + raw.getName() + ", which is not one of the container "
                                + "lifecycle events a compile-time container fires to a portable extension");
                        }
                        if (has(annotations[i], WithAnnotations.class)) {
                            if (raw != ProcessAnnotatedType.class) {
                                throw new DefinitionException("The observer method " + method + " of the extension "
                                    + "declares @WithAnnotations on a parameter that is no ProcessAnnotatedType "
                                    + "(section 11.5.6)");
                            }
                            // the classes an observer restricted by annotations is notified of are the ones that,
                            // or a member or parameter of which, carry one of them; notifying it of every class
                            // instead would apply what it does to classes it never meant
                            throw new UnsupportedOperationException("The observer method " + method + " of the "
                                + "extension restricts the classes it observes with @WithAnnotations, which a "
                                + "compile-time container does not support: a build compatible extension's "
                                + "@Enhancement(withAnnotations = ...) does the same while the classes compile");
                        }
                        requireNothingButTheContainer(method, i);
                        int priority = DEFAULT_PRIORITY;
                        for (Annotation annotation : annotations[i]) {
                            if (annotation instanceof Priority declared) {
                                priority = declared.value();
                            }
                        }
                        found.add(new Observer(extension, method, i,
                            Argument.of(method.getGenericParameterTypes()[i]), priority, container));
                    }
                }
                below.addAll(Arrays.asList(methods));
            }
            return found;
        }

        /**
         * Whether a method a class declares is overridden by one a subclass declares, by the rules of the Java
         * language: an instance method neither private nor static, overridden by an instance method of the same
         * name and parameter types, and from another package only where it is public or protected.
         */
        private static boolean isOverridden(Method method, List<Method> below) {
            int modifiers = method.getModifiers();
            if (Modifier.isPrivate(modifiers) || Modifier.isStatic(modifiers)) {
                return false;
            }
            boolean inherited = Modifier.isPublic(modifiers) || Modifier.isProtected(modifiers);
            for (Method candidate : below) {
                int candidateModifiers = candidate.getModifiers();
                if (Modifier.isPrivate(candidateModifiers) || Modifier.isStatic(candidateModifiers)
                    || !candidate.getName().equals(method.getName())
                    || !Arrays.equals(candidate.getParameterTypes(), method.getParameterTypes())) {
                    continue;
                }
                if (inherited || candidate.getDeclaringClass().getPackageName()
                    .equals(method.getDeclaringClass().getPackageName())) {
                    return true;
                }
            }
            return false;
        }

        private static boolean has(Annotation[] annotations, Class<? extends Annotation> type) {
            for (Annotation annotation : annotations) {
                if (type.isInstance(annotation)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean isLifecycleEvent(Class<?> type) {
            return type == BeforeBeanDiscovery.class || type == ProcessAnnotatedType.class
                || type == AfterTypeDiscovery.class || type == ProcessInjectionTarget.class
                || type == ProcessBeanAttributes.class || type == ProcessBean.class
                || type == ProcessManagedBean.class || type == AfterBeanDiscovery.class
                || type == AfterDeploymentValidation.class;
        }

        /**
         * Whether the type is one of the container lifecycle events of section 11.5, or a subtype of one: all of
         * them, and not only those a compile-time container fires to a portable extension.
         */
        private static boolean isContainerLifecycleEvent(Class<?> type) {
            for (Class<?> event : CONTAINER_LIFECYCLE_EVENTS) {
                if (event.isAssignableFrom(type)) {
                    return true;
                }
            }
            return false;
        }

        private static void requireNothingButTheContainer(Method method, int eventIndex) {
            Class<?>[] types = method.getParameterTypes();
            for (int i = 0; i < types.length; i++) {
                if (i != eventIndex && !BeanContainer.class.isAssignableFrom(types[i])) {
                    throw new DefinitionException("The observer method " + method + " of the extension takes a "
                        + types[i].getName() + ": beside the event, an observer of a container lifecycle event "
                        + "may only take the BeanManager");
                }
            }
        }

        boolean observes(Argument<?> eventType) {
            RecordedTypeIndex index =
                RecordedTypeIndex.of(container.beanContext());
            if (CdiAssignability.isEventTypeMatching(index, observed, eventType)) {
                return true;
            }
            // a managed bean's event is a ProcessBean as well, of the same class
            return eventType.getType() == ProcessManagedBean.class
                && CdiAssignability.isEventTypeMatching(index, observed,
                    Argument.of(ProcessBean.class, (String) null, eventType.getTypeParameters()));
        }

        void notify(Object event) {
            Object[] arguments = new Object[method.getParameterCount()];
            for (int i = 0; i < arguments.length; i++) {
                arguments[i] = i == eventIndex ? event : container;
            }
            try {
                // the instance is ignored where the observer is static
                ReflectionUtils.invokeInaccessibleMethod(extension, method, arguments);
            } catch (InvocationException e) {
                // what the observer itself threw is what the bootstrap reports, a refusal of this container's
                // among it; a failure to invoke it at all is a problem of the deployment
                if (e.getCause() instanceof InvocationTargetException invoked) {
                    if (invoked.getCause() instanceof RuntimeException thrown) {
                        throw thrown;
                    }
                    throw new DefinitionException("The observer method " + method + " of the extension failed",
                        invoked.getCause());
                }
                throw new DefinitionException("The observer method " + method + " of the extension cannot be "
                    + "invoked", e);
            }
        }
    }
}

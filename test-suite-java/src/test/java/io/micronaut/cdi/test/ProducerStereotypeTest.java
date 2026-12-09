package io.micronaut.cdi.test;

import io.micronaut.context.ApplicationContext;
import jakarta.enterprise.context.RequestScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Stereotype;
import jakarta.enterprise.inject.spi.Bean;
import jakarta.enterprise.inject.spi.BeanManager;
import jakarta.inject.Named;
import jakarta.inject.Qualifier;
import org.junit.jupiter.api.Test;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.annotation.ElementType;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ProducerStereotypeTest {

    @Stereotype
    @Named
    @RequestScoped
    @Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface WebThing {
    }

    @Qualifier
    @Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD, ElementType.PARAMETER})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Marked {
        final class Literal extends jakarta.enterprise.util.AnnotationLiteral<Marked> implements Marked {
        }
    }

    public static class Widget {
    }

    @jakarta.enterprise.context.Dependent
    public static class WidgetProducer {
        @Produces
        @Marked
        @WebThing
        public static Widget produceWidget = new Widget();

        @Produces
        @WebThing
        public Widget produceOther() {
            return new Widget();
        }
    }

    @Test
    void stereotypeOnProducerField() {
        try (ApplicationContext context = ApplicationContext.run()) {
            BeanManager manager = context.getBean(BeanManager.class);
            Set<Bean<?>> beans = manager.getBeans(Widget.class, new Marked.Literal());
            assertEquals(1, beans.size());
            Bean<?> bean = beans.iterator().next();
            assertEquals(RequestScoped.class, bean.getScope(), "scope carried by the stereotype");
            assertEquals("produceWidget", bean.getName(), "name defaulted by the stereotype's Named");
            assertTrue(bean.getQualifiers().stream().noneMatch(q -> q.annotationType() == Named.class),
                "a stereotype-defaulted name is not a Named qualifier: " + bean.getQualifiers());
            assertTrue(bean.getQualifiers().stream().anyMatch(q -> q.annotationType() == Any.class));
        }
    }

    @Test
    void stereotypeOnProducerMethod() {
        try (ApplicationContext context = ApplicationContext.run()) {
            BeanManager manager = context.getBean(BeanManager.class);
            Set<Bean<?>> beans = manager.getBeans(Widget.class, Default.Literal.INSTANCE);
            assertEquals(1, beans.size());
            Bean<?> bean = beans.iterator().next();
            assertEquals(RequestScoped.class, bean.getScope());
            assertEquals("produceOther", bean.getName());
            assertTrue(bean.getQualifiers().stream().anyMatch(q -> q.annotationType() == Default.class),
                "qualifiers: " + bean.getQualifiers());
        }
    }

    /**
     * A producer does not take the name or the stereotypes of the class that declares it: the metadata of a member
     * carries what its class declares as well, and a {@code Named} carried by the stereotype of the class names the
     * class bean alone (sections 2.6 and 2.7). The producers had the default name of the class, which made the
     * deployment fail with an ambiguous name.
     */
    @Test
    void aProducerDoesNotTakeTheNameOrStereotypesOfItsClass() {
        try (ApplicationContext context = InMemoryDeployment.start("producerstereotype.Owner", """
            package producerstereotype;

            import jakarta.enterprise.inject.Produces;
            import java.lang.annotation.ElementType;
            import java.lang.annotation.Retention;
            import java.lang.annotation.RetentionPolicy;
            import java.lang.annotation.Target;

            @jakarta.enterprise.inject.Stereotype
            @jakarta.inject.Named
            @jakarta.enterprise.context.RequestScoped
            @Retention(RetentionPolicy.RUNTIME)
            @Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD})
            @interface Model {
            }

            @Model
            public class Owner {
                @Produces
                Short number() {
                    return 1;
                }

                @Produces
                Byte field = 1;
            }
            """)) {
            BeanManager manager = context.getBean(BeanManager.class);
            Bean<?> number = manager.getBeans(Short.class).iterator().next();
            assertNull(number.getName());
            assertEquals(Set.of(), number.getStereotypes());
            assertTrue(number.getQualifiers().stream().noneMatch(q -> q.annotationType() == Named.class),
                "qualifiers: " + number.getQualifiers());
            Bean<?> field = manager.getBeans(Byte.class).iterator().next();
            assertNull(field.getName());
            assertEquals(Set.of(), field.getStereotypes());
            Bean<?> owner = manager.getBeans("owner").iterator().next();
            assertEquals("producerstereotype.Owner", owner.getBeanClass().getName());
        }
    }
}

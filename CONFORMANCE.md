# Conformance

What this module implements of
[Jakarta Contexts and Dependency Injection 5.0](https://jakarta.ee/specifications/cdi/5.0/jakarta-cdi-spec-5.0.html),
covering Part I.A — CDI Lite. Only CDI Lite is in scope; CDI Full (Part I.B) is not
implemented and is not claimed. The API is `jakarta.cdi:jakarta.cdi-api:5.0.0` with
`jakarta.cdi:jakarta.cdi-lang-model-api:5.0.0` and `jakarta.cdi:jakarta.cdi-el-api:5.0.0` (CDI 5.0 moved to the
`jakarta.cdi` group; the packages are unchanged), held to the final `jakarta.cdi:jakarta.cdi-tck-*:5.0.0` kit.
Section numbers below are those of CDI 5.0 where a CDI 5.0 feature is named, and are otherwise kept as they were
written against 4.1.

Every difference is recorded here. No test is disabled for one: a test of the kit that a difference rules out is
left out by name, in `cdi-tck/build.gradle` and `tck-suite.xml`, and is named below, and the two sections of the
language model kit that are not passed run as skipped tests that say what each waits on, so that those are as
visible in a test report as what passes.

## Implemented

| Section | What | Where |
| --- | --- | --- |
| 2.4, 6.6 | The dependent pseudo-scope, read as the Micronaut prototype scope | `DependentAnnotationMapper` |
| 2.4, 6.6 | The application scope, read as a proxied Micronaut scope | `ApplicationScope`, `CdiApplicationScope` |
| 2.4, 6.6 | The request scope, and the `ContextNotActiveException` of reaching for it outside a request | `RequestScope`, `CdiRequestScope` |
| 2.3, 3.8 | Qualifiers, and the rule that a bean declaring none has the default qualifier and an injection point declaring none requires it | `DefaultQualifierVisitor`, `CdiBeanContainer` |
| 3.2, 3.3 | Producer methods and producer fields, read as Micronaut factory methods and fields; a producer not inherited by a subclass, which is made a factory itself and whose products of the inherited producers a condition takes out (4.2), so that neither a producer field is injected into it nor a producer method of a normal scope makes it a proxy | `ProducerVisitor`, `InheritedProducer` |
| 3.4 | Disposer methods, resolved to their producer while it is compiled | `ProducerVisitor`, `DisposerInvoker` |
| 3.5, 3.6, 3.7 | Bean constructors, injected fields and initializer methods, each point resolved by the container | Micronaut's own injection, `CdiBeanInjectionProvider` |
| 2.2 | Narrowing the bean types of a bean with `@Typed`, a type it names that a bean class or a producer does not have a definition error | `TypedAnnotationMapper`, `BeanDiscoveryVisitor`, `ProducerVisitor` |
| 8 | Interceptor bindings | deferred to Micronaut Jakarta Interceptors |
| 5.6 | Programmatic lookup through `Instance`, including handles | `CdiInstance` |
| 11.1 | The `BeanContainer`, and the `Bean` a lookup resolves to | `CdiBeanContainer`, `CdiBean` |
| 11.1 | The `BeanManager` of CDI Full, as far as CDI Lite can answer it, and injectable as a bean | `CdiBeanContainer` |
| 11.1 | `CDI.current()`, installed with `CDI.setCDIProvider` as a container starts, handing over to the providers the service loader finds while none runs | `MicronautCDIProvider`, `MicronautCDI` |
| 6.2 | The `Context` of each scope, and whether it is active; `BeanContainer.getContext` throwing `ContextNotActiveException` for a scope with no active context, one with no context registered included, and `IllegalArgumentException` for more than one active context or an annotation that is no scope | `CdiContext`, `CdiBeanContainer` |
| 5.2 | The rules of resolution applied to types and qualifiers on their own | `CdiAssignability` |
| 11.1.9 | Interceptor resolution through the bean container | `CdiBeanContainer` |
| 9.2 | Firing an event, synchronously and asynchronously, and narrowing one with `select` | `CdiEvent` |
| 9.3 | Observer resolution by the event's type and qualifiers, a raw event type observed by a parameterized type only where its every parameter is an unbounded type variable or `Object`, not a wildcard (9.3.1) | `ObserverRegistry`, `CdiAssignability` |
| 9.4 | Observer methods, including static ones, `Reception.IF_EXISTS` and `@Priority` | `ObserverVisitor`, `CdiObserverMethod` |
| 9.5 | Observer notification, in ascending order of priority | `ObserverRegistry` |
| 9.6 | The container lifecycle events: `Startup`, `Shutdown`, `@Initialized`, `@BeforeDestroyed`, `@Destroyed` | `ContainerLifecycle` |
| 13.5 | `@Vetoed`, on a class and on a package | `BeanDiscoveryVisitor` |
| 2.7 | Alternatives, selected by `@Priority`, replacing the beans they are an alternative to | `BeanDiscoveryVisitor` |
| 2.8 | Stereotypes, which carry the scope, qualifiers, name and alternative status they declare | Micronaut's meta-annotations |
| 2.2 | The bean types of a bean, including a produced array, interface and primitive, and narrowing with `@Typed` | `CdiBean` |
| 2.2 | A primitive and the class that boxes it as one bean type | `CdiTypes`, `CdiInstance`, `CdiBeanContainer` |
| 3.5 | A managed bean has a constructor taking no parameters or one annotated `@Inject` | `BeanDiscoveryVisitor` |
| 5.2 | Typesafe resolution of an injection point, an `Instance` and the bean manager through one selection of candidates, by every qualifier named, with `@Nonbinding` members left out of the comparison, on the values each qualifier was compiled with and the qualifiers the container records of each bean | `CdiBeanContainer`, `CdiBeanQualifier`, `CdiBeanInjectionProvider`, `ContainerInjectionVisitor`, `CdiQualifier`, `NonbindingMembers`, `CompiledAnnotationTypes` |
| 5.6.1, 9 | `Instance` and `Event` selected by `AnnotationValue` and `Argument`, and `Instance` and `BeanContainer.getBeans` narrowed by a Micronaut `Qualifier`, beside the specification's selections | `MicronautInstance`, `MicronautEvent`, `MicronautBeanContainer` |
| 12.3 | The `@Enhancement` phase of a build compatible extension, and the language model it reads | `BuildCompatibleExtensionVisitor`, `io.micronaut.cdi.processor.extension` |
| 12.2 | The `@Discovery` phase, registering an annotation as a qualifier, an interceptor binding or a stereotype | `DiscoveredClasses` |
| 12.5 | The `@Synthesis` phase, run once the classes of a compilation have been registered, and the synthetic beans and observers it describes, each registered as a bean definition of the class the extension named, without a source | `BuildCompatibleExtensionVisitor`, `SynthesisPhase` |
| 12.6 | The `@Validation` phase, whose errors fail the compilation | `BuildCompatibleExtensionVisitor` |
| 12.4 | A synthetic bean described to a `@Registration` method by the bean types its builder declared, as a class bean is by its bean types | `ExtensionMethods` |
| 12.4 | `BeanInfo.injectionPoints()` of a producer method: its own parameters, those of its disposer told through `disposer()`, as the bean's `Bean` lists them at runtime | `ElementBeanInfo` |
| 12 | The extension methods of a build compatible extension, the ones it inherits from its superclasses included, a method it overrides run once, as the override | `ExtensionMethods` |
| 12 (5.0) | An exception an extension method of any phase throws, an error it reports through `Messages`, and a parameter of a type the phase does not hand, as deployment problems that fail the compilation; a malformed extension method - none or more than one parameter naming what it is told about - as a definition error, as the kit has it; an argument lookup out of the method's parameters refused by `InvokerBuilder.withArgumentLookup` with `IllegalArgumentException` as it is asked for | `ExtensionMethods`, `ElementInvokerFactory` |
| 12.4 | The `@Registration` phase, run over each bean and observer as it is compiled, and over the synthetic beans and observers and the built-in beans once synthesis has run | `ElementBeanInfo`, `ElementObserverInfo`, `SyntheticBeanInfo`, `SyntheticObserverInfo`, `BuildCompatibleExtensionVisitor` |
| 12 | `AnnotationBuilder` and `Types`, composing annotation values and types of the one language model | `ElementAnnotationBuilder`, `ElementBuildServices`, `VisitorTypes` |
| 12.5 | Synthetic beans and synthetic observers at runtime, registered from what was recorded, with the creation and disposal functions, the parameters and the lookup they are handed | `RecordedSynthesis`, `CdiParameters`, `SyntheticObserverMethod` |
| 12.1 | `ScannedClasses.add` and `MetaAnnotations.addContext`, applied while the classes are compiled | `DiscoveredClasses`, `ExtensionContexts` |
| 2.4, 6.2 | A normal scope the application declares with `@NormalScope`, served by the context an extension registers for it, and held in the application scope where none is registered | `CdiScopes`, `CdiScopeVisitor`, `ProducerVisitor`, `ExtensionContexts`, `ExtensionCustomScope` |
| 25 (SE) | The SE bootstrap: `SeContainerInitializer` through the service loader, `SeContainer` over a Micronaut context, discovery turned off as a narrowed one | `MicronautSeContainerInitializer`, `MicronautSeContainer` |
| 25.1 | An alternative no priority selected, enabled by `selectAlternatives`/`selectAlternativeStereotypes` as the container is built | `CdiSelectableAlternative`, `UnselectedAlternative` |
| 6.5.2 | `@ActivateRequestContext` as the built-in Jakarta interceptor at `PLATFORM_BEFORE + 100`, so the application's interceptors stand on either side of it | `ActivateRequestContextJakartaInterceptor` |
| 6.6 | The request context active during any bean's `@PostConstruct` and during asynchronous observer notification, and its `@Initialized`/`@BeforeDestroyed`/`@Destroyed` events for a request the application begins; see "The request of an asynchronous notification or a `@PostConstruct` is not announced" under Differences | `RequestScope`, `ObserverRegistry` |
| 10 | Method invokers: `InvokerFactory` in the registration phase, validated as the bean compiles, invoking the compiled executable method at runtime with the instance and argument lookups of the specification | `ElementInvokerFactory`, `RecordedInvoker` |
| 2.8, 5.1.2, 5.2.2 (5.0) | Reserves: `@Reserve` on a class or a producer or through a stereotype, disabled unless a priority of its own selects it (a reserve producer does not take its class's), a producer of a disabled reserve disabled with it, a reserve that is also an alternative and a reserve that declares an alternative producer as definition errors, and the resolution of section 5.2.2 - reserves give way to any other bean, the highest priority wins among reserves alone - for injection points, lookups, names and the bean manager alike | `BeanAttributes`, `BeanDiscoveryVisitor`, `ProducerVisitor`, `UnselectedReserve`, `CdiResolution` |
| 2.9 (5.0) | Eager initialization: `@Eager` on an application scoped class, producer, synthetic bean or stereotype, its contextual instance created before `Startup`; on a bean of another normal scope or the dependent pseudo-scope, or a stereotype declaring one, a definition error | `BeanAttributes`, `ContainerLifecycle`, `SynthesisPhase` |
| 2.10 (5.0) | Automatic closing: `@AutoClose` on a class, producer, synthetic bean or stereotype, `close()` called on an instance whose class implements `AutoCloseable` as it is destroyed - a produced or synthetic one right after its disposer - with what it throws logged | `DisposerInvoker`, `RecordedSynthesis` |
| 10.5 (5.0) | Asynchronous invokers: the async handlers found as the application compiles, malformed ones a definition error, two of one async type - of either kind, a built-in one among them - a deployment problem unless the compiler option `micronaut.cdi.asyncHandlerSelection` selects one, the built-in `CompletionStage`, `CompletableFuture` and `Flow.Publisher` handlers, and the dependent instances of an invocation destroyed once it has returned and its action completed; `InvokerValidation.ensureAsyncHandlerExists` in the validation phase | `AsyncHandlerTypes`, `ElementInvokerFactory`, `RecordedInvoker`, `AsyncInvocation` |
| 12.5 (5.0) | Injection points of synthetic beans: `SyntheticBeanBuilder.withInjectionPoint`, validated as the container starts, looked up through `SyntheticInjections` - an unregistered one refused, a dependent instance told the synthetic bean as the bean of its injection point and destroyed with it - and whichever of the creator's and disposer's two methods the class implements, read as it compiles | `RecordingBeanBuilder`, `SynthesisPhase`, `RecordedSynthesis`, `CdiSyntheticInjections` |
| 12.4 (5.0) | `@Registration(types = ...)` naming a `TypeLiteral` subclass for a parameterized type, matched against bean types and observed types; a raw `TypeLiteral` or a type variable a definition error | `ExtensionMethods` |
| 6.4 (5.0) | Global scopes: the application and dependent scopes have the container's context alone, and a build compatible extension registering another for them is a deployment problem; a context an extension registers for the request scope stands beside the container's own, the active one serving the scope's beans | `DiscoveredClasses`, `ExtensionContexts` |
| 5.6.1, 9.2 (5.0) | Wildcards: `Event<?>`, `Event<? extends X>`, `Instance<? super X>` and an `Instance` of such an `Event` as definition errors at an injection point; an `Instance<? extends X>` looks up `X` and an `Event<? super X>` fires `X`, and a programmatic lookup of one that names no type is refused | `InjectionPointRulesVisitor`, `CdiInstanceFactory`, `CdiEventFactory`, `SpecificationTypes` |
| 9.3.2 (5.0) | An observer of a primitive type notified of an event of its wrapper | `CdiAssignability` |
| 6.5.3 (5.0) | The `InjectionPoint` of a lookup through an `Instance` that was not injected: no bean, member or annotated model | `CdiInjectionPoint` |
| 11.3 (5.0) | `BeanContainer.unwrapClientProxy`, through the scoped proxy's own resolution of its target | `CdiBeanContainer` |
| 5.6.1, 9.2 (5.0) | The built-in `Instance` and `Event` beans reporting `@Any` and `@Default` | `CdiBean` |
| 12 (5.0) | `ClassInfo.isSealed()` and `permittedSubclasses()` of the language model | `ElementClassInfo` |
| 25 (SE, 5.0) | `SeContainerInitializer.addBuildCompatibleExtensions`, accepting an extension a compilation of the application recorded running | `MicronautSeContainerInitializer`, `CdiDeploymentRecord` |
| 7.2 | The container's invocations of observer, producer and disposer methods as business method invocations, intercepted by the bean's method interceptors - through the client proxy of a normal scoped bean where the method is bound to interceptors or the bean's class declares or inherits an around-invoke method, whether the bean declares the method or inherits it | `CdiObserverMethod`, `DisposerInvoker`, `CdiResolution` |
| 2.5.1 (5.0) | The bean discovery mode of `beans.xml`: `all` a deployment problem as any container starts, `none` no bean archive of an SE container that discovers; nothing else of a descriptor is read | `BeanArchives`, `DeploymentValidation`, `MicronautSeContainerInitializer` |
| 5.5.8 (5.0) | Bean metadata: the dependent `@Default Bean` of the bean an injection point belongs to - a class bean at a field, constructor or initializer, the produced bean at a parameter of its producer or disposer method, the declaring bean at a parameter of an observer method, a synthetic bean through `SyntheticInjections` - and the `@Default Interceptor` of an interceptor class, each the container's own `Bean` or `Interceptor` of it, read off the resolution path as the bean is created, a `Bean` of another type than the one the point is handed - of the declaring class at a producer or disposer parameter among them - a definition error; the `@Intercepted Bean` is not yet implemented, see below | `CdiBeanMetadataFactory`, `CdiInterceptorMetadataFactory`, `ContainerInjectionVisitor`, `CdiObserverMethod`, `DisposerInvoker` |

## Not yet implemented

The transaction phases an observer may name (9.4) have no transactions to observe here and are notified as
if `IN_PROGRESS`.

The `@Intercepted Bean` of section 5.5.8 - the metadata of the bean an interceptor instance intercepts - is not
built. The processor accepts the point on an interceptor as written `Bean<?>` and refuses it elsewhere, but creating
an interceptor instance that declares one fails with an `UnsupportedOperationException`. The metadata of the bean an
injection point belongs to is read off the resolution path, and an interceptor instance is created by the Jakarta
Interceptors advice through the `BeanDependencyResolver` Micronaut hands it, whose resolution begins a path of its
own: it names the interceptor's own construction and nothing of the bean being intercepted, whose
`InterceptionTarget` only the advice is handed. See "Open points in Micronaut Core".

## Differences

### The bean manager is an `ELAwareBeanManager`

*CDI 5.0.* The expression-language methods are gone from `BeanManager`; they are on `ELAwareBeanManager`, in the
supplemental `jakarta.cdi:jakarta.cdi-el-api`, which depends on the Jakarta Expression Language API. The
container's bean manager implements it, as it implemented the deprecated methods of CDI 4.1, so `micronaut-cdi`
carries that API as `jakarta.enterprise.cdi-api:4.1.0` carried the Expression Language API before it: an
application that evaluates no expressions has two small API jars it does not use. Evaluating an expression is still
the optional `micronaut-cdi-el` module's, and the two methods fail naming that module where it is absent.

### Reserves, eager and auto-closeable beans are recorded as they compile

*CDI 5.0 sections 2.8 to 2.10.* What a bean is of the three is read from its class, its producer or its
stereotypes while it compiles and recorded on its definition (`CdiBeanAttributes`), every member written on a
producer so that what its class says does not reach it - none of the three is inherited by a producer. A reserve
that no priority selects is no bean, as an unselected alternative is, and a producer of one is not a producer.

### An auto-closeable class bean is closed once it is destroyed

*CDI 5.0 sections 2.10 and 7.3.1.* `close()` is to be called after the `PreDestroy` callbacks of an
auto-closeable managed bean and before its dependent objects are destroyed. Micronaut Core destroys a bean as one
step - pre-destroy listeners, `PreDestroy` methods, the release of the dependents - with no hook between the last
two, so a class bean is closed by a `BeanDestroyedEventListener`, after its dependents. A produced bean is closed in
the right place, right after its disposer method, which the container invokes from the pre-destroy listener, and so
is a synthetic bean, by the disposer of the runtime definition it is registered with, after its extension's disposer. The
kit's `SimpleBeanLifecycleTest#testDependentsDestroyedAfterPreDestroyAndAutoClose`, which asserts the order, is left
out by name.

Calling `close()` on the instance is no business method invocation, so it is not to be intercepted. An intercepted
bean is the subclass Micronaut generated for it, whose `close()` intercepts wherever it is called from, and Micronaut
Core offers no way to call the method past its interceptors; `InterceptorInvocationTest#testCloseIsNotInterceptedDuringDestruction`
is left out by name. Both are open points in Micronaut Core below.

### Async handlers are found as the application compiles

*CDI 5.0 section 10.5.* Whether a method is asynchronous turns on the type arguments of the async handlers, which
are read where they are known: as the application compiles, from the service entries of
`AsyncHandler.ReturnType` and `AsyncHandler.ParameterType` on the class path of the compilation - a handler library
the application depends on - read through Core's `VisitorContext.getClasspathResources`, from those the processor
path holds, as a build compatible extension is found, or from the compiler option `micronaut.cdi.asyncHandlers`. A
handler the module being compiled declares is on neither path while it compiles, and is named with the option; one on
the application's runtime class path alone is not one the invoker was compiled with, and one on the processor path
that the compilation cannot resolve is no handler of it. The handlers are read once per compilation, as it starts.
Core reaches the class path through the internals of javac: where a compiler does not export
`com.sun.tools.javac.processing` to the processor, Core reads nothing there and says so once, and only the processor
path and the option name handlers. KSP reads no resource of the class path at all, and a Kotlin compilation that runs
build compatible extensions is warned of it. Each read of the class path prints Core's "experimental" note, once for
each of the two service entries. Where two handlers have one async type the compiler option
`micronaut.cdi.asyncHandlerSelection` - `asyncType=handlerClass` pairs separated by commas - is the means of
configuration the specification asks for: it selects the handler of a type, a built-in type among them, and the
others of that type are left out; `asyncType=builtin` keeps the container's own handler of a built-in type over a
registered one. A selection naming no registered handler, one of another type, or `builtin` for a type with no
built-in handler is a deployment problem. A handler class is matched by its canonical name, so `a.B$C` and `a.B.C`
name one handler. The option is read per compilation: every module compiled with the colliding handlers on its paths
repeats it. The built-in handlers are the container's; any other is
instantiated through the service loader, which is reflection, and so is the optional `micronaut-cdi-reflection`
module's: without it an invoker of a method a custom handler matched fails, naming the module.

The specification leaves open when the action a built-in `Flow.Publisher` stands for is complete. Here it is when the
first subscription to the publisher handed back terminates - completed, failed or cancelled: a publisher subscribed to
again afterwards runs that subscription over dependent instances already destroyed, and one never subscribed to never
has them destroyed. A publisher that is subscribed to once, as a reactive stream returned from a
method usually is, sees its dependents live exactly as long as the subscription.

### A build compatible extension handed to the SE bootstrap is one the compilation ran

*CDI 5.0 section 25.1.* `SeContainerInitializer.addBuildCompatibleExtensions` names extensions to run as the
container is built. An extension of this container runs as the application compiles, so the bootstrap accepts one
the compilation recorded running and refuses any other with a `DeploymentException`. Every compilation that runs
extensions writes the definition of a `CdiDeploymentRecord` naming them - one bean definition of the kind every bean
has, which the container reads and never creates - whether it found them by their service entries or was handed them
with the compiler option `micronaut.cdi.extensions`; the synthetic beans and observers they described name them too.
An extension registered only on the runtime class path is refused, as it never ran. The kit's
`BootstrapSEContainerTest#testAddBuildCompatibleExtension` hands the bootstrap an extension its archive does not
register, expecting it to run, and is left out by name. `DiscoveredAndRegisteredBceTest` hands
it one its archive registers as a service provider: the kit adapter compiles that archive with the extension before
the class runs (`SeClassPathListener`), as the launched application would have been compiled, and the test runs.

### A class is discovered by a bean defining annotation it declares

*CDI 5.0 section 2.5.1, the kit's sealed classes.* A built-in scope annotation is `@Inherited`, and Java reads a
class that inherits one as annotated with it. A bean archive discovers a class by a bean defining annotation the
class declares, so a subclass that declares no scope, no stereotype and not `@Interceptor`, and no producer or
observer method of its own (one it inherits is its superclass's), is no bean of its own where it is discovered however its superclass is scoped (`CdiScopeVisitor`,
`UndiscoveredSubclass`); one that declares a stereotype keeps the scope it inherits, as section 2.3 has it. A class
handed to the synthetic archive of the SE bootstrap (`addBeanClasses`, with discovery on or off) is a bean with the
scope it inherits: the bootstrap names those classes in a property the condition reads. The archive, and the classpath
a restricted bootstrap narrows to, also keep the container's infrastructure, which is told by the processor's record
on a class (`ExtensionComponents.isInfrastructure`): a bean with nothing of the specification recorded - no scope of
the specification, no producer - whose class was not compiled with `micronaut-cdi-processor` counts as
infrastructure. That is Micronaut's own beans and this module's, but also a plain `@Singleton` of the application
compiled without the processor - a library module built with `micronaut-inject-java` alone - which is therefore a bean
of every container, whatever `disableDiscovery().addBeanClasses(...)` or `addPackages(...)` selected, and is not
reported to a portable extension as a bean of the application. A class the processor did not compile is not part of
a CDI archive; compile such a module with the processor to have its beans selected like the application's. This differs from the 4.1 module,
where such a subclass was a bean: the common case is a mock written as `@Alternative @Priority(1) class Mock extends
Real`, which is now no bean and leaves `Real` in place. The processor warns where a class it does not discover
declares `@Alternative`, `@Priority`, `@Named`, a qualifier, an interceptor binding or an `@Inject` member.
An archive whose `META-INF/beans.xml` declares `bean-discovery-mode="none"` is not a bean archive: the SE bootstrap,
when it discovers, leaves out every bean whose definition was compiled into that archive
(`SeNoneDiscoveryArchiveTest`). The descriptor is read at runtime, by the archive the definition's class is loaded
from, because the processor compiles a library before it is packaged with its descriptor; a directory of classes
counts as an archive only where its `beans.xml` sits beside the classes, so a build that keeps resources in a
directory of their own - Gradle's `build/resources/main` - is not narrowed until it is packaged.

### beans.xml and bean archives

*CDI 5.0 section 2.5.1.* An implementation that does not support CDI Full ignores a `beans.xml` except for its bean
discovery mode, and this one reads nothing else of it. The descriptors are found at runtime, as the
`META-INF/beans.xml` resources the application's class loader lists, each standing for the archive whose URL prefix
it was found under - a jar, or a directory of classes with its descriptor beside them; the mode is the attribute of
the descriptor's root element as an XML parser reads it, an empty descriptor or one that names no mode is
`annotated`, and one that is not well formed is a deployment problem (`BeanArchives`).

- `all` belongs to CDI Full: an archive that declares it is a deployment problem, a jakarta `DeploymentException`
  reported by the deployment validation as the container starts, whether it is started by the SE bootstrap or as a
  Micronaut application context with this module on the class path (`AllDiscoveryArchiveTest`).
- `none` makes an archive no bean archive. The SE bootstrap, when it discovers, leaves out the beans compiled into it,
  as described above; a Micronaut application context started directly deploys what the processor compiled, an
  archive with such a descriptor included, since what is deployed there is decided by what was compiled with the
  processor rather than by archives.
- An archive that registers a portable or build compatible extension and has no `beans.xml` is no bean archive: only
  the classes its extensions add are beans of it. This is not enforced by the container. The processor compiles a
  library before it is packaged, with or without a descriptor, and a class an extension adds through
  `ScannedClasses` is compiled as any other, so telling the two apart at runtime would take a record of the scanned
  classes of each archive beside the descriptors the class loader lists, and the archives a program or test builds in
  memory have no URL to list them by. The kit's adapter decides it for the archives it deploys
  (`MicronautDeployableContainer`), from the archive's entries, keeping only the classes the deployment's extensions
  scanned. An application whose library registers an extension and should contribute no beans of its own leaves that
  library's classes out of the processor's compilation, or vetoes them.

### A class written as a decorator is no bean

*CDI Full, chapter 8 of 4.1.* Decorators belong to CDI Full and are not implemented. A class annotated
`jakarta.decorator.Decorator` is no bean here (`BeanDiscoveryVisitor`): it is not resolvable, decorates nothing, and
is not reported as an error, so the beans it would have decorated are invoked undecorated
(`FullOnlyDeploymentsTest`). It is left out rather than made a plain bean, whose delegate injection point would be
ambiguous between the decorator and what it decorates. Asking for the metadata of a decorator - `Decorator<X>`, the
`@Decorated Bean<X>` - is a definition error as the class compiles (`DecoratorMetadataInjectionTest`).

### A cycle of pseudo-scoped beans fails as it is created

*Section 5.4.* The container supports a dependency cycle when one of the beans in it has a normal scope, through its
client proxy, and the specification requires no more. A cycle through beans of pseudo-scopes alone - `@Dependent`,
`@Singleton` - is not detected as the container starts: the deployment deploys, and the creation of a bean of the
cycle fails with Micronaut's circular dependency failure (`FullOnlyDeploymentsTest`). Weld rejects such a deployment
as it starts; this container validates the injection points of each bean one at a time, and does not walk the graph
of the deployment for cycles.

### A lookup of Micronaut's resolves to the default bean through the resolution customizer

Section 3.8 has an injection point that declares no qualifier looking for the default qualifier, and section
2.3 has a bean that declares no qualifier having it. Both halves are applied by the container. The processor
writes `@Default` onto a bean that declares no qualifier (`DefaultQualifierVisitor`), and every injection point of
a bean of the specification is resolved by the container rather than by Micronaut
([Container injection](#container-injection-resolves-the-full-declared-bean-type)): among the beans of its type,
the ones that have every qualifier the point requires, `@Default` where it names none. An `Instance`, the bean
manager and the deployment validation select their beans the same way, so none of them can resolve a type
differently from an injection point.

The injection points of a bean of Micronaut's own are not resolved by the container, and neither is a program's
own `BeanContext.getBean`. Where several beans are candidates for one and no primary bean decides, Micronaut asks
the container's resolution customizer (`CdiResolutionCustomizer.resolveNonUniqueBean`), which picks among the
beans of the specification as the specification does: one that names no qualifier resolves to the bean with the
default qualifier rather than being ambiguous - by the qualifiers the container records of each bean, so a bean a
portable extension gave a qualifier of its own is no longer a default one (`PortableQualifierDefaultBeanTest`) -
and a selected alternative of the highest priority outranks the rest. No bean is declared Micronaut's `@Primary` for it, so an application's own primary bean decides as it does
without this module, a class written with the singleton pseudo-scope alone among them. The difference left is
there: at a point of a bean of Micronaut's own, or in a `BeanContext.getBean`, that names no
qualifier where every candidate is qualified, the specification has no bean to resolve, and Micronaut resolves
one.

A class written with the singleton pseudo-scope alone, `jakarta.inject.Singleton`, is given the default qualifier
and its name as a bean of the specification is (`SpecificationBeans.isBean`), since the specification names the
pseudo-scope a scope of its own and Micronaut writes the same annotation; the rules a bean of the specification is
held to as it compiles, and the container's resolution of its injection points, are not applied to it, since
Micronaut's own beans carry the same annotation. That includes the rule of section 6.5.3 that only a dependent bean
may be handed the `@Default InjectionPoint`: such a class injected with one compiles (`InjectionPointScopeRulesTest`).
A producer that declares `@Singleton` or a pseudo-scope of the application's own, which is a bean of the
specification, is held to the rule.

A bean whose `Typed` leaves its own class out of its bean types, or names no type, is still the bean that declares its
producers, disposers and observer methods, and is created as `Object` where the container already chose it
(`CdiResolution.creationTypeOf`, `TypedAwayDeclaringBeanTest`). The definition Micronaut generates for a product
resolves the bean declaring its producer by the declaring class (`BeanResolutionContext.getFactoryBean`), and the
interceptors runtime finds the definition describing the around-invoke methods a class declares or inherits by the
class, so the processor keeps every such class resolvable by its class to Micronaut: `BeanContext.getBean` of the
class finds such a bean, while the container's resolution - injection points, `Instance`, `BeanContainer.getBeans` -
compares the bean types its `Typed` gives it, and does not. Micronaut gives the product of a producer field, and the
client proxy of a normal scoped product of a producer method, the types its class is resolvable by as well, after
those the producer names, and compiles no type named twice; the processor writes the product's own types on the
producer, leaving out those the class names, and a product is no candidate of a class it is no instance of
(`ProducerTypesMatrixTest`). A `getFactoryBean` that resolved the declaring
definition the product names rather than a bean of its class would make this unnecessary; see "Open points in
Micronaut Core".

### An unproxyable normal scoped bean is detected as it is compiled

*Section 3.10.* A bean in a normal scope has to be proxyable, and the specification has the container detect a
bean that is not: a final class, a class with a final method, a primitive, an array. A sealed class is detected
too: a proxy is a subclass it does not permit. This module detects them as
the class compiles. An intercepted bean that cannot be proxied is refused by the compiler. A bean in a normal
scope deploys, as the specification has it, and what is wrong with it is recorded: an injection point that
resolves to it is a `DeploymentException` the container reports as it starts, whichever way it was started
(CDI 4.1 section 5.4), and a contextual reference asked for at runtime - through the bean manager, or through
`Instance` by `get()`, a handle or iteration - is an `UnproxyableResolutionException`
(`DeploymentValidationTest.aProgrammaticLookupOfAnUnproxyableNormalScopedBeanIsAnUnproxyableResolution`). The
check is made against the bean's class rather than the type an injection point declares: section 3.10 asks only
that the declared type be proxyable, so an `@Inject Service` resolving to a final `@RequestScoped` class
implementing the interface `Service` deploys in Weld, while here it is a deployment problem. Micronaut's scoped
proxy extends the bean's class; a proxy implementing only the interfaces of the injection point would be a class
the processor does not generate.
The kit's deployments that exist to be rejected are excluded from the scenarios compiled here for that reason,
listed by name in `cdi-tck/build.gradle`.

### What takes the whole deployment is validated as the container starts

*CDI 4.1 sections 5.2.2, 5.3.1, 5.4 and 13.2.* What can be judged while one class compiles is reported by the
compiler. Which bean an injection point resolves to, and which beans share a name, takes the whole deployment -
a bean may be compiled in another module, or be registered as the container starts - so the container validates
its beans as it starts, from what they were compiled with, through the SE bootstrap and an `ApplicationContext`
alike, and with portable extensions before `AfterDeploymentValidation`. An injection point of a bean's fields,
constructor, initializer methods, producer methods, and observer and disposer methods - those of a bean in a normal
scope read from the definition its client proxy stands in front of - that resolves to no bean, to more than one
that cannot be told apart, or to a bean in a normal scope that cannot be proxied; two beans of one name; and a
name that is the path prefix of another - each is a `DeploymentException`, every one found being reported. A bean another
one replaces with Micronaut's `Replaces` is no bean of the deployment: its dependencies and its name are not
validated, and neither a lookup by its types nor one by its name finds it.

Only the beans of the specification are validated; a bean of Micronaut's own that shares the context is resolved
by Micronaut's rules. A point is validated by the selection it is resolved by as the bean is created
(`CdiBeanContainer.selectionFor`), and one that selection leaves to Micronaut's rules is validated by them. An
injection point is validated whatever package its type is in: what the container hands
the constructor of the subclass Micronaut generates for an intercepted bean is told by what it is, and the bean
manager, a built-in bean, is handed the context it belongs to. A disposer's parameters are validated as the
overload its producer recorded, which is the one invoked. Collections, arrays, streams, maps and `Optional`
injection require a bean of the full declared type. Explicitly nullable injection may be unsatisfied, though not ambiguous. An
injection point of `Instance`, `Provider`, `Event` or `InjectionPoint`, or of their Micronaut forms, resolves
late by design and is not validated, and neither is one Micronaut resolves itself - the context, a value of the
configuration - which the processor leaves unmarked.

A deployment is the beans its container sees, so a program that keeps beans for different deployments on one
classpath narrows each container to its own: the SE bootstrap's synthetic archive, a beans predicate, or a
`@Requires` the deployment meets.

### A field is injected only where it is annotated Inject

*CDI 4.1 section 3.6.* Micronaut injects a field that declares a qualifier even without `@Inject`. A qualifier on
a field of a bean that is neither injected nor a producer field qualifies nothing in the specification, whether
it was written there or a build compatible extension added it, so it is taken off as the bean compiles and the
field is left as it was initialized.
Under KSP the exception is a Kotlin property that declares a qualifier and no `Inject`: Micronaut's Kotlin metadata
reads the qualifier of a property as `Inject` on the property and its setter, so the processor cannot tell it from
one written with `Inject`, and the property is injected.

### A private member is read reflectively

*Sections 3.2, 3.3, 3.4, 3.7, 3.8 and 9.4.* The specification allows a producer method, a producer field, a
disposer method and an observer method to be private, and a private member cannot be read from the bean definition
Micronaut generates beside it. Such a member is annotated `@ReflectiveAccess`, which is Micronaut's way of saying
that it is read reflectively, and only that member is: everything else about the bean goes on being resolved the
way it was compiled. What the author wrote therefore decides where reflection is used, rather than the module
deciding it for them. A private injected field, initializer method, lifecycle callback or constructor is the same
case, written by Micronaut Core's own definition writer as it writes one for any Micronaut bean: it is reached with
a reflective lookup and `setAccessible`. The `NoReflection` check of the build reads the sources of this module, not
the generated definitions nor Micronaut Core; README, "Reflection", lists the reflection that remains with
`micronaut-cdi` alone.

### A qualifier is compared as the values it was compiled with

*Sections 3.3, 5.2 and 9.3.* The specification's interfaces take and report a qualifier as an annotation
instance. The container compares one as the values it was written with: two qualifiers are the same when they
are of one type and their binding members are equal, a member left at its default being equal to the default
written down. Nothing is materialized to resolve a bean, inject an `Event` or an `Instance`, or notify an
observer. An instance is made only when a program asks for one - `Bean.getQualifiers()` and its like - and that
is the reflection module's, which synthesises it with Micronaut's `ReflectionAnnotations` and reads the members
of one a program hands over the same way.

The members that do not bind are recorded once, the way Micronaut records its own `@NonBinding` members: listed
under `$nonBinding` in the values of the qualifier. Since Micronaut Core 5.3 Micronaut lists every member the
annotation interface marks on every occurrence it compiles, one that leaves the member at its default among them,
and on its qualifier stereotype. It reads the members from the compilation's view of the annotation interface, so a
member a build compatible extension marked `@Nonbinding` while the compilation discovered its classes, which the
discovery phase marks on the members of the interface as the compilation holds it, is listed on every occurrence
read afterwards as one the source marks is. The processor adds only what Micronaut does not read
(`NonbindingMembers.complete`): the members a qualifier the processor records for a synthetic component excludes,
which an extension composed as a value nested in the record of the component rather than the compiler reading it.
The interceptor bindings are compared by the Jakarta Interceptors implementation from
what its processor recorded of each occurrence, so a member an extension marked has to be listed as the class
compiles, and is not added at run time. A qualifier the program
composes as an `AnnotationValue` lists nothing, and one read from an annotation instance lists what its type
marks, so a member is left out of a comparison when either side lists it. An injection point, a programmatic lookup
and the bean manager select their beans by these and nothing else: the container hands Micronaut a qualifier of its
own, `CdiBeanQualifier`, which compares them (`CdiBeanContainer.beansOf`). Micronaut's own qualifier for an
annotation instance or value (`Qualifiers.byAnnotation(Annotation)`, `byAnnotation(AnnotationMetadata,
AnnotationValue)`) no longer falls back to the name of the bean class since Micronaut Core 5.3, but it compares by
the qualifiers a bean was compiled with alone, while the qualifiers of a bean of the
specification are also the ones a portable extension added as the container started, a bean that declares
none has `@Default` and `@Any`; so the container compares the qualifiers itself, each pair of values as Micronaut
compares two annotations.

A qualifier and an interceptor binding are compared by one rule, Micronaut's `AnnotationValue.matches` (since
Micronaut Core 5.3, #14147, the comparison Micronaut's own exact interceptor binding qualifier is built on), so that
`areQualifiersEquivalent` and `areInterceptorBindingsEquivalent` answer alike: the members a value leaves out
filled in from the defaults it carries, or from the other side's where it carries none, the members either side
lists under `$nonBinding` left out of both, only `$nonBinding` and `$stereotypes` of Micronaut's members left out,
an array element by element, and an annotation held by a member compared the same way - by the members it binds
by rather than by every member, which section 5.2.6 leaves non-portable for a qualifier member that is an
annotation and is not `@Nonbinding` (`CdiQualifier.matches`). Since Micronaut Core 5.3 (#14194) it also compares a
member value as compiled metadata records it - an enum constant as its name, a class as its name, a primitive array
element by element - so a value a program composed with `AnnotationValueBuilder.member(String, Enum)` selects the
bean compiled with the constant, and a member bound to the empty string matches one left out with no default
recorded, since Micronaut records no default of the empty string for an annotation compiled from Java (`@Zone("")`
is `@Zone`), while `@Level("")` is not `@Level` where the member defaults to `"INFO"`. What the container does beside
it, for a value Micronaut has no compiled side to complete from:

- **A value that carries no defaults is given the ones Micronaut registered for its type**, and **one read from an
  annotation instance lists the members its type marks under `$nonBinding`**. Against a compiled qualifier neither
  is needed, Micronaut taking both from the other side; they are for two values that both lack them - two
  instances compared with each other - and for the hash code.
- **`getQualifierHashCode` and `getInterceptorBindingHashCode` are Micronaut's `AnnotationValue.bindingHashCode`**
  (since Micronaut Core 5.3, #14194), which agrees with `AnnotationValue.matches` for values that carry their
  defaults and list their non-binding members, as the container completes them: the binding members are hashed at
  the defaults the value carries, an annotation a member holds by its name and an empty string not at all, and the
  specification's tests ask two qualifiers that differ by a binding member to hash differently
  (`QualifierHashCodeTest`).

An annotation literal a program hands to `select`, `getBeans` and their like is a reflection object. The
literals of the specification and a literal of a qualifier with no binding member are taken as they are. A
literal of a type listed in `@RegisterAnnotations` is read by the builder Micronaut generates for the type, through
its accessors (`AnnotationBuilder.toMap`), found by `AnnotationBuilder.find(Class, ClassLoader)` with the class loader
of the application, which searches the builders of Micronaut, of the class loader of the type and of that class
loader (since Micronaut Core 5.3, #14484); a builder generated by an earlier version of Micronaut, which cannot
read, leaves the literal to the reflection module. Any other literal has to be read member by member, which
needs `micronaut-cdi-reflection`: without it the lookup fails with an `UnsupportedOperationException` that names
the qualifier type and the module, rather than selecting as though the literal were written at its defaults. The reflection-free
form of the same selection is an `AnnotationValue`, through `MicronautInstance`, `MicronautEvent` and
`MicronautBeanContainer`.

What the container has to know of a qualifier or interceptor binding type - whether it is one, its members and
which of them bind, whether it is repeatable, its retention - is read from the compiled metadata of the beans
(`CompiledAnnotationTypes`): the class level metadata of every definition, which loads no definition, the records
of the synthetic components and of the qualifiers an extension registered. A type no bean class carries, used only
where a bean is injected or a method of it invoked, is known from the class level metadata as well: the processor
records on every class it visits the qualifier and binding types its constructors, fields and methods - inherited
ones included - and their parameters use, with the members of each as the compilation saw its interface, the ones
that do not bind and whether it is retained at runtime (`AnnotationTypesVisitor`, `CdiAnnotationTypes`). The
members are read only of a class Micronaut may write a definition of - declared a bean, executable, qualified, a
factory, configuration, advised, or concrete with an injected member, as Micronaut's `BeanDefinitionCreatorFactory`
decides - since the record is read from definitions alone; every other class carries the record empty, as the mark
that the processor compiled it. A type only a bean compiled without this processor uses that way has no record. The record of a qualifier a build compatible extension registered carries the
members the compilation saw its interface declare and the ones that do not bind, so that one no bean class carries
is not taken for a marker by its name alone. A member is whatever the interface declares, a name with a leading
dollar sign included; only the names Micronaut keeps among the values of an annotation (`$nonBinding`,
`$stereotypes`) are not members. An annotation `BeforeBeanDiscovery.addQualifier` makes a qualifier is one
for that container. A type the application was not compiled with has no record, and is asked of its class by the
reflection module.

### Bean types, observed types and event types are what the compiler recorded

*Sections 3.1, 5.2.1 and 9.1.* The type closure of a bean, the type an observer observes and the closure
an event is matched by are properties of generic signatures, which the container does not read. The processor
records each: the hierarchy of the class of a bean and of the class a producer produces, whose closure the
container reads for the class over its own type variables, or for the type the producer declared as its
definition holds it (`BeanDefinition.getDeclaredBeanType`), with the bounds of the variables and wildcards among
its arguments erased to their classes, as typesafe resolution compares them - a bean a factory method or field of
Micronaut's own produces, whose definition names the factory as its declaring type
(`BeanDefinition.getDeclaringType`), the same way as a producer's: a `@Bean List<Part>` is a `Collection<Part>` and
no `Collection<Long>`; the observed type on the
observer; and the closure and the type variables of every other class a compilation compiles that has a
parameterized type above it or declares type variables - less an interface,
an abstract class and an annotation literal, which are never the class of an event object - with the closure of
every class a recorded type names as a type argument or a bound, a class of the JDK or of a library among them,
which is what a bound is compared against, as Micronaut's type hierarchy record of the class
(`VisitorContext.tryRecordTypeHierarchy`, found at run time with `TypeHierarchies.find`). The class is recorded from
the element being visited, every time it is, and nothing is remembered from one class to the next
(`TypeHierarchyRecords`): Micronaut writes the record into the package of that element - a class of another package,
of the JDK or of a library, into a sub-package of it named after the class's
(`com.example.$$java.lang.$Integer$TypeHierarchy`) - once per package however often it is asked, leaves out a
supertype it cannot name from there - a class that is not public and of another package, or a public one whose
arguments name such a class - and names it in `TypeHierarchy.getOmittedSuperTypeNames()`, reporting the same as it
writes the record (`TypeHierarchyRecord.isComplete()`), and refuses a class whose variables are bounded by such a
class or that is an inner class of a generic class. A bean whose class, or the class its producer produces,
Micronaut refused, or whose record it reports leaving a supertype out, has its closure written on the bean or on its
producer as well (`CdiBeanTypes`), exactly then, and the container reads that where the record it finds of the class
names a supertype it left out (`RecordedTypeIndex`, `CdiBean`). That closure, and the bean types the registration phase
of an extension is told, are the supertypes Micronaut lists (`ClassElement.getAllSuperTypes()`), each once however many
paths of a diamond reach it and those of a raw type raw, less `Object`, which the reader adds once, and an array or a
primitive with none beyond itself.
Inside the container each of these types is a Micronaut `Argument`; a `java.lang.reflect.Type` is
read into one where a program hands it to the specification's API and made from one where that API reports it,
in `io.micronaut.cdi.internal.type`, and not by Micronaut's `ReflectionArguments`, whose exact readings are in a
module that reads classes (see [Open points in Micronaut Core](#open-points-in-micronaut-core)).
The type of an event is the class of the event object with its type variables resolved from the
type the event was fired as, worked out from that record, through the type arguments and the components of the arrays the
supertypes of the class use them in - `class Batch<T> implements Payload<T[]>` fired as `Payload<String[]>` is a
`Batch<String>` - and an object whose class leaves a variable
unresolved is refused from it.

A class no compilation with this processor has seen has no record. With `micronaut-cdi-reflection` its generic
signature is read, as the specification assumes. Without it a bean of such a class has its class and the raw
types Micronaut exposes it as for bean types, and an event of such a class is of the type it was fired as where
that names its class and of its raw class otherwise. Its closure is the closure of its raw class and that of the
type it was fired as, which `Event<T>.fire(T)` makes a supertype of the class: an `ArrayList` fired through an
`Event<List<Duck>>` is observed as a `List<Duck>`. It is observed by an observer of a raw type, of the type it was
fired as or of a type above that, and not by an observer of a parameterized supertype between its class and the
type it was fired as. `MicronautEvent.select(Argument)`
states the event type in full and needs no record and no module.

### The API written in terms of reflection is an optional module

*Sections 5.5.7, 5.5.8, 5.6, 9.4.3, 11.1.4 and 11.1.8 to 11.1.10, and of CDI Full 23.1 and 23.3.10.*
`micronaut-cdi` reads no class back, and the build holds it to that: the `NoReflection` check allows it nothing
(no `allowIn` and no `allowCalls` is left in `cdi/build.gradle`); a `java.lang.reflect.Type` it is handed is read
into Micronaut's form of it by core's `Argument.of(Type)`. A type it reports - a bean type, the type of an
injection point, of an observed event or of an event's metadata - is the one Micronaut renders the argument it holds
into (`Argument.asType()`, since Micronaut Core 5.3, #14081), exactly as the declaration wrote it, which reads no
class: a parameterized type, a wildcard and a generic array are equal to the ones the JDK reflects, with their hash
codes and names, and a type variable has no declaration and is equal to another rendered with the same name and
bounds. The
methods of the specification that return a reflection object, or that can only be answered from one, are
answered by `micronaut-cdi-reflection`, and without it each throws an `UnsupportedOperationException` naming the
module: `InjectionPoint.getMember()` and `getAnnotated()`; the qualifiers and interceptor
bindings of a bean, an injection point, an observer or an event reported as annotation instances, for an
annotation that is not one of the specification's and whose type the application did not list in
`@RegisterAnnotations` (Micronaut Core generates a builder for a type listed there, which makes the instance
without reflection); an annotation literal with binding members handed to a lookup, unless it carries its
values as an instance such a builder made does; `isScope`, `isNormalScope`, `isQualifier`, `isStereotype` and
`isInterceptorBinding` for an annotation the build recorded nothing of (a stereotype is recorded where a bean carries
it); `getStereotypeDefinition` and
`getInterceptorBindingDefinition`; and the generic hierarchy of a class no compilation with this processor has
seen. Everything else - resolution, injection, events, interception, the contexts, what an extension registered -
needs only `micronaut-cdi`, and
`MicronautInstance`, `MicronautEvent` and `MicronautBeanContainer` give the selections a reflection-free form.

### The application context is destroyed as the context begins to stop

*Sections 6.6.2 and 9.6.* As a Micronaut context begins to stop, before it destroys any bean, `Shutdown` is
fired; then every request still open - left active on a thread, suspended, or the work of a request that has not
returned - is destroyed, each told `@BeforeDestroyed(RequestScoped.class)` and `@Destroyed(RequestScoped.class)`
where it was told it was initialized; then `@BeforeDestroyed(ApplicationScoped.class)` is fired, the application
context is destroyed - every application scoped bean, and the dependent objects of each - and
`@Destroyed(ApplicationScoped.class)` is fired. A request scoped bean that uses an application scoped bean or a
singleton as it is destroyed therefore reaches the instance it used while the request ran, whatever order Micronaut
destroys the singletons in (`RequestOpenAtShutdownTest`); a request begun after that - by a shutdown callback, or by
a bean as it is destroyed - is destroyed as Micronaut stops the request scope, the last moment there is. Two more
things follow from the order. A bean of the singleton pseudo-scope belongs to no context and is destroyed by
Micronaut afterwards, so after `@Destroyed(ApplicationScoped.class)`. And an application scoped bean that
observes `@Destroyed(ApplicationScoped.class)`, or is reached by a singleton as it is destroyed, is a new
instance created for that, and is destroyed when the context has stopped. What an observer of these events
throws is logged and stops neither the events after it nor the context from stopping.

### Container injection resolves the full declared bean type

*Section 5.2.* `List<Foo>` and `Optional<Foo>` are bean types like any other. Every injection point of a bean of
the specification - a field, a parameter of its constructor, of an initializer or of a producer, and the
parameters of an observer and of a disposer method - is resolved by the container: `ContainerInjectionVisitor`
selects Core's `@ResolveWith` provider hook for it as the bean compiles, and `CdiBeanInjectionProvider` resolves
the full declared type with the qualifiers the container records of each bean. What Micronaut resolves itself is
left to it and not marked: a lookup (`Instance`, `Provider`, `BeanProvider`), an `Event`, the injection point
metadata, the context under the interfaces it hands itself out as, Micronaut's `Qualifier`, which it injects as the
qualifier the bean is resolved by, a value of the configuration. A point the
application marked with a `@ResolveWith` provider of its own is left to that provider and not validated: a field or
a parameter of a bean's own is supplied by Micronaut from it, and a parameter of an observer or a disposer method
by the container from it, through a resolution of its own that starts at the bean declaring the method - what the
provider creates there is not a dependent of the invocation (`CdiResolution.fromApplicationProvider`).

A point is marked by each bean of the specification that has it, declared or inherited (section 4.2) - from an
abstract class, a class with no scope, or a superclass compiled without this processor among them. Since Micronaut
Core 5.3 the mark a visitor writes on an inherited field or parameter is kept by the class it was written through,
so a bean of Micronaut's own that extends the same class keeps Micronaut's resolution and aggregation of the point:
its `List<Foo>` is collected rather than resolved as a bean of that type.

There is one selection of candidates, `CdiBeanContainer.beansOf`, which the provider, an `Instance`, the bean
manager's `getBeans` and `resolve`, the observer and disposer parameters and the deployment validation all make.
The candidates are Micronaut's: the container asks the bean context for the definitions of the raw class of the
required type (`BeanContext.getBeanDefinitions(Argument, Qualifier)`), so what Micronaut leaves out of every lookup
is left out here too - what is disabled, what an environment narrowed away, the target a proxy stands in front of,
and a bean another one replaces with Micronaut's `Replaces`, which Micronaut drops before any qualifier sees the
candidates. The qualifier handed over with the class, `CdiBeanQualifier`, keeps the beans one of whose recorded bean
types matches the full required type by the rules of section 2.4.2.1 - a type Micronaut only indexes a definition
under is none of them - and that have every required qualifier, a qualifier a portable extension added among the
ones a bean has; it leaves out an interceptor, an abstract class and the components an extension had the container
instantiate. Micronaut is asked for the raw class rather than the type so that its own matching of type arguments,
which is not the one of the specification, rejects nothing; a raw lookup has every bean exposing the class among
its candidates, a factory's `List` for `Collection` included (since Micronaut Core 5.3, #14063); and a class that
boxes a primitive is asked for as the primitive, which Micronaut's lookup argument of the customizer widens to both. The qualifier keeps nothing: the qualifiers of a bean are read as the lookup is made,
so one a portable extension adds after an earlier lookup is seen by the next one, and Micronaut keeps the candidates
of a class, never the result of a qualifier. It is never handed to the creation of a bean, where a qualifier would
become part of the key a scope holds the instance under: the selected definition is created as it is
(`resolutionContext.getBean(definition, argument)`).

Resolving one bean narrows the candidates as section 2.4.2 has it, separately from finding them: a bean of the
specification outranks a bean of Micronaut's own of the same type, and the alternatives outrank everything else
(`CdiResolution.narrowToOne`); an alternative is not made Micronaut's primary bean, and nothing is chosen while
the candidates are enumerated. What the container keeps beside Micronaut is what Micronaut has no form of and what
measurably costs to work out again: the bean types of each definition, once per context (`RecordedTypeIndex`).
The container's bean of a definition is made as it is asked for (`CdiBeanContainer.beanOf`), equal to every other
of the same definition, and holds nothing of its own. What an injection point resolves to is kept by
Micronaut rather than by the container (`CdiBeanContainer.selectionFor`): the point is looked up with
`BeanContext.findBeanDefinition` by a qualifier of its own (`SelectionQualifier`), which, handed the candidates of
the class of the point, makes the container's selection - the rules of the specification, the narrowing of section
2.4.2 and its ambiguity, the point left to Micronaut's rules among Micronaut's own beans - and admits one candidate
or none, so Micronaut's own precedence among several never applies. Micronaut keeps the concrete candidate it found
(a map that stops taking entries at 2048 lookups, shared with every lookup of Micronaut's own; each point takes one
or two, and once the map is full every further point is selected again on each injection, with no warning, which the
measurement below does not cover) and forgets it itself as definitions are registered or reloaded, so a synthetic bean
and a definition registered once the context runs are seen by the next resolution; the qualifiers a portable
extension added are part of the qualifier, so one added as the container starts selects again. The selection
qualifier is never handed to the creation of the bean, which goes through the selected definition. A point no bean
satisfies is selected again each time. Creating a dependent bean with eight injected dependencies (200,000
creations and destructions, after as many to warm up) takes 4.9 us and allocates 10.1 KB per bean, against 9.9 us
and 17.8 KB with nothing kept and 4.4 us and 7.1 KB with the container's former cache per point.
The bean types of a
definition are kept on the definition (`BeanDefinition.getCachedUnevaluatedValue`), so they go with the context and
with a definition a development reload retires, and the container keeps no map of them. A runtime definition a
program built, `registerSingleton` included, may be one object for every context it is registered with and keeps its
values for every one of them, so the types of one are worked out each time they are asked rather than kept with the
first context's index; the runtime definitions the container builds for its context and registers with it alone - a
synthetic bean, the bean of a portable extension, the scope of a context an extension registered - carry a marker
(`CdiBuiltForContext`) and keep theirs (`RecordedTypeIndexLoaderTest`); and Micronaut drops a kept
value whenever the property sources change (`CACHE_PER_REVISION`), so the types are worked out again then, though
they read no placeholder. What was
read of the qualifier and binding types (`CompiledAnnotationTypes`) as well as a definition is registered once the
context runs, or retired or added by a development reload (`WatchableBeanContext.definitions()`), since the
definitions of Micronaut's own beans are read as well. The observer methods are read from the definitions of the beans marked as
observing (`CdiObserving`) and made again after any change a watch of every definition reports (`ObserverRegistry`):
a replacement that observes nothing takes the observers of the bean it replaces, and a watch narrowed to the
observing beans does not hear of it. What an event resolves to is matched as it is fired rather than kept. The disposer of a producer and the bean and method an invoker names are found as they are
needed, among the candidates the bean context keeps for the declaring class. Core's active resolution
context creates the selected definition and retains its dependent ownership and the path the injection point
metadata is read from. Missing required producers are deployment errors.

A bean of the specification may be injected with a bean of Micronaut's own: where no bean of the specification
is of the class of the point, or none of them qualifies while beans of Micronaut's own are of it, the point is
resolved by Micronaut's rules - its qualifier, its primary bean, the one that is not secondary, its name
convention - among the beans of Micronaut's own alone (`CdiBeanContainer.selectionFor`), and validated by them. The bean
is created through the definition those rules found, for the qualifier of the point
(`BeanResolutionContext.getQualifiedBean` and its `BeanDependencyResolver` twin, since Micronaut Core 5.3, #14485):
a bean declared with Micronaut's `@Any` is created and held for that qualifier, as a lookup by it would create it,
and any other is created under the qualifier it declares (`MicronautAnyFactoryTest`). A point with no qualifier
is created through the definition alone, and an `@Any` singleton then is another instance than a lookup by type
alone finds (an open point of Micronaut Core). The point keeps
its full declared type: a `List<Foo>` is resolved as a bean of that type, as the specification has it, rather than
collected as Micronaut collects one at a point of a bean of its own. A
bean of the specification the qualifiers of the point rejected is not admitted again by Micronaut's rules: an
`@Inject @Fancy Engine` beside a bean of the specification of `Engine` that is not `@Fancy` and a bean of
Micronaut's own is not injected with the first by the prefix of its name, and an `@Inject Shape` beside a `@Fancy`
bean of the specification and a bean of Micronaut's own is injected with the bean of Micronaut's own, as an
`Instance` and the bean manager resolve it. A lookup that resolves one bean among beans of
Micronaut's own alone - `Instance.get()`, the bean manager's `resolve` - chooses by Micronaut's precedence as
well: the primary ones where there are any, the choice of the resolution customizer, the ones that are not
secondary, the lowest order, the default implementation and the exact type, as Micronaut selects among a given
collection of definitions (`BeanDefinitionRegistry.selectAmong`, since Micronaut Core 5.3). A bean of Micronaut's
own keeps Micronaut's resolution and aggregation for its own injection points, with the type rules of section
2.4.2.1 for a parameterized type a bean of the specification has (`CdiResolutionCustomizer.isCandidateBean`).

### A primitive is boxed by the lookup rather than by the bean

*Section 2.2.* A primitive type and the class that boxes it are one bean type. Micronaut resolves a bean by the
type it was written as and keeps the two apart; the container compares a primitive and the class that boxes it as
one type wherever it selects beans - an injection point of a bean of the specification, a lookup, the bean
manager. An injection point of a plain Micronaut bean is not rewritten, so it goes on
resolving the way it did: a field of `Double` injected into one does not resolve a producer of `double`.

A dependent producer that returns null satisfies a primitive injection point with the default value of the
primitive (section 2.5.2.4) - a field, a parameter of a bean's own, and a parameter of an observer or a disposer
method alike. The null product a callback parameter of a primitive type is resolved to is a dependent of the
invocation like any other: since Micronaut Core 5.3 a null registration is destroyed without its pre-destroy
listeners, and what its producer was injected with is released with it.

### Every phase of an extension runs while the application compiles

*Section 12.* Discovery runs as the compilation starts. Enhancement runs as each class is compiled, and
registration as the round that compiled it finishes. Synthesis, the registration of what it described, and
validation run once every class of the compilation has been registered, after its last round. An extension therefore goes on the annotation processor path of the project it
is written for rather than on its classpath, and is still found through the service loader as the specification
says. The running application does not load it, and an extension that is only on the runtime classpath does
nothing.

What the discovery phase says is recorded by name and applied as the named classes come past the compiler.
A class `ScannedClasses.add` names is a bean even where it says nothing at all about itself. KSP and the Groovy
compiler hand every class they compile to the bean machinery, which makes a scanned one a bean with the scope it
was given as it was visited; a scanned class of a library, which no compilation of the application compiles, is
put through the discovery, enhancement and registration phases and the visitors of the processor that read a class
- its scope, its injection points marked for the container, its bean types, its name, its default qualifier, its
producers and observers - and registered as a bean with Micronaut's `VisitorContext.registerBean`, its producers
with `produceBeans`: what the visitors recorded of a producer is given to the bean it produces, which the builder
reads anew. The rules a class is held to as it compiles are not checked of it: they are its own compilation's to
judge, and KSP reads less of a class from its bytes than of a source (a public field of a Java class reads as final). javac hands the bean machinery only the classes that
carry an annotation it reacts to, and decides which of those are beans after the visitors have run, so a bean
registered for a scanned class could stand beside the definition javac writes for it: under javac the processor
generates a `@ClassImport` source naming the scanned classes, the one source left of the extensions, and javac makes each of them a bean once. `MetaAnnotations.addContext` registers a bean of the
context class, recording the scope it serves, and the runtime obtains the context from that definition. The
annotations registered as qualifiers are recorded on a bean registered for the purpose, of the type
`CdiDeploymentRecord`, which is never created. An annotation registered as a qualifier, an interceptor binding or
a stereotype is one only if it is compiled by the same build.

A synthetic bean is registered as a bean of the creator class the extension named, without a source, and the
rest of what the extension said - the bean types, the qualifiers, the scope, the name, the priority, the
parameters - is the annotation metadata of that definition. The disposer class and the observer class of a
synthetic observer get a definition the same way. As the container starts it reads those records, registers a
bean for each synthetic bean, and obtains a creator, a disposer, an observer or a context from its definition:
it loads no extension, invokes nothing reflectively and instantiates no class by name. The parameters an
extension attaches with `withParam` are the types the specification allows, all of which an annotation value
holds. The classes the extension names have to be on the classpath the application is compiled against, and
each needs a constructor without parameters the generated definition can call. A synthetic observer reports as
its bean class the class the extension named with `declaringClass`, or the extension itself; where that class is
not on the classpath of the running application - an extension on the processor path alone - there is no class to
report, and `ObserverMethod.getBeanClass()` returns the observer class instead.

The language model an extension reads, and the annotations and types it composes with `AnnotationBuilder` and
`Types`, have one implementation, built on the compiler's view of the classes. A synthetic bean, a synthetic
observer and the built-in beans are described to the registration phase in that model too. A bean is described to
the registration phase as the container resolves it: a class bean only where the class can be one - not vetoed,
not abstract, with a bean constructor - a producer by the class that declares it, its bean types narrowed by
`Typed` and ending in `Object`, its qualifiers with `Any` and without the ones Micronaut writes of its own accord,
an alternative stereotype making it an alternative, and an observer with the priority it is notified in, written
on its parameter or on the method.

An error an extension reports through `Messages`, or a problem it throws, in synthesis, in the registration of a
synthetic component or in validation fails the compilation: there is no deployment to refuse later, and the
compilation is where the application is put together.

The phases run the same way whichever language the application is compiled in - by javac, by the Groovy
compiler, or by KSP - with no source generated for them. Micronaut calls `TypeElementVisitor.finishRound` once
every visitor has visited every class of a round, and before the beans of the round are written, in all three: the
registration phase is told about each class the round visited then, while what it does to a bean - an invoker it
asks for, for one - can still be written with the bean. It calls `TypeElementVisitor.finishCompilation` once, after
the last round, when every class of the compilation has been registered - a class another annotation processor
generated in a later round included, and under javac the scanned classes the import brought in - and synthesis,
the registration of what it described, and validation run then (`LaterRoundBeanTest`). The classes of the
compilation are kept by name and looked up again there, since KSP invalidates the elements of a round as the round
ends; one that can no longer be found fails the compilation, naming it. For the same reason a bean or an observer
the registration phase described in a round, which an extension may keep and read in synthesis or validation, looks
its class and member up again by name and signature under KSP once its round is over, and so does everything of the
language model an extension may keep - a class, a method, a field, a parameter, a record component, a class type -
with the generic arguments of a type kept and equality and hash codes that do not change with the round
(`CurrentElement`, `HandedOut`; `KeptDescriptionsTest`, `KeptDescriptionsUnderKspTest`,
`KeptDescriptionsUnderGroovyTest`). What an enhancement added to a class or a member is seen on it once looked up
again: since Micronaut Core 5.3 the annotations a visitor added are kept by the class's name and the member's
signature rather than by the compiler's element of the round, under KSP, which makes new elements every round, and
under javac alike, so a bean description an extension kept answers in synthesis and validation with the qualifiers,
scope and other annotations an enhancement added
(`KeptDescriptionsUnderKspTest.whatAnEnhancementAddedIsSeenOnceTheCompilationIsFinished`). Under javac, the import
of the scanned classes is written as the first round that visits a class of the compilation finishes, so that a
later round visits them; a scanned class another processor generates rounds later is imported all the same, since
javac reads the import in the round that has the class, and one never found fails the compilation as the import
names it. Under KSP and Groovy a scanned class that is neither compiled nor on the class path fails the compilation,
naming it.
Each class an extension named - a creator, a disposer, a synthetic observer, a context - is declared a bean with
`VisitorContext.registerBean`, which is how a bean of a class compiled elsewhere is declared in all three, and
the record of the component is put on the definition as annotation values. The definition is named after the
first class of the compilation and has every class of it as an origin.

Since what runs in `finishCompilation` follows from every class of the compilation, the visitor declares
`TypeElementVisitor.aggregatesCompilation()` whenever the compilation has build compatible extensions - one the
service loader finds on the processor path, or one the compiler options name - so such a module is not processed
incrementally class by class. A module without extensions keeps nothing from one class to the next and stays
isolating (`CompilationAggregationTest`). Under javac Micronaut's annotation processor is then an aggregating
processor of every class for Gradle's incremental compilation: whenever a source is changed, added or removed, Gradle
processes every class of the previous compilation again, without compiling the unchanged ones again, and writes again
everything the processor wrote, so that synthesis and validation always see the whole compilation; an annotation of
source retention in the compilation makes Gradle compile every source. Under KSP the definitions written in
`finishCompilation` are aggregating outputs of the files of their origins, written again whenever a source changes;
KSP cannot declare a processor aggregating before it runs, so until the extensions have written something an
incremental KSP compilation hands the visitor the changed sources only, as the documentation of
`TypeElementVisitor.finishCompilation` describes. The Groovy compiler and Python have no incremental annotation
processing.

Every compilation of an application that has the extension on
its processor path runs it, so a synthetic component is recorded by each; the record carries the extension and
the order it described the component in, and the container registers a component once however many
compilations recorded it.

### Compile-time aggregation

Every visitor of the processor is isolating and writes what it records of a class from that class alone: the
scope, the injection points, the name, the producers and observers, the default qualifier, the proxyability, the
bean types, the type hierarchy records (`TypeHierarchyRecords`, `TypeHierarchyVisitor`) and the qualifier and binding
types the members of the class use (`AnnotationTypesVisitor`), none of which keeps
anything from one class to the next, on itself, in a static field or on the attributes of the `VisitorContext`; the
one attribute the processor keeps is `CurrentElement`'s count of the rounds, below. The
non-binding members of a qualifier are Micronaut's to list on each occurrence it reads, from the compilation's view
of the annotation interface, guarded by Micronaut against two interfaces whose members are annotated with each
other; the processor lists them only on a qualifier an extension composed for a synthetic component, reading the
interface's members as it records the component (`NonbindingMembers`). What the whole deployment knows is the
container's, read as it starts from the metadata the classes were compiled with.

What still aggregates is the build compatible extensions, whose phases the specification defines over the whole
deployment, and it is confined to the one visitor that runs them (`BuildCompatibleExtensionVisitor`), made as the
compilation starts it, read as its rounds and the compilation finish, and read by no other visitor. That visitor
stays isolating for what it writes of each class it visits, and, where the compilation has extensions, declares that
it aggregates the compilation in `finishCompilation` (`aggregatesCompilation()`), which makes the processor
aggregating for Gradle under javac (see above). Without extensions it keeps nothing of what the following describe,
but the round count, which it keeps up in every compilation, and an empty `DiscoveredClasses` made as it starts:

- `DiscoveredClasses`: what the discovery phase said - the classes `ScannedClasses.add` named, the annotations
  `MetaAnnotations` made qualifiers, interceptor bindings or stereotypes, what it marked on their members, the
  contexts it registered - which section 2.10.2 has said before any class is processed and which is applied by name
  as each named class comes past; and the classes the compiler visited, by name, which the registration phase of
  section 2.10.3 is told about as their round finishes, and of which the ones of the compilation are the origins
  of what is written for the deployment as a whole (the import of the scanned classes, the record of the registered
  qualifiers, the definitions of the contexts and of the synthetic components). A flag says whether
  a round that visited a class of the compilation finished, after which the import of the scanned classes is
  written under javac, once.
- `CurrentElement`'s count of the rounds of the compilation that finished, which the visitor keeps up as each round
  and the compilation finish and the language model reads to tell an element handed out in an earlier round: kept
  with the compilation, on the attributes of its `VisitorContext`, and read by nothing else.
- `SynthesisPhase`: the synthetic beans and observers the synthesis phase of section 2.10.5 described, made and
  consumed as the compilation finishes, after every bean is registered, followed by the registration of what it described and
  the validation of section 2.10.6, which are told about the deployment as a whole.
- The extensions themselves, one instance of each for the compilation, which may keep what one of their phases
  saw for a later one, as the specification allows and the kit's extensions do.
- The specification's `BuildServicesResolver`, a static entry point of its API the visitor sets as a compilation
  with extensions starts and whose services it releases in place as the compilation finishes, so that no
  compilation outlives itself there and services another compilation set meanwhile are not replaced. The
  extensions themselves are found as the compilation starts the visitor: the ones the service loader finds on
  the processor path, and the ones the compiler options name (`-Amicronaut.cdi.extensions=a.B,c.D`, which
  `-Amicronaut.cdi.extensions.only=true` makes all of them), which is how a harness that compiles a deployment at
  a time hands each compilation the extensions of its deployment, and nothing else.

The alternative is to run the registration, synthesis and validation phases as the container starts, from the
extension classes the compilation recorded, as the portable extensions are already run (`A portable extension is
run over what was compiled`). The visitor would then keep what the discovery phase said and nothing about the
classes. It costs: the extensions and an implementation of the language model over compiled metadata on the
runtime class path, where the processor's model reads the compiler's elements; the registration and validation
methods run at every start rather than once per build, over every bean; a synthetic bean or observer becomes a
runtime definition (`RuntimeBeanDefinition`) rather than a compiled one; an `InvokerFactory` would have to find the
methods it invokes executable already, which is decided as the class compiles; and a problem an extension reports
fails the start of the application rather than its compilation. Discovery and enhancement stay at compile time
either way: what they say changes the metadata the definitions are compiled with.

The decision is to keep every phase at compile time, as two independent reviews of this module recommended. An
extension is stateful across its phases, as the specification allows: the kit's `PriorityExtension` records in a
field of its own what its discovery, enhancement and registration methods did, and its validation methods check
that record, so the phases cannot be split between the build and the start of the application without the state
the extension kept in between. And the invoker an extension asks for
(`ElementInvokerFactory`) marks the method it invokes `@Executable` as the class compiles, which is what has
Micronaut generate the method's execution handle: a start of the application cannot do that, and could invoke the
method only reflectively.

### A portable extension is run over what was compiled

*Sections 23, 24.2 and 25.1.* A portable extension - a class that implements `Extension` and observes the
container lifecycle events - belongs to CDI Full; the extensions of CDI Lite are the build compatible ones of
section 12, which run while the application compiles. `SeContainerInitializer.addExtensions`, and the
service loader of `jakarta.enterprise.inject.spi.Extension` through the class loader the initializer was given,
are nevertheless answered for the SE bootstrap, by the optional `micronaut-cdi-reflection` module: a subset of
the lifecycle that a container of beans compiled ahead of time can answer. It is offered beyond Lite; CDI Full
is not claimed. Without the module a bootstrap that was handed an extension fails with an
`UnsupportedOperationException` that names it, and the service loader is not consulted. A context started as a
Micronaut `ApplicationContext` rather than through the SE bootstrap runs no portable extension.

The beans exist before the container starts, so the events describe them rather than discover them. They are
fired before `@Initialized(ApplicationScoped.class)` and `Startup`, in the order of section 24.2:
`BeforeBeanDiscovery`; `ProcessAnnotatedType` for each bean class and each interceptor class of the application;
`AfterTypeDiscovery`; for each bean `ProcessInjectionTarget` (a managed bean), `ProcessBeanAttributes` and
`ProcessBean` - a `ProcessManagedBean` for a managed bean - which read the class with what the observers of
`ProcessAnnotatedType` added; `AfterBeanDiscovery`; and `AfterDeploymentValidation`. The observers of an event are
notified in the order of the `@Priority` of their event parameter, and an observer may take the `BeanManager` beside
the event; an extension that observes a lifecycle event with `@ObservesAsync` is a definition error. An extension is
a bean: one instance, with the default qualifier, which `BeanManager.getExtension` returns.

What an extension can do:

- `BeforeBeanDiscovery.addQualifier(Class)` makes an annotation a qualifier for that container, which qualifies the
  beans of the classes written with it; an injection point written with it is not qualified by it, its qualifiers
  being read from what was compiled;
- `ProcessAnnotatedType.configureAnnotatedType().add(qualifier)` adds a qualifier to a bean class. It is seen
  where this container compares qualifiers - an injection point of a bean of the specification, `Instance`, the
  SE container and `BeanContainer` lookups, `Bean.getQualifiers()` - and takes the default qualifier away as a
  written one does; an added `Named` names the bean for `Bean.getName()` and a lookup by name. It is not seen by an
  injection point of a bean of Micronaut's own, which Micronaut resolves from the compiled metadata of the
  definitions;
- `AfterTypeDiscovery.getAlternatives()` lists the classes of the selected alternatives, and cannot change them;
- `AfterBeanDiscovery.addContext` adds a context, which for `@RequestScoped` or `@ApplicationScoped` takes the
  place of the container's own (a context a build compatible extension registers for the request scope stands beside
  the container's own instead, CDI 5.0 section 6.4); `addObserverMethod(ObserverMethod)` adds an observer method; and
  `getAnnotatedType`/`getAnnotatedTypes` describe a discovered class, whose id is its name, with the qualifiers the extensions added, and nothing for another class or id. A context added for a normal scope the application
  declares with `@NormalScope` serves the beans of that scope - a class declaring it, inheriting it or carrying it
  with a stereotype, and a producer declaring it: an instance is created into the context and found in it again,
  an inactive one throws `ContextNotActiveException` rather than being stepped around, and what it destroys is
  destroyed with its dependents (`PortableCustomNormalScopeTest`; the order of the scopes is described under
  "A normal scope of the application's own");
- `addDefinitionError` on any event that has it, and an exception an observer throws, fail the bootstrap with a
  `DefinitionException`; `AfterDeploymentValidation.addDeploymentProblem` fails it with a `DeploymentException`.

What would change a bean that was compiled is refused with an `UnsupportedOperationException` that says so,
rather than ignored: `BeforeBeanDiscovery.addQualifier(AnnotatedType)`, `addScope`, `addStereotype`,
`addInterceptorBinding`, `addAnnotatedType`, `configureQualifier` and `configureInterceptorBinding`;
`ProcessAnnotatedType.veto` and `setAnnotatedType`; on the type configurator, `add` of an annotation that is not
a qualifier, `remove`, `methods`, `fields` and `constructors`; `AfterTypeDiscovery.getInterceptors`,
`getDecorators` and `addAnnotatedType`; `ProcessInjectionTarget.getInjectionTarget` and `setInjectionTarget`;
`ProcessBeanAttributes.veto`, `setBeanAttributes`, `configureBeanAttributes` and `ignoreFinalMethods`;
`ProcessManagedBean.createInvoker`; `AfterBeanDiscovery.addBean` and the configurator form of
`addObserverMethod`; and an observer of `ProcessAnnotatedType` restricted with `@WithAnnotations`, which would
otherwise be notified of every class (`@WithAnnotations` on any other event parameter is a definition error, as
section 11.5.6 says). A build compatible extension does each of those while the application compiles - the
restriction by annotations with `@Enhancement(withAnnotations = ...)`. A configurator an event handed out is only
to be used while the event is notified, and is refused afterwards like the event itself.

Not fired: `ProcessInjectionPoint`, `ProcessProducer`, `ProcessObserverMethod`, `ProcessProducerMethod`,
`ProcessProducerField`, `ProcessSyntheticBean`, `ProcessSyntheticAnnotatedType` and `BeforeShutdown`; a produced
bean is described by `ProcessBeanAttributes` and a plain `ProcessBean` of the type it produces, and
`getAnnotated()` of a producer method is not described. An extension with an observer of any other event - an
event of the application among them - is refused as the bootstrap starts, rather than left waiting for it. The
beans Micronaut and this container bring of their own are not described: the beans of classes compiled without the
processor of this module, which records on every class it visits what its members use (`CdiAnnotationTypes`),
whatever their package (`ExtensionComponents.isInfrastructure`), the SE bootstrap selecting the beans of an archive
by the same rule. A
bean the container knows by its class alone, with no definition, is the container's where its class is under
`io.micronaut` or `jakarta`.

### A normal scope of the application's own

A normal scope an application declares with `@NormalScope` has no context the container provides, and the context
that serves it is registered by an extension: by a build compatible one with `MetaAnnotations.addContext` while the
beans compile, or by a portable one with `AfterBeanDiscovery.addContext` only as an SE container starts. A bean of
such a scope - a class declaring it, inheriting it or carrying it with a stereotype, and a producer declaring it - is
therefore compiled with two Micronaut scopes, in this order: the scope's own annotation first, proxied, and the
application scope (`CdiApplicationScope`) behind it (`CdiScopes`, `CdiScopeVisitor`, `ProducerVisitor`). The scope's
own annotation is what Micronaut reports as the scope of the definition (`getScopeName()`), and what it tries first.

Micronaut resolves an instance of the bean through the scope a custom scope is registered for, trying them in the
order the metadata names them and remembering a scope it found none for until a custom scope is registered at
runtime. Where a context of the scope is registered, whether by a build compatible or a portable extension, its
custom scope (`ExtensionCustomScope`) holds the bean, and a context that is registered but inactive throws
`ContextNotActiveException` - it is never stepped around to the application scope. Where no context of the scope is
registered at all, the application scope holds the bean, one instance for as long as the container runs, which is
the widest reading of a scope nothing else manages. The container reports the scope the author wrote, recorded as
`CdiScope` (`PortableCustomNormalScopeTest`, `CustomNormalScopeUnderGroovyTest`, `CustomNormalScopeUnderKspTest`).

A class or a producer in a pseudo-scope is not proxied for a normal scope it does not have: a class that declares
`@Dependent` or `@Singleton` and inherits a normal scope from a superclass, and a class or a producer that declares
one beside a stereotype carrying a normal scope, are written with neither the scopes that normal scope was read into
nor the client proxy and the advice they carry, and the rules of a normal scope - no public field, a proxyable class
- are not theirs. A scope written on a producer wins over one a stereotype it declares carries, whichever of the two
is normal. Interceptor advice of another origin is kept (`PortableCustomNormalScopeTest`,
`DependentSubclassOfNormalScopeTest`).

An instance the application scope holds in place of the context of the scope is destroyed there:
`Instance.destroy` of a bean of the scope destroys the instance where nothing is registered for the scope, and the
next call through the client proxy creates one again, and a conditional observer (`Reception.IF_EXISTS`) of a bean of
the scope is notified where the application scope holds an instance of it (`PortableCustomNormalScopeTest`).

A synthetic bean a build compatible extension adds in such a scope is registered with the same two scopes in the
same order - the scope's own annotation, and the application scope behind it - so that it is held by the context
of the scope where one is registered and by the application scope where none is, one instance for every lookup
(`SyntheticCustomNormalScopeTest`). It has no client proxy (see "Known limitations a review has named").

A producer field of a bean of the scope is read off the client proxy rather than off the instance the scope holds,
as for any normal scope (see "Open points in Micronaut Core").

The two built-in normal scopes are not read this way: `@ApplicationScoped` and `@RequestScoped` are held by this
module's own scopes, which name no other behind them.

### The bean manager answers what CDI Lite can

*Section 11.1.* The programmatic access CDI Lite describes is the `BeanContainer`. The `BeanManager` of CDI Full
extends it, and is implemented here as far as Lite reaches: looking a bean up, resolving an injectable reference
(a dependent bean is created for the point it is asked for), validating an injection point a program hands over
(it is resolved, and an unsatisfied or ambiguous one is reported; nothing is created),
comparing two qualifiers or two interceptor bindings by the members that bind, and reading the definition of a
stereotype or an interceptor binding, which is answered by `micronaut-cdi-reflection`. It is a bean, so a program
can inject it.

`BeanContainer.resolveInterceptors` (section 11.1.9) resolves the interceptor classes the Jakarta Interceptors
processor compiled: an interceptor is enabled by the priority it declares, bound when every binding it declares
is among the given ones, and the resolved list is ordered lowest priority first. The selection is the one Jakarta Interceptors makes for a
chain, asked of it (`InterceptorBindings.boundInterceptors`): its own comparison of the bindings its processor
recorded for the interceptor class with the values of the ones given, the enablement and the order of the chain
included, so what the manager reports bound is what runs; the manager keeps the ones that interpose on the kind of
interception asked about. The interception of a bean still happens where it was compiled; what the manager adds
is the description of it the specification asks for, including invoking an interceptor directly through
`Interceptor.intercept`.

The interceptors that run are the ones the manager reports. Section 8 has CDI Lite enable and order
interceptors with `@Priority`, the way section 5.2.1 of Jakarta Interceptors enables an interceptor bound by an
interceptor binding. The Jakarta Interceptors implementation on its own enables every interceptor class, with or
without a priority; the container provides the enablement of CDI to it (`CdiInterceptorEnablement`), so an
interceptor bound by an interceptor binding that declares no priority is left out of the chains as well as out of
`resolveInterceptors`. The SE bootstrap's `SeContainerInitializer.enableInterceptors` (section 25.1) adds the
interceptor classes it names to the enabled ones without a priority. An interceptor class a bean names with
`@Interceptors` is enabled by that annotation (Jakarta Interceptors section 5.1); section 19 requires that form of
association of CDI Full only, and it works here all the same.

`Bean.create()` creates a new contextual instance each time it is called (section 6.1); the instance a scope
holds is what its context hands out and what a contextual reference resolves to. Normal-scoped and singleton
instances are created with Core's `BeanContext.createBeanRegistration`, bypassing their scope while retaining
the complete dependent tree. Their creational context closes that registration, so dependent objects are
released exactly once and the shared scoped instance remains alive.

Disposer invocations acquire their temporary dependencies through `BeanPreDestroyEvent.withDependencies`.
Core permits these lookups during the destruction callback, including shutdown, and releases every owned
dependent afterwards while preserving the primary invocation failure. Shared scoped beans keep their scope.

A dependent instance obtained through the `Instance` of `BeanContainer.createInstance()` or of `CDI.current()` is
released by whoever obtained it, with `Instance.destroy()` (section 11.1.13). The SE container is a lookup of its
own, and destroys the dependent instances obtained through it that are left as it closes: after `Shutdown` and the
`@BeforeDestroyed` of the application context, which section 9.6.2 has observed as the container is about to shut
down, and before the application context is destroyed.

An instance has one owner. `Context.get` for a bean of the container hands out the instance its scope holds and
keeps only the creational context it was given, to release with the scope; `AlterableContext.destroy` destroys the
instance the scope holds, a singleton's included, and the next one is created anew. A context an extension adds
for a scope is the context of that scope, and section 6.2 makes it responsible for destroying the instances it
creates: what it still holds as the container closes is left to it.

A bean reports as its injection points the parameters of its constructor - all but the ones Micronaut generates
for an intercepted bean - its injected fields and initializer parameters, and, for a producer method, the
parameters of the method (section 3.2.2).

Micronaut's `@Order` is taken for a priority where an interceptor declares no `@Priority`: it enables and orders
the interceptor. That is an extension of this implementation, not something either specification defines.

What belongs to CDI Full says so rather than answering: decorators, passivation, and building a bean out of an
annotated type. A subset of the portable extensions of CDI Full is offered beyond Lite, described under
[A portable extension is run over what was compiled](#a-portable-extension-is-run-over-what-was-compiled). The expression language is the one named exception, provided beyond
Lite by the optional `micronaut-cdi-el` module over `micronaut-jakarta-el`: with it on the classpath,
`getELResolver` answers with a resolver in which a name at the base of an expression is the bean of that name —
a name written as a list of identifiers separated by periods included —
and `wrapExpressionFactory` wraps a factory so that what it creates evaluates with the container's beans in
reach, a dependent bean being created once for an evaluation and destroyed as it completes; without it, both
say the module is missing. The manager is implemented because a program
written against the specification reaches for it — the kit's own tests do — not because CDI Full is claimed.

### A producer compiles wherever it is declared

*Section 3.2 / annotated discovery.* Under Lite's annotated discovery a class with no bean defining
annotation is not a bean, and a producer it declares is inert. Here the producer is compiled regardless,
because bean-archive membership is a per-deployment question a global compilation cannot answer — the SE
bootstrap's {@code addBeanClasses} makes exactly such a class a bean by fiat. A producer in a class no
deployment ever admits is the difference visible to code that counts beans.

### The priority of an alternative producer field is read from its declaring class

*Section 2.7.1.* A producer of an alternative bean class that declares a priority is selected by that priority.
Micronaut composes a method's annotation metadata with its declaring class's and a field's without it; the processor
reads the declaring class's priority explicitly for a producer field (`ProducerVisitor.selectIfAlternative`). This is
the adapter applying the specification's rule with Micronaut's existing API, not a gap in Micronaut Core: changing how
all field metadata composes would be broader than the rule needs.

### An alternative interceptor runs by the priority it declares

*Section 2.7 / Jakarta Interceptors 5.2.1.* The processor writes the priority of a selected alternative into
Micronaut's `@Order`, negated (`Alternatives.select`), and does so for an interceptor class that is also an
alternative, which the specification calls non-portable. The interceptor chain of Jakarta Interceptors orders by the
declared `@Priority` first and falls back to `@Order` only where none is declared, so such an interceptor keeps its
place among the others (`AlternativeInterceptorOrderTest`).

### Two findings of a reading of ArC's test suite, reported as the class compiles

Both are reported by the compiler rather than at runtime, so neither has a test that runs. A disposer method is
bound to a producer by the rules of typesafe resolution (section 3.4.3), and the qualifiers are compared here for
equality and one occurrence at a time: a producer and a disposer qualified with the same repeatable qualifier
written twice do not match, and every such disposer matches every such producer, so the class is refused with
both "more than one disposer" and "no producer". And an interceptor binding declared on a class reaches the
producer methods of that class, so what a producer of an intercepted class produces is proxied as though it were
intercepted — which a primitive cannot be, and the class is refused.

### A prioritized alternative producer of an unselected alternative class is not enabled

*Sections 2.7.1 and 5.1.2.* A producer method or field is enabled only where the bean declaring it is enabled, and an
alternative class that is neither selected nor given a priority is not. Its producer stays disabled here even where
the producer is an alternative with a `@Priority` of its own, while Weld enables such a producer and resolves to it
(`DisabledAlternativeProducersTest.aPrioritizedAlternativeProducerOfAnUnselectedAlternativeClassProducesNothing`).
Give the declaring class the priority, or declare the producer on a class that is not an alternative.

### An asynchronous event is notified on Micronaut's executor of blocking work

*CDI 4.1 section 2.8.5.* The specification leaves the executor of `fireAsync` without `NotificationOptions` to the
container. Here it is Micronaut's executor of blocking work (`TaskExecutors.BLOCKING`), read as the first event
is fired asynchronously, since an observer may block as any other code does; a context that has no such executor
notifies on the common pool. An executor the firing names is used as it is.

### The dependent instances created for one use go with it, the last created first

*CDI 4.1 sections 2.8.4, 5.1.1 and 10.4.* A dependent instance an `Instance` creates belongs to the bean the
lookup was injected into and goes with it; one created for a notification of an observer method - the dependent
observer bean, a dependent parameter - goes as the notification completes; one created through a
`CreationalContext` goes as it is released; one a synthetic bean's creation function looks up goes with the bean
it created, and one its disposal function looks up as the disposal returns. Micronaut owns them, through the
resolver of the bean and through dependency groups (`OwnedDependents`), and destroys each set in the reverse of the
order it was created in, every one of them attempted where one fails. `Instance.destroy` finds the registration
Micronaut holds for the instance by its identity (`BeanDependencyResolver.findRegistration`, since Micronaut Core
5.3, #14079) and destroys it there; a handle keeps the registration it created, which a null product of a dependent
producer cannot be found again by. As the context stops Micronaut opens groups and resolves through them and
through the resolver of a bean, on any thread, for as long as it runs the callbacks of its shutdown - the observers
of `Shutdown`, `@BeforeDestroyed` and `@Destroyed` of the application context, the `@PreDestroy` methods of its beans
and work they wait for on an executor - and destroys what they create before it completes (since Micronaut Core
5.3, #13849; `ShutdownDependenciesTest`). Micronaut resolves for a bean being destroyed on behalf of its own
destruction callbacks until they return, on the destroying thread or on one they hand work to (since Micronaut Core
5.3, #14194), so a lookup injected into the bean that its `@PreDestroy` uses from another thread creates through the
bean's resolver and what it creates is destroyed with the bean (`ShutdownLookupOffThreadTest`, `OwnerlessLookupTest`).
A lookup that escaped the bean it was injected into and is used after that bean was destroyed, which Micronaut no
longer resolves for through the bean, creates through a dependency group of the lookup's own; with no owner left to
close it, the container closes that group as it stops
(`CdiBeanContainer.closeAtShutdown`, `OwnerlessLookupTest`). Such an instance therefore lives until the container
stops, not until the bean it escaped was destroyed, unless the program destroys it with `Instance.destroy` or closes
the lookup.

### The request of an asynchronous notification or a `@PostConstruct` is not announced

*CDI 4.1 sections 6.7.1 and 2.8.5.3.* The specification has `@Initialized(RequestScoped.class)` fired
synchronously immediately after the request context is initialized, and `@BeforeDestroyed` and `@Destroyed` as it
ends, with no exception for the request context the container activates on its own. Here those events are fired for
a request the application begins - through `RequestContextController`, `@ActivateRequestContext`, or the
`RequestScope` forms that run work as one request - and not for the request the container gives the notification of
an asynchronous observer method, one around each invocation, nor for the one it gives a `@PostConstruct` callback on
a thread that has none. Announcing those would notify every observer of `Object` - which observes events of any
qualifier - at every asynchronous notification and at the creation of beans outside a request, an observer the
application wrote for events it fires itself (`EventTest.anEventFiredAsynchronouslyNotifiesOnlyTheAsynchronousObservers`).
The request is
active, new for each invocation, and destroyed as the invocation ends, as the specification has it.

### Known limitations a review has named

Three findings of an internal review are documented rather than coded around. A dependent bean reached from an
EL expression through the bare resolver of `getELResolver` is created but not destroyed when the evaluation
completes — the EL contract offers the resolver no end-of-evaluation moment to hook; EL is provided beyond
Lite, and a program that needs the destruction can look the bean up and destroy it itself. The expressions of a
factory wrapped with `wrapExpressionFactory` do have that moment, each call of one being an evaluation, and
there the dependent bean is shared by every appearance of its name and destroyed as the call returns. Ending a request begun with
`RequestContextController.activate()` from a different thread than began it silently does nothing — the
activation, which travels with the propagated context, is ended only by the thread that began it, which is the
one that brought it into scope, as the specification's enter-and-exit shape assumes
(`RequestContextTest.anActivationReachesTheThreadsItsContextIsCarriedToAndNoOther`); the `run`/`supply`/`call`
forms are safe across threads. And a creation that waits for another thread can, in principle, deadlock
when that thread needs to create the same bean — a bean is created under a lock of its own, one for every context
of its scope, which is also what guarantees one instance per context. A creation that waits for another thread
creating a different bean, of the same scope or another, goes ahead (`CrossThreadCreationTest`).

A request still open as the container closes - left active by `activate()` on any thread, suspended, or the request
of work that has not returned - is destroyed by the container, once, as it begins to stop: after `Shutdown` and
before `@BeforeDestroyed(ApplicationScoped.class)`, so the observers, and the application scoped beans and
singletons its beans use as they are destroyed, are still the instances they were (`RequestOpenAtShutdownTest`).
It is told `@BeforeDestroyed(RequestScoped.class)`, its beans are destroyed while it is active, and it is told
`@Destroyed(RequestScoped.class)`, as its own end would have told it, where its observers were told, or are being
told, it was initialized (`RequestDestructionTest`). A request begun after that, by a shutdown callback or a bean as
it is destroyed, is destroyed the same way as Micronaut stops the request scope. Whichever of the container and the request's own end claims it first destroys it: an
end that has begun telling its observers is left to finish, even past the close: one that began telling them before
the container began to stop tells them the request was destroyed as well (`RequestEndingAtShutdownTest`), and a
context that has stopped is told nothing more. An observer of a request's beginning is asked whether it is still to
be told once its parameters are created as well as before: one whose parameter was still being created as the
container destroyed the request is not told the request began after it was told it was destroyed
(`RequestInitializingAtShutdownTest`). A thread whose activated request the container destroyed takes the activation out of its
propagated context as it deactivates, and is then told the context is not active; where something was propagated
on the thread after it - a request begun since in another container, say - the activation is left in place, since
ending it would take out what came after it too (`ControllerAfterShutdownTest`).

The container takes itself down from the shutdown event Micronaut publishes before it destroys any bean. Micronaut
stops publishing that event at the first listener that throws, so where a listener of the shutdown ordered before the
container's throws, the container goes down as Micronaut is about to destroy the first bean of the stopping context
instead (`ContainerStopGuard`, a listener of the destruction of beans, which Micronaut destroys after the beans it
listens to): `Shutdown`, the requests still open and the application context are each still announced and destroyed,
while every singleton is still there, whatever order Micronaut destroys the singletons in (`ShutdownFallbackTest`).

A `Typed` that names an array type on a producer of that array narrows nothing Micronaut is told: Micronaut cannot name
an array type among the types a bean is resolvable by, and a producer of an array has exactly the array type and
`Object` as bean types (section 3.2.1), which is what the container reads from the `Typed` (`TypedArrayProducerTest`).
A synthetic bean of an array type is refused as its extension describes it: Micronaut registers a bean for a class, and
an array class is none it can register. Closing that would take Micronaut Core registering a bean definition whose
type is an array (`VisitorContext.registerBean` for an array `ClassElement`).

A dependent bean bound to an interceptor, or with an interceptor binding at any of its methods even if no interceptor
is bound to it, cannot declare a producer of a bean of a normal scope: creating the product fails; see "Open points in Micronaut Core". Declare the producer on a bean that is not intercepted, or produce in the
dependent pseudo-scope.

A bean of a normal scope that injects the product of its own producer method fails to be created, since Micronaut has
no way to reach the instance under construction from the producer; see "Open points in Micronaut Core". Inject an
`Instance` of the product, or move the producer to another bean.

A bean in a normal scope that declares a producer has its contextual instance destroyed after each product is
created, whether the product is of another scope or of the declaring bean's own, because of how Micronaut Core
destroys the factory it recorded; see "Open points in Micronaut Core". Declare such a producer on a `@Dependent` bean
until it is fixed there.

A synthetic bean in a normal scope has no client proxy. It is registered as the container starts as a Micronaut
`RuntimeBeanDefinition` routed to the context of its scope, so a lookup within the scope's active context finds
the context's instance and the context destroys it; but Micronaut generates a scoped proxy only for a definition
it compiled, and nothing is generated for a synthetic bean beyond the definitions of the classes its extension
named. A reference to it injected into a bean of a wider scope is therefore the instance the scope's context held at
injection, which a later request still sees, rather than a proxy that follows the active context
(`NormalScopedSyntheticBeanTest`, disabled). Injecting a normal scoped synthetic bean into a bean of a wider scope
is unsupported; look the bean up through `Instance` where it is used instead. For the same reason the kit's
`EagerSyntheticBeanTest#testUnqualified` and `#testQualified`, which assert that a reference to a lazy application
scoped synthetic bean does not create its instance, are left out by name; the eager synthetic beans of those tests
are created by `Startup` all the same, which the rest of the class asserts.
Closing this needs a proxy class per normal scoped synthetic bean - Micronaut's compiled scoped proxy of the
implementation class, written by the processor beside the creator's definition - which the rule that the
processor generates no class beyond Micronaut's own definitions and records currently rules out (the one exception is
the import of the scanned classes javac needs, `ScannedClassesImport`, described under "Compile-time aggregation");
see "Open points in Micronaut Core".

## The technology compatibility kit

The `micronaut-cdi-tck` module resolves `jakarta.cdi:jakarta.cdi-tck-core-impl:5.0.0` - the final kit of CDI 5.0,
under the `jakarta.cdi` group the kit moved to without a relocation - from Maven Central at build time,
unpacks the CDI Lite scenarios — the beans, producers and qualifiers the specification's own authors wrote —
and compiles them with this module's annotation processor. Nothing is vendored and nothing is modified.

The kit's own unmodified test classes run here, through a purpose-built Arquillian container adapter
(`io.micronaut.cdi.tck.arquillian`). Each test's deployment archive becomes one `ApplicationContext` narrowed to
the archive's classes; a deployment the kit expects to be rejected is compiled per-deployment with the module's
processor, and what the compiler refuses is reported to Arquillian as the `DefinitionException` or
`DeploymentException` the test asserts — deployment here *is* compilation. What the container validates as it
starts is reported the same way, from the cause chain of the failure to start. The adapter validates no bean
itself, but decides two things of its own. It classifies failures (`DeploymentCompiler`,
`MicronautDeployableContainer.deploymentProblemIn`): a compile error a processor reported is a `DefinitionException`,
or a `DeploymentException` where the diagnostic names a bean that cannot be proxied, a final method under a class
level interceptor binding, or a deployment problem an extension reported; a failure to start is a deployment problem
only where a jakarta `DefinitionException` or `DeploymentException` is in its cause chain, and no Micronaut exception
is read as one, as the kit needs none; a compilation that javac alone rejects or in which a visitor of the processor
crashed with nothing reported beside it, and any other failure to start, fail the test rather than pass one that
expects a rejected deployment. And it decides which classes of an archive are beans: each deployment is narrowed to
its archive's classes, and an archive that carries an extension and no `beans.xml` keeps only the classes its
extensions scanned (see "beans.xml and bean archives"). An SE test the kit runs without Arquillian bootstraps over the class path its own `Deployment` declares,
as it would in the JVM the kit launches for it. An archive carrying a build
compatible extension is likewise compiled per deployment, with that archive's extensions alone, and so is an
archive carrying the service entries of async handlers (CDI 5.0), which the compilation is handed through
`micronaut.cdi.asyncHandlers` and the deployment's class loader serves to the container. A class of one such
deployment that an earlier deployment already defined beside its scenario class, with other bytes - the definition
that records an extension's synthetic beans - is served fresh, together with the classes nested in it.

Three SE bootstrap tests are left out by name, two resting on what belongs to CDI Full and is refused rather
than pretended here, and one on CDI 5.0's `addBuildCompatibleExtensions` (see the difference above):
`BootstrapSEContainerTest`'s `testAddBuildCompatibleExtension`; `BootstrapSEContainerTest`'s `testAddDecorator`
(decorators), and
`TrimmedBeanArchiveSETest`, whose portable extension would now run but whose archive is a trimmed bean archive
(section 24.4.3) with a producer that takes an `InterceptionFactory`, both of CDI Full. `DiscoveredAndRegisteredBceTest`,
new in CDI 5.0, runs over its archive compiled with the extension it registers. The four that hand the bootstrap a portable extension -
`testAddExtensionAsExtensionInstance`, `testAddExtensionAsClass`, `CustomClassLoaderSETest` and
`CustomRequestContextSETest` - run, on the subset of portable extensions offered beyond Lite. The kit's
deployments share one class path here, so the extensions its SE archives declare as service providers are
listed in one service file of the module, and a bootstrap admits the ones whose class is in its deployment.

The Jakarta Interceptors kit runs here against this container. Micronaut Jakarta Interceptors runs the same kit
in its own build against a stand-in for CDI of four classes (its `cdi-tck-support`), which repeats this module's
mappers of the dependent, request and application scopes and its reading of producers: that build cannot use
this module's processor, which depends on it, so the two are kept in step by hand.

The `tckSuite` task runs the suite of `tck-suite.xml`: the kit's CDI Lite `tests/**` packages — the SE bootstrap,
the invokers and the CDI 5.0 reserves, eager and auto-closeable beans, asynchronous invokers and synthetic bean
injection points included — together with the Jakarta Interceptors kit (`interceptors/tests/**`). The kit has 982
test methods outside `tests/full` (816 in 4.1.0), and 972 of them run, all passing, as part of `check`. The
ten that do not are three methods the kit itself tags `cdi-full` inside Lite packages, which the exclusion of
that group drops, all three about passivation -
`event.implicit.ImplicitEventTest#testImplicitEventIsPassivationCapable`,
`lookup.clientProxy.ClientProxyTest#testSimpleBeanClientProxyIsSerializable` and
`lookup.dynamic.builtin.BuiltinInstanceTest#testInstanceIsPassivationCapable` - the three SE tests above, and four
left out by name for the differences recorded above, each with its reason in `tck-suite.xml` as well:

| Test | Reason |
| --- | --- |
| `implementation.simple.lifecycle.SimpleBeanLifecycleTest#testDependentsDestroyedAfterPreDestroyAndAutoClose` | An auto-closeable class bean is closed after its dependents (no Core hook between `PreDestroy` and the release of dependents) |
| `interceptors.invocation.InterceptorInvocationTest#testCloseIsNotInterceptedDuringDestruction` | `close()` of an intercepted bean cannot be called past its interceptors |
| `eager.synthetic.bean.EagerSyntheticBeanTest#testUnqualified`, `#testQualified` | A synthetic bean of a normal scope has no client proxy (known limitation) |

The kit's broken deployments of CDI 5.0 whose packages are not named for it - the async handlers that
`invokers/lookup/dependent/async/**/invalid` registers, and the sealed classes of
`lookup/clientProxy/unproxyable/sealed`, one of which cannot be intercepted - are compiled per deployment
(`brokenScenarios` in `cdi-tck/build.gradle`). A handful of ported assertions and
`ScenarioSweepTckTest` — which reads every scenario bean through one container at once — remain as local
regression tests beside the kit's own.

Beyond Lite, the suite runs a few of the classes the kit marks as CDI Full, in a `beyond-lite` block of their
own: 21 tests, all passing, which makes 993 in all. Each asserts something this implementation answers although
the kit files it under Full — the bean manager's comparison and hash code of qualifiers
(`QualifierEquivalenceTest`), an injectable reference that is unsatisfied or ambiguous
(`UnsatisfiedInjectableReferenceTest`, `AmbiguousInjectableReferenceTest`), interceptors bound with
`@Interceptors` (`MethodLevelInterceptorTest`, `InterceptorOrderTest`), the definition error of injecting the metadata of a decorator — `Decorator<X>` or
the `@Decorated` `Bean<X>` — into a bean that is not one (the four tests of
`implementation/builtin/metadata/broken/injection`), and the expression language of `micronaut-cdi-el`: names
resolved to beans (`full.lookup.el.ResolutionByNameTest`), a wrapped factory of someone else's
(`WrapExpressionFactoryTest`), and the dependent beans of an evaluation
(`full.context.dependent.DependentContextTest`). A method expression invokes a bean's method through the
executable metadata compiled for it rather than reflectively, so where `micronaut-cdi-el` is on the classpath an
application is compiled against, the processor compiles the public methods of each bean class that has a name
as executable methods; a bean without a name, and an application without the module, gets none of it. Their scenario packages are compiled by name (`beyondLiteScenarios` in
`cdi-tck/build.gradle`), and the `cdi-full` group stays excluded from every other block. CDI Full as a whole is
still not claimed.

One class of the kit that used to run in this block is left out by name: `InterceptorBindingsWithAtInterceptorsTest`.
Its package, `full/interceptors/contract/invocationContext`, holds an `@ApplicationScoped` producer method with a
parameter of CDI Full's `InterceptionFactory`, which CDI Lite has no bean for. The parameter of a producer method is
an injection point, so the deployment has an unsatisfied dependency and is refused as the container starts (section
5.2.2); the test ran only while the parameters of a producer in a normal scope went unvalidated.

The `tckSignatureTest` task checks the API dependencies resolved with `micronaut-cdi-reflection` against the
official CDI 5.0.0 baseline (`jakarta.cdi-tck-core-impl-5.0.0-jdk17.sigfile`), using Jakarta SigTest 2.2 and its
Java 17 platform API view. It checks `jakarta.decorator`, `jakarta.enterprise` (including subpackages, so
`ELAwareBeanManager` of the supplemental EL API among them), and `jakarta.interceptor`. The task is part of `check`;
its report is `cdi-tck/build/reports/tckSignatureTest/signatures.txt`. Passing this API check alone does not
establish TCK conformance; the runtime and language-model tests are separate requirements.

The kit has a second part, `jakarta.cdi:jakarta.cdi-tck-lang-model:5.0.0`, about the language model of
section 12 — the `ClassInfo`, `MethodInfo`, `Type` and `AnnotationInfo` a build compatible extension reads a
class through — with one entry point, `LangModelVerifier.verify(ClassInfo)`, which asks the model everything
about the verifier's own class: its members, inherited and declared, its enum constants and annotation members,
bridge methods, repeatable and inherited annotations, the annotations on every use of a type, and the equality
of two readings of one thing. The `micronaut-cdi-tck-lang-model` module resolves its sources the same way,
compiles them with this module's processor and runs the verifier from a build compatible extension as they
compile — the runner the kit ships for the reference implementation, written the same way. The model is read
from Micronaut's AST alone, so that it is the same model in a Java, a Kotlin and a Groovy compilation, and from
the source of the class as it compiles rather than from a class file, which is what loses the type annotations
(JDK-8225377) and why other implementations skip those assertions. The model reports what Micronaut records,
read the way the specification's model reads it — a repeatable annotation Micronaut folded into its container
although it was written once is reported as itself, an annotation interface reports the retention it declares —
and a deployment narrows what an extension sees by registering a `LanguageModelAnnotationFilter`; the kit
module's filter leaves out what Micronaut's mappers write into its own packages and the non-null marker it adds
in null-marked code, since the kit asserts on the source alone. CDI 5.0 added three sections - the members of a
record, and sealed classes and interfaces with what they permit - and nineteen of the kit's twenty-one sections pass
on Micronaut Core 5.3, `AnnotatedTypes`, `RecordMembers` and `SealedInterfaces` among them: Core reports the
annotations written on each array dimension, and the annotations of a type variable's use rather than of its
declaration, in Java, Kotlin and Groovy alike. `RepeatableAnnotations` remains pending for a repetition written
beside a hand-written container, which Core folds into one container, and `SealedClasses` for an enum whose
constants declare bodies, which Core does not report as sealed or as permitting their classes (see
[Open points in Micronaut Core](#open-points-in-micronaut-core)).
Because the model is built on the AST alone, `test-suite-kotlin`
runs a build compatible extension against a Kotlin class as KSP compiles it, and `test-suite-groovy` against a
Groovy class.

## Open points in Micronaut Core

What this module works around in Micronaut Core, or accepts from it, as of Micronaut Core 5.3.
The provider hook, fresh registrations, dependency groups, destruction ownership and type-annotation fixes
are merged upstream; the remaining differences below still require adaptation or are accepted limitations.
Micronaut Core 5.3 also hands a resolution customizer the context it serves (`BeanResolutionCustomizer.forContext`),
so `CdiResolutionCustomizer` reads the type closures the processor recorded from that context rather than being
handed them as the first lifecycle event's registry is created: a parameterized lookup made before then is matched
by the rules of section 2.4.2.1 as well, and a builder that builds two contexts serves each with a customizer of its
own rather than the first one alone.

- **A static producer of a product of a normal scope on a bean of a normal scope, or on an intercepted bean, does not
  compile.** The scope of the
  product is written on the producer method, and a normal scope is a scoped proxy, an around advice, to Micronaut.
  Where the declaring class is an AOP proxy itself - a bean of a normal scope, or a dependent bean with an interceptor
  binding at its class, bound to an interceptor or not (the differential fuzzer's run 3) - Micronaut's processor visits its
  methods for advice, and `DeclaredBeanElementCreator.visitAopMethod` takes the around advice the static method
  declares for its own and refuses it ("Method defines AOP advice but is declared static",
  `StaticScopedProducerTest`, both cases disabled). A non-static producer is claimed as a factory member before that. Skipping a
  member that declares a bean - the `Bean` stereotype - in `visitAopMethod`, as `FactoryBeanElementCreator.visitMethod`
  does, would close it (CORE_PR_N8); until then, declare the producer non-static, or on a bean of a pseudo-scope that
  is not intercepted.
- **A product of a normal scope declared by an intercepted dependent bean cannot be created.** A dependent bean bound to
  an interceptor, at its class or at a method, is the subclass Micronaut generates for it; so is one with an
  interceptor binding no interceptor is bound to, even at a method that has nothing to do with the producer, and a
  producer field fails as a producer method does (`MemberInterceptorBindingDeclaringBeanTest`, the differential
  fuzzer's run 3). Creating the contextual
  instance of a product of a normal scope it declares, the product's definition looks its factory up
  (`AbstractBeanResolutionContext.getFactoryBean`), and `DefaultBeanContext.resolveBeanRegistration` asks
  `findCustomScope` for the scope of the factory, a prototype: `findInjectionPointDeclaredScope` returns the scope the
  current segment - the product's - declares unless the definition is the factory of the segment's bean, which
  `isFactoryOf` tells by `producedBean.getDeclaringType() == definition.getBeanType()`. The bean type of the
  intercepted definition is the generated subclass, not the declaring class, so the product's application scope is
  taken for the factory's, the definition, a proxy, is swapped for its proxy target (`getProxyTargetBeanDefinition`),
  which an intercepted dependent bean does not have, and the creation fails with `NoSuchBeanException` for the
  declaring class (`InterceptedFactoryTest`, the normal scoped case disabled). A dependent product of the same bean is
  created. `isFactoryOf` comparing with `isAssignableFrom`, or with the intercepted type of an advised definition,
  would close it (CORE_PR_N6).
- **The factory of a product whose definition is intercepted is taken to be the first dependent it resolved.** A
  producer method of a class with an interceptor binding of its own, bound to an interceptor or not, has a product
  definition that is an `InterceptedBeanDefinition`, the class's bindings being in the product's metadata, and its
  `instantiate` resolves the parameters of the producer method before `doInstantiate` looks up the declaring instance
  through `BeanResolutionContext.getFactoryBean`. `AbstractBeanResolutionContext.markDependentAsFactory` then takes the
  first dependent that is no interceptor for the factory, which is the first dependent parameter: it is destroyed as
  soon as the product is created, as the factory is, while a dependent declaring instance stays a dependent of the
  product and is destroyed only with it (sections 6.4.1 and 6.4.2;
  `UnboundInterceptorBindingDeclaringBeanTest`, the two cases with a parameter disabled, and
  `MemberInterceptorBindingDeclaringBeanTest` for a binding with a member). With a declaring bean of a
  normal scope the parameter is destroyed as the product is created. Where that parameter is a bean of a normal scope,
  its client proxy is destroyed as the factory is, which removes the contextual instance from its scope; if that
  instance holds the `Instance` the product was looked up through, the lookup fails with an `IllegalStateException`
  as the product is done, its owner having been destroyed (`InterceptedProducerLookupCountTest`). `getFactoryBean`
  marking the registration its own `getBean` added - the dependents past the count before it - would close it
  (CORE_PR_N13).
- **A scoped bean under construction is not reachable from its own injection (section 5.4).** A bean of a normal scope
  that injects what its own producer method produces - a field or initializer injected with the product - has the
  producer invoked on it through its client proxy while it is being created, and Weld hands the producer the instance
  under construction. Micronaut resolves the proxy's target through the scope again, which finds no instance yet and
  begins a second creation of the bean, which fails with a `BeanInstantiationException` that names no cause
  (`SelfProducingShutdownObserverTest`, disabled). The bean is then not created at all: where it observes
  `Shutdown`, the failure aborts the notification of the observers after it, as a failing observer does, and is
  logged by the container. Core registers an instance under construction as in flight only for
  `BeanContext.inject(instance)`; doing the same for a scoped bean as its constructor returns - on the resolution
  context of its creation, consulted by `getProxyTargetBean` - would hand the producer the instance. A constructor
  injected with the product of the bean's own producer cannot be supported by any container.
- **The factory of a product is destroyed as a bean of its own once the product is created.** Once a bean produced by
  a factory method or field has been created, `DefaultBeanContext.createRegistrationInContext` destroys the factory
  registration the resolution recorded (`getAndResetDependentFactoryBean`) with `destroyBean(registration)`, that is
  as a bean that is not a dependent. Where the declaring bean is in a normal scope, the registration is that of its
  client proxy, and destroying a proxy that is not a dependent removes its target from the scope: the contextual
  instance of an `@ApplicationScoped` bean that produces a `@Dependent` bean has its `@PreDestroy` run after every
  product, a fresh one serves the next, and none is destroyed as the context ends; one that produces an
  `@ApplicationScoped` bean has it run once its product is created (`NormalScopedFactoryLifecycleTest`, both cases
  disabled). Commit 7c5014595c on Micronaut Core's `denis/uninterceptable-close` branch destroys the proxy as a
  dependent, by its description; this module has not been run against it. Destroying the recorded factory as a dependent - which leaves a
  scoped target in its scope, as the destruction of any other dependent proxy does - would close it; only a
  `@Dependent` declaring instance is to be destroyed once the call completes (CDI 4.1 section 6.4.2).
- **The bean declaring a producer is resolved by its class.** `BeanResolutionContext.getFactoryBean` looks the
  factory up with `getBean(factoryType, qualifier)`, which a bean whose `Typed` leaves its class out of its bean
  types is no candidate of. The processor widens Micronaut's `typed` of such a class to keep it resolvable; resolving
  the definition the product's factory is (the product definition knows it) would need no such widening.
- **A dependent created through a bean's `BeanDependencyResolver` does not know whose dependent it is (CDI 5.0,
  section 5.5.8).** The Jakarta Interceptors advice of a bean creates the bean's interceptor instances with
  `dependencies.getBean(...)`, and the resolution that starts has a path of its own, a null root definition and no
  attribute naming the bean that owns the resolver, so the built-in `@Intercepted Bean` cannot tell which bean an
  interceptor instance intercepts. Either a resolver that carries its owner's resolution path into the resolutions it
  starts, or one that exposes the definition it was created for (the `InterceptionTarget` of the advice) to the
  resolution context, would let `CdiBeanMetadataFactory` answer it as it answers the `@Default Bean`.
- **No destruction step between a bean's `PreDestroy` methods and the release of its dependents (CDI 5.0).**
  `DefaultBeanContext.destroyRegistration` runs the pre-destroy listeners, the bean's `PreDestroy` methods and then
  releases the dependents, with nothing to hook between the last two; `@AutoClose` asks for `close()` there. Core's
  `@Bean(preDestroy = "close")` would call it in the right place, but it takes the method off the bean's advice -
  a client's call of `close()` would no longer be intercepted - and it needs the method on the declared type, where
  `@AutoClose` asks about the class of the instance. A disposal step that calls `close()` on an instance that
  implements `AutoCloseable`, on the target rather than through its interceptors, would close both of the kit tests
  left out for it.
- **A method of an intercepted bean cannot be called past its interceptors (CDI 5.0).** An intercepted bean is the
  subclass Micronaut generates for it, and every call of an advised method goes through the chain. `close()` of an
  auto-closeable bean called as the bean is destroyed is no business method invocation, so it is not to be
  intercepted; a way to invoke the superclass's method on the generated subclass - which the generated chain does
  itself as it ends - would let the container do that.
- **An implicitly sealed enum reports no permitted subclasses (CDI 5.0 language model).** An enum whose constants
  declare bodies is sealed and permits the anonymous classes of those bodies. javac reports the `sealed` modifier of
  such an enum compiled from source but no permitted subclasses, and `JavaClassElement.isSealed()` and
  `getPermittedSubclasses()` are read from that list, so the language model kit's `SealedClasses` section stops at
  its enum (`verifySealedEnum`) and is pending. Reading `isSealed()` from the modifiers and the permitted classes of an
  enum from its constant bodies would close it.
- **Enum constants and typed arrays are not compiled into the metadata.** The metadata writer records an enum
  constant by its name (`AnnotationMetadataGenUtils`), so a synthetic component's enum parameter is turned back into
  its constant through `ConversionService` and `Enum.valueOf`, and a typed array through `Array.newInstance`.
  Emitting the constant and the array in the generated metadata would leave `Parameters` nothing to look up.
- **An observer a generic superclass declares is compiled with the superclass's variable.** The compiled argument
  of the observed parameter keeps wildcards and variables (`ArgumentExpUtils` writes `Argument.ofWildcard` and
  placeholders), but the executable method of a subclass's definition for a method its generic superclass declares
  leaves the superclass's variable unbound: `TextListener extends Listener<String>` observes `Box<T>`, not
  `Box<String>`. The processor therefore records the observed type itself (`CdiObserver.observedType`, resolved with
  `getAllTypeArguments()`), and `ObservedTypesWithoutReflectionTest` fails without it. Binding the inherited
  executable method's arguments to the subclass would leave the observed parameter's own argument enough.
- **A compilation does not say which round it is in.** KSP invalidates the elements of a round as it ends, and the
  language model looks an element of an earlier round up again; looking every element up again in its own round as
  well fails (an annotation interface's member is not found by the member query), so the processor counts the
  rounds on an attribute of the `VisitorContext` (`CurrentElement`). A round number, or an `isValid()` of an element,
  on the visitor context would remove the count.
- **The facts of an annotation type are known only from its occurrences.** Whether a type is a qualifier, an
  interceptor binding or a stereotype, its retention and its non-binding members are read from the occurrences the
  beans were compiled with (`CompiledAnnotationTypes`). The processor records on each class what its members use
  (`CdiAnnotationTypes`), so no definition is loaded to learn of a type only an injection point or an executable
  method uses; a type only a bean compiled without the processor uses that way - one of Micronaut's own beans - is
  not known, and is asked of its class by the reflection module. Registering those facts beside the defaults the
  generated metadata already registers (`AnnotationMetadataSupport.registerDefaultValues`), with a public reader,
  would make each question a lookup, cover every bean, and remove both the record and the index.
- **Whether Micronaut may write a definition of a class is decided in a private method.** The processor reads the
  members of a class for its qualifier and binding types only where Micronaut may write a definition of it
  (`AnnotationTypesVisitor.mayHaveADefinition`), and restates for that the decision of
  `BeanDefinitionCreatorFactory.produceInternal` - of which only `isDeclaredBeanInMetadata` is public - including a
  copy of its private `containsInjectPoint`. The copy accepts a superset today, so nothing is missed; a way of
  becoming a bean Core adds later would leave the record of such a class empty, and a qualifier or binding type only
  its members use unknown, with no error. A public `BeanDefinitionCreatorFactory.mayProduce(ClassElement)`, being
  proposed to Core, would replace the copy.
- **An `@Any` singleton reached with no qualifier through its definition is another instance.** A point of a bean of
  the specification left to Micronaut's rules is created through the definition Micronaut found
  (`CdiBeanContainer.resolveSelected`); with no qualifier on the point that is `getBean(definition, type)`, which
  `DefaultBeanContext.getBeanRegistration` resolves under the definition's declared qualifier, `@Any`, and holds the
  singleton under a delegate qualified by it, while a lookup by type alone (`getBean(Engine.class)`) holds it under
  the plain definition. A Micronaut factory `@Any @Singleton Engine engine(Qualifier<Engine>)` then makes two
  engines, the CDI point's handed `@Any` and Micronaut's handed none. No clean adapter fix exists: a lookup by type
  would let a bean of the specification the point rejected back in, and a lookup by `NonCdiBeanQualifier` keys the
  singleton by that qualifier. The core change being made (micronaut-core #14500, open) resolves a definition
  declared `@Any` for the qualifier given, `null` included, in `getBeanRegistration` and `resolveBeanRegistration`, so that a definition asked for with
  no qualifier is what a lookup by type alone is; `MicronautAnyFactoryTest.anUnqualifiedPointSharesTheInstanceOfAnUnqualifiedLookup`
  is disabled until it lands.
- **`VisitorContext.registerBean` refuses a class the compilation writes a definition for itself.** Under javac a
  class a build compatible extension scanned is imported by a generated `ScannedClassesImport` source, so that a
  later round makes a bean of it; KSP and Groovy register it with `registerBean`. Tolerating a class the same
  compilation already writes a definition for would let javac take the same path and remove the generated class.
- **An empty-string default is left out of the written metadata.** `EmptyDefaultsRemapper` puts it back for the
  qualifier and binding types, which compare members at their defaults. Recording the empty defaults of a type that
  is a qualifier or an interceptor binding would remove it.
- **The rule of which declared method overrides which is package-private.** `io.micronaut.reflection.MethodHierarchy`
  has it; the portable extension runtime walks a class's methods and their overrides itself to find observer methods
  of an extension. A public "declared methods, overridden ones removed" helper in `ReflectionExecutables` would
  replace that walk.
- **KSP reads no resource of the class path.** `VisitorContext.getClasspathResources` is empty under KSP, so an async
  handler registered on the class path of a Kotlin compilation is not found; the processor warns a compilation with
  extensions of it. An implementation for KSP would close it.
- **A failed start is rolled back through an internal API.** The SE bootstrap rolls a failed start back with
  `DefaultBeanContext.stopFailedStart`, which destroys the singletons and scoped beans the start created - the
  container among them, which takes itself off `CDI.current()` - and stops the environment (`SeFailedStartupTest`);
  the API is `@Internal @Experimental` in Core. The shutdown event of the rollback fires `Shutdown` only where
  `Startup` was fired to its end, and the application context's `BeforeDestroyed` and `Destroyed` around its
  destruction only where its `Initialized` was fired (section 6.7.2), as Quarkus' ArC does: a failing eager bean or
  `Startup` observer has the application context's destruction announced, and no `Shutdown`. `ContainerLifecycle`
  records the announcement on the bean context, since the rollback's event is listened to by a new instance of it,
  the failed one never having become a singleton, and does nothing else where the event is what creates it. Outside the
  SE bootstrap - a plain `ApplicationContext.run()` whose start fails after the container was created - it is for
  whoever started the context to roll it back; until it does, `CDI.current()` passes over, and lets go of, a
  container whose context neither runs nor is starting (`DefaultBeanContext.isStoppingOrStopped`), so it resolves to
  a container still running, or hands over as when none runs (`CurrentContainerTest`).
- **A runtime definition's generic metadata is incomplete.** `RuntimeBeanDefinition.Builder.typeArguments` answers
  `getTypeArguments(Class)` for the types it was given; `getTypeArguments(String)`, `getTypeArgumentKeys()` and a
  query for another supertype still read the bean class reflectively. A synthetic bean hands its definition the
  arguments of every declared type, and complete recorded metadata would leave nothing to read.
- **A bean field of a factory is read off the factory's scoped proxy.** The definition Micronaut writes for a bean
  field looks its factory up and reads the field off what it found (`BeanDefinitionWriter.getBeanFromFactoryField`),
  which for a factory in a scope reached through a client proxy is the proxy rather than the instance the scope
  holds. A producer field of a bean in a normal scope - the application and the request scope as much as one of the
  application's own - therefore reads the field of a proxy that was never initialized, so a field set as the bean
  is created reads `null`, and an inactive context is not asked. A producer method is invoked through the proxy,
  which hands the call on to the instance, and is not affected; nor is a static producer field. Closing it needs
  the definition to read the field off the target of a scoped proxy (`MicronautCoreIssuesTest`, disabled;
  `PortableCustomNormalScopeTest`, disabled).
- **A scope has no terminal state.** `AbstractConcurrentCustomScope` lets a creation that found a scope map before
  its destruction announce itself after the destruction pass, and publish into the map. The request scope fences
  its map as a request ends, and the context store of `CdiContext` has an end of its own; a terminal close on the
  scope (creations refused and closed once the scope ended) would hold both.
- **A bean type does not say where it originates.** The SE bootstrap reconstructs the class a bean belongs to - the
  producer's class, a proxy's target, the outer class of a generated name - to select it into an archive;
  `BeanType.getOriginatingTypeName()`, written by `BeanDefinitionWriter`, would answer it before a definition is
  loaded.
- **A definition registered at runtime has no scoped proxy.** `RuntimeBeanDefinition.Builder.scope` routes a bean
  to a custom scope, but the client proxy of a normal scope (`ScopedProxy`) is generated AOP machinery that only a
  compiled definition gets, and `RuntimeProxyCreator` is internal. A normal scoped synthetic bean is therefore
  injected without a proxy (see "Known limitations a review has named"). Either the processor writes the
  implementation's compiled scoped proxy - one generated class per such bean, needing the user's decision on the
  no-new-classes rule - or core accepts a proxy definition for a runtime definition.
- **Annotations as the source wrote them are derived, not recorded.** A repeatable annotation is folded into its
  container, and what Micronaut's mappers add is not told apart from what the source wrote. The language model
  unfolds a container of one repetition and filters Micronaut's own annotations
  (`LanguageModelAnnotationFilter`); a repetition written beside a hand-written container is reported as one
  container of all of them, which is where the `RepeatableAnnotations` section stops and runs as a skipped test.
  A remapped annotation's original name is not recovered either.
- **`MethodElement.getReceiverType()` is empty unless the source wrote the receiver.** Its documentation says an
  instance method has one derived from the declaring type; the Java implementation answers only a written `this`
  parameter, and the Kotlin and Groovy ones never do. `ElementMethodInfo.receiverType()` supplies the declaring
  type itself.
- **What a Kotlin compilation cannot answer.** KSP has no package element, so the annotations of a package read
  as none; a Java record seen from KSP is not known to be one; thrown types come only from `@Throws`. The
  language model answers less in a Kotlin compilation in those places. KSP also answers the members of an
  annotation interface as its properties rather than its methods: since Micronaut Core 5.3 the processor and the
  language model read the members through `AnnotationElement.getMembers()`, which answers them under every
  compiler, and the language model's methods of a Kotlin annotation interface are the accessors of its properties.
- **Micronaut's annotation qualifiers compare the qualifiers a bean was compiled with.** Since Micronaut Core 5.3
  `Qualifiers.byAnnotation(Annotation)` and `byAnnotation(AnnotationMetadata, AnnotationValue)` select by the
  annotation alone; the qualifiers read off an injection point (`byAnnotation(AnnotationMetadata, Class)` and its
  `String` form) still fall back to the simple name of the candidate's class, the convention by which `@V8 Engine`
  selects a `V8Engine`, which a qualifier of the specification does not follow. Either compares a candidate by the
  qualifiers its metadata records, while the qualifiers of a bean of the specification are also the ones a portable
  extension added as the container started, and `@Default` where it declares none. An injection point of a bean
  of the specification, a lookup and the bean manager here select their beans by the container's own record of
  each bean's qualifiers through a Micronaut `Qualifier` of the container's own (`CdiBeanQualifier`), handed to
  `BeanContext.getBeanDefinitions(Argument, Qualifier)` with the raw class of the required type.
- **Micronaut's `@Any` on a bean satisfies every lookup.** A bean carrying `io.micronaut.context.annotation.Any`
  is selected by any qualifier; the specification's `@Any` on a bean is inert, so the processor reads it into a
  marker of its own (`CdiAny`) rather than into Micronaut's.
- **A qualifier an extension composes for a synthetic component is the processor's to complete.** Since Micronaut
  Core 5.3 Micronaut lists every `@NonBinding` member of an annotation under `$nonBinding` on each occurrence,
  written or not, and on its qualifier stereotype, reading the members from the compilation's view of the
  annotation interface, so that a member a build compatible extension marked during discovery is listed as one the
  source marks is, under every compiler; and it guards a metadata build that comes back to itself against two
  annotation interfaces whose members, or which themselves, are annotated with each other
  (`MutuallyAnnotatedQualifierMembersTest`, `MutuallyAnnotatedBindingTypesTest` and their Groovy and KSP
  counterparts hold the shapes). The processor no longer remaps an occurrence. What Micronaut does not read is a
  qualifier an extension composed for a synthetic component, a value nested in the record of the component rather
  than an occurrence of the compilation: the processor lists its members from the interface's
  (`NonbindingMembers.complete`), and the comparison leaves out a member either side lists.
- **Micronaut's exact type arguments are in its reflection module.** Since Micronaut Core 5.3
  `ReflectionArguments.ofExact`, `toExactType` and `typeClosureOf` keep a wildcard a wildcard and a type variable
  a variable, as the rules of section 5.2.4 need, and answer the parameterized type closure of a class; the
  reflection module of this one reads the type closure of a class, and the closure the event type of a class is
  resolved through, with them (`ReflectiveCdi.typeClosureOf`, `eventTypeOf`), the closure of an array included,
  which `typeClosureOf` lists as the processor does: the arrays of the supertypes of the component, the arrays of
  fewer dimensions, `Cloneable` and `Serializable`. They are in `micronaut-reflection`, which reads classes back,
  and the runtime of this module does not: a `java.lang.reflect.Type` a program hands in is read into an
  `Argument` by core's `Argument.of(Type)`, and one the specification's API reports is rendered by Micronaut
  (`Argument.asType()`). The reflection module reads a type it is handed with
  `ofExact` itself, the ones the container reported as well. A variable Micronaut renders has no declaration and
  is equal to another so rendered, not to the variable the class declares, so the reflection module tells the
  variables of an event's class apart by their names.
- **A definition Micronaut writes names the arguments of every supertype of the bean.** Since Micronaut Core 5.3 a
  type hierarchy record leaves out a supertype it cannot name from its package and says so as it is written
  (`VisitorContext.tryRecordTypeHierarchy`, `TypeHierarchyRecord.isComplete()`), and the processor writes the
  closure of a bean on its definition (`CdiBeanTypes`) exactly where the record of its class is not complete. A
  public supertype whose arguments name a class that is not public and of another package - a bean extending a
  public `Supplier<Hidden>` of another package - is such a case, and the closure is written for it
  (`BeanTypeRecordTest`); but the definition Micronaut writes for the bean names every type argument of the bean's
  supertypes as a class, that one included, so the definition cannot be loaded from its package at all. The test
  reads the processor's metadata of a class compiled apart for that reason. Micronaut's writer leaving out, or
  naming by name, an argument the definition cannot refer to would let such a bean be deployed.
- **The injection point of a lookup is a segment of this module's.** Since Micronaut Core 5.3 a definition chosen
  within a creation is resolved within it (`RuntimeBeanDefinition.LookupContext.getBeanRegistration` and
  `BeanResolutionContext.getBeanRegistration`): the lookup a synthetic bean's creation function is handed resolves
  the injection point metadata so (`OwnedDependents.registrationAtCurrentPoint`). `Instance.get()` and its handles
  create the dependent bean they selected by its definition later, outside the creation of a bean, while section
  2.5.2.5 gives the bean the injection point the `Instance` was injected into, as the lookup narrowed it, or the
  lookup itself: the container creates it on behalf of the owner at a segment that is that point
  (`BeanDependencyResolver.getBeanRegistration(definition, argument, segment)`, in `OwnedDependents.registrationAt`),
  which Micronaut pushes onto a path of the creation's own, and the `InjectionPoint` bean, Micronaut's own
  `io.micronaut.inject.InjectionPoint` and the creation context of a synthetic bean all read the point off the
  path. The segment is the container's (`LookupSegment`), since it carries what Micronaut's segments do not: the type
  and the qualifiers the lookup narrowed the point to, the member, and a point of its own for a lookup injected
  nowhere. Micronaut's built-in beans, which read the argument shape of the current segment, are created without
  it, and a lookup made as the context stops, when the owner no longer resolves, is created at the segment in a
  resolution of its own and held by the owner.
- **The parameters Micronaut generates for the constructor of an intercepted subclass are named only in private
  constants.** The subclass Micronaut generates for an intercepted bean takes the resolution context, the bean
  context, the qualifier, the interceptors and the interceptor registry after the author's parameters, under names
  that are private constants of `AopProxyWriter`, and how many there are is passed to generated code alone. A
  definition of such a subclass is an `AdvisedBeanType`, so the container leaves those names out of the
  constructor of that definition alone (`CdiResolution.isGeneratedConstructorParameter`, `isProxyDefinition`) when
  it describes or validates the injection points; a parameter of any other constructor or method so named is the
  author's. A public list of the names, or the intercepted constructor's own arguments on the definition, would
  remove the copy.
- **The context is injected under types no bean definition stands for.** `DefaultBeanContext` hands itself out as
  `BeanContext`, `WatchableBeanContext`, `ApplicationContext`, `BeanLocator`, `BeanDefinitionRegistry`,
  `ExecutionHandleLocator`, `AnnotationMetadataResolver`, `PropertyResolver`, `ValueResolver` and
  `PropertyPlaceholderResolver`, listed in its private `thisInterfaces`, makes a `BeanDependencyResolver` and an
  `InterceptionTarget` for the bean being resolved, and resolves `io.micronaut.inject.InjectionPoint` and a
  `Qualifier` from the resolution under way; none of them has a definition the container could see. A marked point
  no bean of the specification answers is left to Micronaut as it is injected, which resolves these as well, so the
  copy of the list the processor keeps (`ContainerInjectionVisitor.CONTEXT_TYPES`) is not what injects them: it
  keeps them out of the deployment validation, which asks Micronaut for a definition of what such a point resolves
  to, and keeps a bean of the specification that implements one of them from taking the context's place. A public
  list, or a definition for each, would remove the copy.
- **The static state that remains is the specification's.** `CDI.current()` is a static entry point with nothing
  to hand it, and resolves to the container started last. The containers that run are held by the provider of this
  module the specification's API holds (`MicronautCDIProvider`), which a container registers with as it starts and
  installs with `CDI.setCDIProvider` where the API holds none of this module yet, reading the API's own record of
  its provider (`MicronautCDI.installedProvider`); the module keeps no static of its own for it, and the container
  itself never asks it. The API makes a new instance of each provider its service loader finds, which holds no
  container, so only an installed one reaches the containers of this module: a provider the API found itself, of
  another implementation, is replaced as a container starts, which no static of the module's own would avoid. The
  API takes an installed provider as set manually, never leaves it and rethrows what it throws, so the provider hands
  over itself: while none of its containers runs, `CDI.current()` resolves through the first of the other providers
  the service loader of the API's class loader finds, by descending priority, that answers (`CurrentContainerTest`),
  and fails as the API does where none answers. That service loading, through the JDK's `ServiceLoader` with the
  API's class loader as the API itself loads them - so a provider a named module declares only with `provides` is
  found too - is the one the runtime does, allowed where it is by the build's reflection check. It is done again on
  every `CDI.current()` while no container of this module runs, each other provider instantiated anew, as the API
  does each time it looks: keeping what was found would be a static of the module's own, so a program that keeps
  calling `CDI.current()` on another implementation after a Micronaut container stopped in the same JVM pays a
  service lookup each time. The service entry of the provider stays: an instance the API finds
  before any container started hands over the same way, and a container that starts registers with it. A container
  whose SE start failed is destroyed by the rollback and takes itself off; one that registered and never became a
  bean of its context is taken off without installing anything (`CdiBeanContainer.failedToStart`). A provider a
  program set itself is left in place, and a container then registers with a provider of its own that the entry point
  does not reach;
  `AnnotationBuilder.of` reaches the `BuildServices` through the specification's static resolver, set as each
  compilation with extensions starts and released in place as it finishes - the services let go of the compilation
  rather than being replaced, so that services another compilation set meanwhile stay. What remains is inherent in
  the static: two compilations with extensions that share the processor's class loader and overlap (an in-process
  parallel harness, a daemon caching the processor loader) share one resolver, and the one that started last is the
  one `AnnotationBuilder.of` composes with until it finishes; the other then composes without a compilation, as
  given. Thread state is held by Micronaut's `PropagatedContext` and by the resolution context, never
  by a `ThreadLocal`: a request begun by `RequestContextController` is an activation in the propagated context
  beside the request's beans, with the scope that ends it, the thread it was begun on and who began it
  (`RequestScope.activate(Object)`), so work the context is carried to sees the request and does not end it; the
  injection point a dependent instance obtained through a lookup is given is a segment of its resolution path
  (`LookupSegment`). The build's Error Prone check `ThreadLocalForbidden` fails the compilation of any
  main source that declares, creates or initializes a thread local, and warns in the tests. The processor and the
  language model over the compiler's elements hold no static state that is not a constant: the registered
  `LanguageModelAnnotationFilter` services are loaded through Micronaut's `SoftServiceLoader` once per compilation,
  as the processor starts it (`ExtensionMethods.load`), and handed to the model of that compilation
  (`SourceModel.of`), which every declaration and type of the model is read through; a provider is expected to
  decide from its arguments alone.
  What they reflect goes through Micronaut's helpers where one exists - `SoftServiceLoader` for the extensions and
  the filters, `ClassUtils.forName` and `InstantiationUtils` for an extension a compiler option names,
  `ReflectionUtils.invokeInaccessibleMethod` for the phase methods - and the NoReflection check exempts two
  classes, for what has no helper or what the check counts even through one: `ExtensionMethods`, which finds an
  extension's phase methods among its declared methods by their annotations and reads their parameter types, as
  the specification defines an extension (and loads services, the filters' included); and
  `ElementAnnotationMember`, which reads an annotation member's array and enum values as the language model's API
  hands them out. A harness that
  compiles a deployment at a time names the deployment's extensions to each compilation through the compiler
  options (`micronaut.cdi.extensions`, `micronaut.cdi.extensions.only`), since options are what a compilation is
  handed, and reads the classes their discovery phase scanned from what the compilation generated
  (`CdiScannedClasses`, on the import of them), since compiled classes are what it hands back. Micronaut's
  processor copies every `micronaut.*` option into the system properties as it initializes, reads them back as
  the options of any compilation, and restores the values that were there before once its processing is over
  (`ProcessorOptionsSystemProperties`), a value set before the compilation included; a compilation that ends
  without a final round, as one javac stops early does, has its values restored as the next compilation on its
  thread starts (since Micronaut Core 5.3), so the extensions of one deployment do not have their say in the
  deployments compiled after it, and the harnesses keep none of the values themselves. The classpath a
  test's SE container sees, which the harness that runs the specification's test kit in one process restricts
  because the kit builds the container itself through `SeContainerInitializer.newInstance()`, is an ordinary
  property of the bootstrap (`MicronautSeContainerInitializer.RESTRICTED_CLASSPATH`), read from the bootstrap's
  properties or the system properties as the container is initialized; the module keeps no static of its own
  for it. The type hierarchy record of a class is found
  through the class loader of the container, and the class's own where that one finds none (`RecordedTypeIndex`):
  two deployments whose loaders see different records of a class of a loader they share each read their own.
  Micronaut finds a record once per class loader and keeps it with the class of the record (since Micronaut Core
  5.3, #14064), so the container keeps none, and no record, nor the deployment loader it was found through, is kept
  with the shared class.
- **The fixes of core #14063** - a destroyed dependent no longer purges the candidates of its types, a raw lookup
  of `Collection` finds a factory's `List`, and the untyped `getBeanDefinitions(Qualifier)` drops a replaced bean
  before the qualifier - are pinned by `MicronautCoreIssuesTest`. The candidates of a type are kept in a map bounded
  at 2048 types (`DefaultBeanContext.beanCandidateCache`), not the least-recently-used cache of 30 types of earlier
  versions.
- **The lookup argument of the resolution customizer widens one way.** Section 2.1.2 counts a primitive and its
  wrapper as one type; `resolveBeanLookupArgument` maps a lookup to one other argument, so a lookup of the primitive
  finds both and a lookup of the wrapper only the wrapper's beans. The container asks for a wrapper as the primitive.

## What other implementations' tests found

The tests of other implementations are read as a catalogue of cases rather than run here: Weld, the reference
implementation, holds its reading of the type rules of section 5.2 to a table of type pairs — raw types,
parameterized types, arrays, wildcards, and type variables bounded by other variables, by several types at once, or
by parameterized types — and ArC, the container of Quarkus, which decides what a bean is while the application is
built as this implementation does while a bean compiles, exercises corners of resolution, interception, producers,
observers and stereotypes the kit passes over. Each case worth having is written again here, against this
implementation and in its own terms: Weld's whole table is `AssignabilityRulesTest`, and ArC's corners are the
tests `InterceptorLifecycleNestingTest`, `StereotypeCompositionTest`, `ObserverOrderingTest`, `ProducerVarietyTest`,
`DependentDestructionTest`, `InjectionPointMetadataTest`, `VetoedBeanTest` and `AbstractBeanTest` cover.

They found what the kit had not. From Weld's table: an array of a parameterized type was not matched at all, and a
type variable's bound was compared by its raw class, so a variable bounded by another variable, or by a
parameterized type, matched too much or too little. From ArC's: a class written with the singleton pseudo-scope
and nothing else got no default qualifier and resolved at no unqualified injection point; a nested class's default
name carried its outer class; a producer of a type with a type variable was refused the dependent scope it is
allowed; a dependent producer in an application scoped class was refused an `InjectionPoint` parameter; and a
programmatic lookup of an abstract class annotated with a scope, whose one bean is a concrete subclass, was
ambiguous, the definition Micronaut compiles for the abstract class being counted as a bean.

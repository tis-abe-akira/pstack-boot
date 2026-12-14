package com.example.todo;

import static com.tngtech.archunit.core.domain.JavaCall.Predicates.target;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.name;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching;
import static com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.example.todo.core.error.DomainException;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;
import com.tngtech.archunit.library.GeneralCodingRules;
import java.net.URI;

/**
 * Forces every feature onto the trusted common parts in com.example.todo.core. Each rule's message says how to fix
 * a violation, so a failing build tells the author (human or agent) what to change.
 */
@AnalyzeClasses(packages = "com.example.todo", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String CORE = "com.example.todo.core..";

    @ArchTest
    static final ArchRule noFieldInjection = GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION.because(
            "field injection hides required dependencies and makes classes hard to test. "
                    + "Fix: make the field private final and take it as a constructor parameter.");

    @ArchTest
    static final ArchRule layers = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Web")
            .definedBy("..web..")
            .layer("Service")
            .definedBy("..service..")
            .layer("Mapper")
            .definedBy("..mapper..")
            .layer("Domain")
            .definedBy("..domain..", "..exception..")
            .whereLayer("Web")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Service")
            .mayOnlyBeAccessedByLayers("Web")
            .whereLayer("Mapper")
            .mayOnlyBeAccessedByLayers("Service")
            .whereLayer("Domain")
            .mayOnlyBeAccessedByLayers("Web", "Service", "Mapper")
            .because("requests flow web -> service -> mapper, and only the service owns transactions. "
                    + "Fix: call a service method from the controller; put SQL behind a mapper the service calls; "
                    + "keep domain types free of web, service and mapper types.");

    @ArchTest
    static final ArchRule webDoesNotTouchPersistence = noClasses()
            .that()
            .resideInAPackage("..web..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.apache.ibatis..", "org.mybatis..", "java.sql..", "javax.sql..", "org.springframework.jdbc..")
            .because("controllers must not run SQL outside the service's transaction. "
                    + "Fix: move the query into a mapper (todo.mapper + src/main/resources/mapper/*.xml) "
                    + "and call it from a @Transactional service method.");

    @ArchTest
    static final ArchRule domainIsPureJava = noClasses()
            .that()
            .resideInAPackage("..domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework..", "org.apache.ibatis..", "org.mybatis..", "jakarta..", "java.sql..")
            .because("domain types and policies mirror the TLA+ pure operators and must run without a framework. "
                    + "Fix: move framework code to service, mapper or web, and pass plain values into the domain.");

    @ArchTest
    static final ArchRule transactionsOnlyInServices = CompositeArchRule.of(methods()
                    .that()
                    .areAnnotatedWith("org.springframework.transaction.annotation.Transactional")
                    .or()
                    .areAnnotatedWith("jakarta.transaction.Transactional")
                    .should()
                    .beDeclaredInClassesThat()
                    .resideInAPackage("..service..")
                    .allowEmptyShould(true))
            .and(classes()
                    .that()
                    .areAnnotatedWith("org.springframework.transaction.annotation.Transactional")
                    .or()
                    .areAnnotatedWith("jakarta.transaction.Transactional")
                    .should()
                    .resideInAPackage("..service..")
                    .allowEmptyShould(true))
            .because("one use case is one transaction, owned by the service. "
                    + "Fix: remove @Transactional here and annotate the service method that runs the use case.");

    @ArchTest
    static final ArchRule noGenericExceptionsOutsideCore = noClasses()
            .that()
            .resideOutsideOfPackage(CORE)
            .should()
            .callConstructorWhere(target(owner(name(Throwable.class.getName())
                    .or(name(Exception.class.getName()))
                    .or(name(RuntimeException.class.getName()))
                    .or(name(IllegalArgumentException.class.getName()))
                    .or(name(IllegalStateException.class.getName())))))
            .because("a generic exception reaches the client as a 500 without an error code. "
                    + "Fix: throw a subclass of com.example.todo.core.error.DomainException whose ErrorCode entry "
                    + "is in core.error.ErrorCode, with .title and .detail in messages.properties.");

    @ArchTest
    static final ArchRule exceptionsComeFromTheCatalog = classes()
            .that()
            .areAssignableTo(Throwable.class)
            .should()
            .beAssignableTo(DomainException.class)
            .andShould()
            .resideInAnyPackage("..exception..", CORE)
            .because("every error the API returns is one entry of core.error.ErrorCode, rendered by "
                    + "core.error.GlobalExceptionHandler. Fix: extend DomainException, pass its ErrorCode entry to "
                    + "super(...), and place the class in the feature's exception package.");

    @ArchTest
    static final ArchRule timeComesFromTheClock = noClasses()
            .that()
            .resideOutsideOfPackage("com.example.todo.core.time..")
            .should()
            .callMethodWhere(target(name("now")).and(target(owner(JavaClass.Predicates.resideInAPackage("java.time")))))
            .orShould()
            .callMethodWhere(target(nameMatching("system.*")).and(target(owner(name("java.time.Clock")))))
            .orShould()
            .callMethod(System.class, "currentTimeMillis")
            .because("\"now\" must be controllable in tests and identical within a request. "
                    + "Fix: inject java.time.Clock (bean from core.time.ClockConfig) and call clock.instant().");

    @ArchTest
    static final ArchRule problemResponsesOnlyFromCoreError = noClasses()
            .that()
            .resideOutsideOfPackage("com.example.todo.core.error..")
            .should()
            .dependOnClassesThat()
            .haveFullyQualifiedName("org.springframework.http.ProblemDetail")
            .orShould()
            .callMethod(URI.class, "create", String.class)
            .orShould()
            .callConstructorWhere(target(owner(name(URI.class.getName()))))
            .orShould()
            .beAnnotatedWith("org.springframework.web.bind.annotation.RestControllerAdvice")
            .orShould()
            .beAnnotatedWith("org.springframework.web.bind.annotation.ControllerAdvice")
            .because("error responses must carry the catalog's type, title, detail and code. "
                    + "Fix: throw a DomainException and let core.error.GlobalExceptionHandler build the response; "
                    + "do not build ProblemDetail or problem type URIs in feature code.");
}

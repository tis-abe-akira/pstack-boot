plugins {
    java
    id("org.springframework.boot") version "4.1.2"
    id("io.spring.dependency-management") version "1.1.7"
    id("com.diffplug.spotless") version "8.12.0"
    id("info.solidsoft.pitest") version "1.19.0"
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

val mybatisStarterVersion = "4.1.0"

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.mybatis.spring.boot:mybatis-spring-boot-starter:$mybatisStarterVersion")

    runtimeOnly("com.h2database:h2")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.mybatis.spring.boot:mybatis-spring-boot-starter-test:$mybatisStarterVersion")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
    testImplementation("net.jqwik:jqwik:1.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

spotless {
    java {
        palantirJavaFormat()
        removeUnusedImports()
        forbidWildcardImports()
    }
}

// Mutation testing covers the trusted common parts (core), the pure domain and the service.
// Only fast unit tests (*UnitTest) run per mutant; Spring and H2 integration tests stay out.
pitest {
    pitestVersion.set("1.31.0")
    junit5PluginVersion.set("1.2.3")
    addJUnitPlatformLauncher.set(false)
    targetClasses.set(
        setOf(
            "com.example.todo.core.*",
            "com.example.todo.todo.domain.*",
            "com.example.todo.todo.exception.*",
            "com.example.todo.todo.service.*",
        ),
    )
    targetTests.set(setOf("com.example.todo.*UnitTest"))
    threads.set(4)
    timeoutConstInMillis.set(2000)
    outputFormats.set(setOf("HTML", "XML"))
    timestampedReports.set(false)
    mutationThreshold.set(85)
}

tasks.withType<Test> {
    useJUnitPlatform()
}

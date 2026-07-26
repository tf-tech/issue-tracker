plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
    alias(libs.plugins.jib)
}

dependencies {
    // Spring Boot Reactive (using bundle)
    implementation(libs.bundles.spring.boot.starters)

    // Kotlin (using bundle)
    implementation(libs.bundles.kotlin.core)

    // R2DBC Database Drivers (using bundle)
    runtimeOnly(libs.bundles.r2dbc.drivers)

    // Model Context Protocol server (Streamable HTTP over WebFlux)
    implementation(libs.bundles.mcp)

    // Flyway for database migrations (uses JDBC)
    implementation(libs.flyway.core)
    implementation(libs.flyway.database.postgresql)
    runtimeOnly(libs.postgresql.jdbc)
    runtimeOnly(libs.h2.jdbc)

    // Development
    developmentOnly(libs.spring.boot.devtools)

    // Testing
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.kotlin.test.junit5)
    testImplementation("io.projectreactor:reactor-test")
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.2.1")

    // Embedded PostgreSQL (no Docker required)
    testImplementation(libs.embedded.postgres)
}

jib {
    from {
        image = "eclipse-temurin:21-jre-alpine"
    }
    to {
        image = "issue-tracker"
        tags = setOf("latest", project.version.toString())
    }
    container {
        jvmFlags = listOf(
            "-Xms512m",
            "-Xmx512m",
            "-Dspring.profiles.active=prod"
        )
        ports = listOf("8080")
        environment = mapOf(
            "SPRING_PROFILES_ACTIVE" to "prod"
        )
        creationTime.set("USE_CURRENT_TIMESTAMP")
    }
}

// Frontend build tasks
val frontendDir = file("${project.rootDir}/frontend")
val frontendOutDir = file("${frontendDir}/out")
val staticDir = file("${projectDir}/src/main/resources/static")

tasks.register<Exec>("npmInstall") {
    group = "frontend"
    description = "Install frontend dependencies"
    workingDir = frontendDir
    commandLine = listOf("npm", "install")
}

tasks.register<Exec>("buildFrontend") {
    group = "frontend"
    description = "Build frontend application"
    workingDir = frontendDir
    commandLine = listOf("npm", "run", "build")
    dependsOn("npmInstall")
}

tasks.register<Copy>("copyFrontend") {
    group = "frontend"
    description = "Copy frontend build to static resources"
    dependsOn("buildFrontend")
    from(frontendOutDir)
    into(staticDir)
    doFirst {
        delete(staticDir)
    }
}

tasks.named("processResources") {
    dependsOn("copyFrontend")
}

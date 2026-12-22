plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    application
    alias(libs.plugins.kover)
}

group = "com.praveenpayasi.receiptvault"
version = "1.0.0"

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("com.praveenpayasi.receiptvault.server.ApplicationKt")
}

dependencies {
    implementation(projects.shared.protocol)
    implementation(projects.shared.domain)

    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.logback.classic)

    testImplementation(kotlin("test"))
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.content.negotiation)
}

tasks.named<JavaExec>("run") {
    // Persist server state between restarts during local demos.
    systemProperty(
        "receiptvault.dataFile",
        rootProject.layout.buildDirectory
            .file("server-data/expenses.json")
            .get()
            .asFile.path,
    )
}

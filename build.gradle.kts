plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.sqldelight) apply false
    alias(libs.plugins.kover)
}

// ktlint runs in its own JVM because it ships a different Kotlin compiler than this build uses.
val ktlint: Configuration by configurations.creating

dependencies {
    // The "all" jar bundles ktlint's own Kotlin compiler; the Compose rules run on top of it.
    ktlint(variantOf(libs.ktlint.cli) { classifier("all") }) { isTransitive = false }
    ktlint(libs.compose.rules.ktlint) { isTransitive = false }
}

val ktlintSources = listOf("**/src/**/*.kt", "**/*.gradle.kts", "!**/build/**")

tasks.register<JavaExec>("ktlintCheck") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Checks Kotlin code style (ktlint + Compose rules)."
    classpath = ktlint
    mainClass.set("io.github.ktlint.core.Main")
    args(ktlintSources)
}

tasks.register<JavaExec>("ktlintFormat") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Fixes Kotlin code style where ktlint can."
    classpath = ktlint
    mainClass.set("io.github.ktlint.core.Main")
    jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
    args(listOf("--format") + ktlintSources)
}

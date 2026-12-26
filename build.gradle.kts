import org.jetbrains.intellij.platform.gradle.TestFrameworkType
plugins {
    kotlin("jvm") version "2.3.20"
    id("org.jetbrains.intellij.platform") version "2.19.0"
}
group = "dev.websign.sillbeam"
version = "0.1.2"
repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}
dependencies {
    intellijPlatform {
        val localIde = providers.gradleProperty("localIde").orNull
        if (localIde != null) local(localIde) else phpstorm("2026.2.3")
        bundledPlugin("com.jetbrains.php")
        testFramework(TestFrameworkType.Platform)
        pluginVerifier("1.411")
    }
    testImplementation("junit:junit:4.13.2")
}
kotlin { jvmToolchain(25) }

tasks.processResources {
    into("META-INF") { from("LICENSE", "THIRD_PARTY_NOTICES.md") }
}
intellijPlatform {
    instrumentCode = providers.gradleProperty("instrumentPluginCode").map(String::toBooleanStrict).orElse(false)
    pluginConfiguration {
        name = "Sillbeam"
        // Keep the oldest supported SDK as the compile target. Verify newer IDEs
        // separately instead of blocking their installation with a fixed upper bound.
        ideaVersion { sinceBuild = "262" }
    }
}
apply(from = "gradle/check-instrumentation.gradle.kts")
// CI fixtures are isolated from the developer's integration/app working copy.
tasks.test {
    systemProperty("sillbeam.screenshots", layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
    systemProperty("sillbeam.integration.root", providers.gradleProperty("integrationRoot")
        .orElse(layout.projectDirectory.dir("integration/app").asFile.absolutePath).get())
    systemProperty("sillbeam.integration.live", providers.gradleProperty("liveIntegrationRoot")
        .orElse(layout.buildDirectory.dir("ci-fixtures/live").get().asFile.absolutePath).get())
    systemProperty("sillbeam.test.launcher", layout.buildDirectory.file("ci-tools/python-proxy.exe").get().asFile.absolutePath)
    environment("PYTHONUTF8", "1")
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

intellijPlatform {
    pluginVerification {
        ides { current() }
    }
}
// Consumers verify the shared ZIP; replacing the input removes buildPlugin's inferred dependency.
providers.gradleProperty("candidateZip").orNull?.let { candidate ->
    tasks.named<org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask>("verifyPlugin") {
        archiveFile.set(file(candidate))
    }
    val unpackCandidate = tasks.register<Sync>("unpackCandidate") {
        from(zipTree(file(candidate)))
        into(layout.buildDirectory.dir("candidate-unpacked"))
    }
    tasks.named<org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginStructureTask>("verifyPluginStructure") {
        dependsOn(unpackCandidate)
        pluginDirectory.set(layout.buildDirectory.dir("candidate-unpacked/sillbeam-phpstorm"))
    }
}

import org.jetbrains.intellij.platform.gradle.TestFrameworkType
plugins {
    kotlin("jvm") version "2.3.20"
    id("org.jetbrains.intellij.platform") version "2.19.0"
}
repositories { mavenCentral(); intellijPlatform { defaultRepositories() } }
dependencies {
    intellijPlatform {
        providers.gradleProperty("localIde").orNull?.let { local(it) } ?: phpstorm("2026.2.3")
        bundledPlugin("com.jetbrains.php")
        localPlugin(file(providers.gradleProperty("candidateZip").get()))
        testFramework(TestFrameworkType.Platform)
    }
    testImplementation("junit:junit:4.13.2")
}
kotlin { jvmToolchain(25) }
sourceSets.test {
    kotlin.srcDir("../../src/test/kotlin")
    kotlin.include("**/CoreCompatibilityPlatformTest.kt", "**/InstalledPackageTest.kt", "**/TestProcesses.kt")
}
intellijPlatform {
    instrumentCode = providers.gradleProperty("instrumentPluginCode").map(String::toBooleanStrict).orElse(false)
    pluginConfiguration { ideaVersion { sinceBuild = "262" } }
}
apply(from = "../../gradle/check-instrumentation.gradle.kts")
tasks.test {
    systemProperty("sillbeam.integration.root", providers.gradleProperty("integrationRoot").get())
    systemProperty("sillbeam.integration.live", providers.gradleProperty("liveIntegrationRoot").get())
    systemProperty("sillbeam.candidate.zip", file(providers.gradleProperty("candidateZip").get()).absolutePath)
    environment("PYTHONUTF8", "1")
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

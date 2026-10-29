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
    }
    testImplementation("junit:junit:4.13.2")
}
kotlin { jvmToolchain(25) }
intellijPlatform {
    pluginConfiguration {
        name = "Sillbeam for PhpStorm"
        ideaVersion { sinceBuild = "262"; untilBuild = "262.*" }
    }
}
tasks.test {
    systemProperty("sillbeam.integration.root", layout.projectDirectory.dir("integration/app").asFile.absolutePath)
    systemProperty("sillbeam.screenshots", layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
}

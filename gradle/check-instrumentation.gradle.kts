import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile

// Javac2 instruments Designer forms and Java @NotNull contracts. Its Kotlin
// metadata filter leaves Kotlin classes to the Kotlin compiler.
val instrumentationEnabled = providers.gradleProperty("instrumentPluginCode").map(String::toBooleanStrict).orElse(false)

if (!instrumentationEnabled.get()) {
    val instrumented = layout.buildDirectory.dir("instrumented")
    tasks.withType<Test>().configureEach {
        // The IntelliJ Gradle plugin adds the output even when instrumentation
        // is skipped. Exclude stale classes after an opt-in comparison run.
        classpath = classpath.filter { !it.toPath().startsWith(instrumented.get().asFile.toPath()) }
        testClassesDirs = testClassesDirs.filter { !it.toPath().startsWith(instrumented.get().asFile.toPath()) }
    }
}

extensions.getByType<SourceSetContainer>().configureEach {
    val javaCompile = tasks.named<JavaCompile>(compileJavaTaskName)
    val javaClasses = javaCompile.flatMap { it.destinationDirectory }
    val forms = files(allSource.srcDirs.map { dir -> fileTree(dir) { include("**/*.form") } })
    val guard = tasks.register("verify${name.replaceFirstChar(Char::uppercaseChar)}InstrumentationInputs") {
        dependsOn(javaCompile)
        inputs.files(forms, javaClasses)
        onlyIf { !instrumentationEnabled.get() }
        doLast {
            val annotatedClasses = javaClasses.get().asFile.walkTopDown().filter { file ->
                file.extension == "class" && "Lorg/jetbrains/annotations/NotNull;" in file.readText(Charsets.ISO_8859_1)
            }.toList()
            val requiringInstrumentation = forms.files + annotatedClasses
            check(requiringInstrumentation.isEmpty()) {
                "IDE instrumentation is required for ${requiringInstrumentation.joinToString()}. " +
                    "Enable it with -PinstrumentPluginCode=true and review the build configuration."
            }
        }
    }
    tasks.named(classesTaskName) { dependsOn(guard) }
}

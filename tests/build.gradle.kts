import com.unciv.build.BuildConfig
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
    id("java")
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

dependencies {
    testImplementation(project(":desktop"))
    testImplementation(project(":scenario-protocol"))
    testImplementation(project(":scenario-server"))
    // Интеграционный тест обращается к настоящему desktop-декодеру напрямую.
    testImplementation("com.badlogicgames.gdx-video:gdx-video-lwjgl3:1.3.3") {
        exclude(group = "com.badlogicgames.gdx")
    }
}

sourceSets {
    test {
        java.srcDir("src")
    }
}

tasks.withType<Test>().configureEach {
    useJUnit()
    testLogging.lifecycle {
        events(TestLogEvent.FAILED, TestLogEvent.STANDARD_ERROR, TestLogEvent.STANDARD_OUT)
        exceptionFormat = TestExceptionFormat.FULL
    }
}

// IDE передаёт выбранные классы и методы через --tests. Общий поиск должен
// запускать каждый тест один раз и обходиться без графического окружения.
val selectedTests = gradle.startParameter.taskRequests.flatMap { request ->
    request.args.mapIndexedNotNull { index, argument ->
        when {
            argument == "--tests" -> request.args.getOrNull(index + 1)
            argument.startsWith("--tests=") -> argument.substringAfter('=')
            else -> null
        }
    }
}

tasks {
    test {
        workingDir = file("../android/assets")
        systemProperty("golden.projectRoot", rootDir.absolutePath)
        if (selectedTests.none { it.endsWith("Suite") || it.startsWith("com.unciv.testing.suites.") }) {
            exclude("com/unciv/testing/**/*Suite.class")
        }
        if (selectedTests.none { it.startsWith("com.unciv.testing.graphics.") }) {
            exclude("com/unciv/testing/graphics/**")
        }
        if (selectedTests.none { it.startsWith("com.unciv.testing.manual.") }) {
            exclude("com/unciv/testing/manual/**")
        }
    }

    compileJava {
        options.encoding = "UTF-8"
    }
    compileTestJava {
        options.encoding = "UTF-8"
    }
}

val testSources = sourceSets["test"]

tasks.register<Test>("fastRegression") {
    group = "verification"
    description = "Run the same JUnit 4 fast regression suite as the IDE."
    testClassesDirs = testSources.output.classesDirs
    classpath = testSources.runtimeClasspath
    include("com/unciv/testing/suites/FastRegressionSuite.class")
    systemProperty("java.awt.headless", "true")
}

tasks.register<Test>("graphicsTest") {
    group = "verification"
    description = "Run desktop rendering, interaction and golden verification on a graphical host."
    testClassesDirs = testSources.output.classesDirs
    classpath = testSources.runtimeClasspath
    include("com/unciv/testing/graphics/**")
    workingDir = file("../android/assets")
    systemProperty("golden.projectRoot", rootDir.absolutePath)
    // Классы создают собственные приложения LibGDX и используют глобальное состояние GL.
    maxParallelForks = 1
    forkEvery = 1L
}

tasks.register<JavaExec>("runBattleBalance") {
    group = "application"
    description = "Launch the battle balance GUI with an isolated headless worker."
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.testing.simulations.BattleBalanceWindow")
    workingDir = rootProject.projectDir
}

tasks.register<JavaExec>("runBattleBalanceCli") {
    group = "application"
    description =
        "Run a headless balance experiment; supply source, battles, max amount, seed and report directory via --args."
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.testing.simulations.BattleBalanceCli")
    workingDir = rootProject.projectDir
}

tasks.register<JavaExec>("runTerrainExperimentCli") {
    group = "application"
    description = "Export terrain experiments from a saved snapshot; use --args=\"--help\" for options."
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.testing.simulations.terrain.TerrainExperimentCli")
    workingDir = rootProject.projectDir
    systemProperty("java.awt.headless", "true")
}

eclipse.project {
    name = "${BuildConfig.appName}-tests"
}

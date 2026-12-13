import com.unciv.build.BuildConfig

plugins {
    id("kotlin")
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

dependencies {
    implementation(project(":core"))
    implementation(project(":scenario-protocol"))
    implementation("com.badlogicgames.gdx:gdx:${BuildConfig.gdxVersion}")
    implementation("com.badlogicgames.gdx:gdx-backend-headless:${BuildConfig.gdxVersion}")
    implementation("io.insert-koin:koin-core:3.2.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.6.1")
}

application {
    mainClass.set("com.unciv.scenario.server.ScenarioServerMain")
    applicationDefaultJvmArgs = listOf("-Djava.awt.headless=true")
}

tasks.named<JavaExec>("run") {
    workingDir = rootProject.file("android/assets")
}

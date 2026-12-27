import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlinx.kover)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    `java-library`
    `maven-publish`
}

group = "edu.jhu.cobra"
version = libs.versions.projectVersion.get()

val minJavaProperty = providers.gradleProperty("minJava").get()
val minJava =
    minJavaProperty.toIntOrNull()?.takeIf { it >= 8 }
        ?: throw GradleException("minJava must be a Java version of 8 or later, got '$minJavaProperty'.")
val targetJavaVersion = JavaVersion.toVersion(minJava)
val runningJavaVersion = JavaVersion.current()
if (runningJavaVersion < targetJavaVersion) {
    throw GradleException(
        "minJava=$minJava requires JDK $minJava or later to run Gradle. " +
            "Gradle is running on JDK ${runningJavaVersion.majorVersion}.",
    )
}

repositories {
    mavenCentral()
    maven { url = uri("https://jitpack.io") }
}

dependencies {
    api(libs.cobra.commons.phpmodels)
    implementation(libs.snakeyaml)
    testImplementation(kotlin("test"))
    testImplementation(libs.junit.jupiter.api)
}

kotlin {
    explicitApi()
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(targetJavaVersion.toString()))
        freeCompilerArgs.add("-Xjdk-release=$minJava")
    }
}

java {
    sourceCompatibility = targetJavaVersion
    targetCompatibility = targetJavaVersion
    withSourcesJar()
    withJavadocJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(minJava)
}

tasks.test {
    useJUnitPlatform {
        if (!project.hasProperty("performance")) {
            excludeTags("performance")
        }
    }
    if (project.hasProperty("performance")) {
        jvmArgs("-Xmx2g", "-Xms1g")
        testLogging {
            showStandardStreams = true
        }
    }
}

ktlint {
    version.set(libs.versions.ktlintEngine.get())
    verbose.set(true)
    android.set(false)
    outputToConsole.set(true)
    filter {
        exclude("**/generated/**")
        exclude("**/build/**")
    }
}

detekt {
    // Resolve the repository's own config even when this module is embedded
    // as a subproject of an enclosing build.
    config.setFrom(files("${projectDir.parentFile}/config/detekt/detekt.yml"))
    buildUponDefaultConfig = true
    parallel = true
}

publishing {
    publications {
        create<MavenPublication>("maven") { from(components["java"]) }
    }
}

// One index-generation action for both resource tasks; the map names each task's document-set directories.
// Inline lambda (not a script function) keeps the action configuration-cache serializable.
val documentSetDirNames =
    mapOf(
        "processResources" to listOf("models", "taint", "taint-rules", "value-rules"),
        "processTestResources" to listOf("models-test"),
    )

tasks.withType<ProcessResources>().configureEach {
    val setDirNames = documentSetDirNames[name] ?: return@configureEach
    doLast {
        // The set-level documents the loader reads by fixed name; the manifest lists model documents only.
        val unlistedSetFiles = setOf("vocabulary.yaml", "policy.yaml", "provenance.yaml", "psalm-mapping.yaml")
        val librarySetDirs =
            if (name == "processResources") {
                listOf("taint-libraries", "library-rules")
                    .flatMap {
                        destinationDir
                            .resolve(it)
                            .listFiles()
                            .orEmpty()
                            .toList()
                    }.filter { it.isDirectory && it.resolve("provenance.yaml").isFile }
            } else {
                emptyList()
            }
        for (setDir in setDirNames.map { destinationDir.resolve(it) } + librarySetDirs) {
            if (!setDir.isDirectory) continue
            val yamlFiles =
                setDir
                    .walkTopDown()
                    .filter { it.extension == "yaml" && it.name !in unlistedSetFiles }
                    .map { it.relativeTo(setDir).path }
                    .sorted()
                    .toList()
            setDir.resolve("index.txt").writeText(yamlFiles.joinToString("\n") + "\n")
        }
    }
}

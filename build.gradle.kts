plugins {
    java
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
    id("com.gradleup.shadow") version "8.3.5"
}

group = "com.pdfcompressor"
version = "1.0.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

repositories {
    mavenCentral()
}

val javafxVersion = "23.0.2"
val javafxModules = listOf("javafx-base", "javafx-graphics", "javafx-controls")
val javafxPlatforms = listOf("win", "linux", "linux-aarch64", "mac", "mac-aarch64")

javafx {
    version = javafxVersion
    modules("javafx.controls", "javafx.graphics")
}

val javafxEmbedConfigs = javafxPlatforms.associateWith { platform ->
    configurations.create("javafxEmbed_$platform") {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
    }
}

val shadowLibs by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    implementation("org.apache.pdfbox:pdfbox:3.0.4")
    shadowLibs("org.apache.pdfbox:pdfbox:3.0.4")

    javafxPlatforms.forEach { platform ->
        javafxModules.forEach { module ->
            add(javafxEmbedConfigs.getValue(platform).name, "org.openjfx:$module:$javafxVersion:$platform")
        }
    }
}

application {
    mainClass.set("com.pdfcompressor.Launcher")
}

val prepareJavaFxEmbed = tasks.register("prepareJavaFxEmbed") {
    val outputDir = layout.buildDirectory.dir("generated/embedded-javafx")
    inputs.files(javafxEmbedConfigs.values)
    outputs.dir(outputDir)

    doLast {
        val root = outputDir.get().asFile
        root.deleteRecursively()
        root.mkdirs()

        javafxEmbedConfigs.forEach { (platform, config) ->
            val targetDir = root.resolve(platform)
            targetDir.mkdirs()
            config.files.forEach { file ->
                // Extensión distinta: ShadowJar omite .jar anidados
                val renamed = file.name.removeSuffix(".jar") + ".jxjar"
                file.copyTo(targetDir.resolve(renamed), overwrite = true)
            }
        }
    }
}

tasks.named<ProcessResources>("processResources") {
    dependsOn(prepareJavaFxEmbed)
    from(prepareJavaFxEmbed.map { it.outputs.files }) {
        into("embedded-javafx")
    }
}

tasks.shadowJar {
    archiveBaseName.set("pdf-compressor")
    archiveClassifier.set("")
    archiveVersion.set(version.toString())
    mergeServiceFiles()
    configurations = listOf(shadowLibs)

    manifest {
        attributes["Main-Class"] = "com.pdfcompressor.Launcher"
    }
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.named<JavaExec>("run") {
    mainClass.set("com.pdfcompressor.PdfCompressorApp")
    jvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.shadow)
}

group = "pt.paulinoo"
version = "0.4.0"

repositories {
    mavenCentral()
    maven("https://jitpack.io")
    maven("https://maven.lavalink.dev/releases")
    maven("https://maven.topi.wtf/releases")
    maven("https://maven.lavalink.dev/snapshots")
}

// Native audio libraries. Docker builds pass -PtargetArch to bundle only their own platform.
val targetPlatform: String? =
    when (providers.gradleProperty("targetArch").orNull) {
        "amd64" -> "linux-x86-64"
        "arm64" -> "linux-aarch64"
        else -> null
    }

dependencies {
    implementation(libs.coroutines)
    implementation(libs.jda)
    implementation(libs.jdave.api)
    implementation(libs.lavaplayer)
    implementation(libs.lavasrc)
    implementation(libs.lavasrc.protocol)
    implementation(libs.lavalyrics)
    implementation(libs.youtube.source)
    implementation(libs.slf4j.simple)

    val jdave = libs.versions.jdave.get()
    val udpqueue = libs.versions.udpqueue.get()
    val allJdave = listOf("linux-x86-64", "linux-aarch64", "win-x86-64", "darwin")
    val allUdpqueue =
        listOf(
            "linux-x86-64",
            "linux-x86",
            "linux-aarch64",
            "linux-arm",
            "linux-musl-x86-64",
            "linux-musl-aarch64",
            "win-x86-64",
            "win-x86",
            "darwin",
        )
    // The Java classes of udpqueue ship inside each native artifact.
    compileOnly("club.minnced:udpqueue-native-linux-x86-64:$udpqueue")
    (targetPlatform?.let(::listOf) ?: allJdave).forEach { runtimeOnly("club.minnced:jdave-native-$it:$jdave") }
    (targetPlatform?.let(::listOf) ?: allUdpqueue).forEach { runtimeOnly("club.minnced:udpqueue-native-$it:$udpqueue") }

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

kotlin {
    jvmToolchain(25)
}

private val outputName = "DBotKt"
tasks.shadowJar {
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    filesMatching(
        listOf(
            "yts-version.txt",
            "META-INF/LICENSE*",
            "META-INF/NOTICE*",
            "META-INF/DEPENDENCIES",
        ),
    ) {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    }
    manifest {
        attributes["Main-Class"] = "pt.paulinoo.dbotkt.BotKt"
    }
    archiveBaseName.set(outputName)
    archiveVersion.set("")
    archiveClassifier.set("")
    mergeServiceFiles()
    destinationDirectory.set(file("."))
}

tasks.withType<JavaExec> {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

tasks {
    build {
        dependsOn("shadowJar")
    }
    clean {
        doLast {
            file("$outputName.jar").delete()
        }
    }
}

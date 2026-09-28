plugins {
    kotlin("jvm") version "2.3.10"
    id("org.jlleitschuh.gradle.ktlint") version "12.3.0"
    id("com.gradleup.shadow") version "9.6.1"
}

group = "pt.paulinoo"
version = "0.1.2"

repositories {
    mavenCentral()
    maven("https://jitpack.io")
    maven("https://maven.lavalink.dev/releases")
    maven("https://maven.topi.wtf/releases")
    maven("https://maven.lavalink.dev/snapshots")
}

dependencies {
    implementation("club.minnced:jdave-api:0.1.8")
    compileOnly("club.minnced:udpqueue-native-linux-x86-64:0.2.12")
    val targetArch = providers.gradleProperty("targetArch").orNull
    when (targetArch) {
        "amd64" -> {
            runtimeOnly("club.minnced:jdave-native-linux-x86-64:0.1.8")
            runtimeOnly("club.minnced:udpqueue-native-linux-x86-64:0.2.12")
        }
        "arm64" -> {
            runtimeOnly("club.minnced:jdave-native-linux-aarch64:0.1.8")
            runtimeOnly("club.minnced:udpqueue-native-linux-aarch64:0.2.12")
        }
        else -> {
            runtimeOnly("club.minnced:jdave-native-linux-x86-64:0.1.8")
            runtimeOnly("club.minnced:jdave-native-linux-aarch64:0.1.8")
            runtimeOnly("club.minnced:jdave-native-win-x86-64:0.1.8")
            runtimeOnly("club.minnced:jdave-native-darwin:0.1.8")
            runtimeOnly("club.minnced:udpqueue-native-linux-x86-64:0.2.12")
            runtimeOnly("club.minnced:udpqueue-native-linux-x86:0.2.12")
            runtimeOnly("club.minnced:udpqueue-native-linux-aarch64:0.2.12")
            runtimeOnly("club.minnced:udpqueue-native-linux-arm:0.2.12")
            runtimeOnly("club.minnced:udpqueue-native-linux-musl-x86-64:0.2.12")
            runtimeOnly("club.minnced:udpqueue-native-linux-musl-aarch64:0.2.12")
            runtimeOnly("club.minnced:udpqueue-native-win-x86-64:0.2.12")
            runtimeOnly("club.minnced:udpqueue-native-win-x86:0.2.12")
            runtimeOnly("club.minnced:udpqueue-native-darwin:0.2.12")
        }
    }
    implementation("com.github.topi314.lavasrc:lavasrc:4.8.3")
    implementation("com.github.topi314.lavasrc:lavasrc-protocol:4.8.3")
    implementation("com.github.topi314.lavalyrics:lavalyrics:1.1.0")
    implementation("dev.arbjerg:lavaplayer:2.2.7")
    // implementation("dev.lavalink.youtube:v2:1.18.2")
    implementation("dev.lavalink.youtube:v2:2be8e542d3f6f178e048dca565892684c2e40177-SNAPSHOT")
    implementation("net.dv8tion:JDA:6.5.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    implementation("org.slf4j:slf4j-simple:2.0.17")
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

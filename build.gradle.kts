import org.gradle.jvm.toolchain.JavaLanguageVersion

plugins {
    id("java")
}

group = "dev.flags.nationality"
version = "1.0.0"

java {
    toolchain {
        // Paper 26.3 is built against Java 25. Point this at a JDK 25 (or newer) install.
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
}

dependencies {
    // Server API only — never shaded into the jar.
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    // Optional integration; the plugin runs fine without PlaceholderAPI installed.
    compileOnly("me.clip:placeholderapi:2.11.6")
}

tasks.compileJava {
    options.encoding = "UTF-8"
}

tasks.processResources {
    val props = mapOf("version" to version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.jar {
    archiveBaseName.set("NationalityFlags")
}

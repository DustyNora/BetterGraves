plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

group = "com.dustynora"
version = "1.0.0"
description = "Reliable, recoverable graves for Bukkit-compatible Minecraft servers"

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(21)) }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://repo.codemc.org/repository/maven-public/")
    maven("https://jitpack.io")
    maven("https://repo.tcoded.com/releases")
}

dependencies {
    implementation("com.tcoded:FoliaLib:0.5.1")
    implementation("com.mysql:mysql-connector-j:9.7.0")
    implementation("com.zaxxer:HikariCP:7.1.0")

    compileOnly("org.spigotmc:spigot-api:1.21-R0.1-SNAPSHOT")
    compileOnly("me.chancesd.pvpmanager:pvpmanager:4.0.30")
    compileOnly("com.github.Slimefun:Slimefun4:latest.integration")
    compileOnly("de.tr7zw:item-nbt-api-plugin:2.16.1")

    compileOnly("org.projectlombok:lombok:1.18.48")
    annotationProcessor("org.projectlombok:lombok:1.18.48")

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testImplementation("org.mockito:mockito-core:5.15.2")
    testImplementation("org.spigotmc:spigot-api:1.21-R0.1-SNAPSHOT")
    testImplementation("me.chancesd.pvpmanager:pvpmanager:4.0.30")
    testImplementation("com.github.Slimefun:Slimefun4:latest.integration")
    testImplementation("de.tr7zw:item-nbt-api-plugin:2.16.1")
    testImplementation("com.tcoded:FoliaLib:0.5.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}

tasks.test { useJUnitPlatform() }

tasks.processResources {
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand(mapOf("project" to mapOf("name" to "BetterGraves", "version" to project.version.toString())))
    }
}

tasks.jar { archiveClassifier.set("plain") }

tasks.shadowJar {
    archiveClassifier.set("")
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
    relocate("com.tcoded.folialib", "com.dustynora.bettergraves.lib.folialib")
    relocate("com.mysql", "com.dustynora.bettergraves.lib.mysql")
    relocate("com.zaxxer.hikari", "com.dustynora.bettergraves.lib.hikari")
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
}

tasks.build { dependsOn(tasks.shadowJar) }

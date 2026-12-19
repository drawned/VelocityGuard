plugins {
    java
    id("com.gradleup.shadow") version "9.3.1"
}

group = "me.drawn.velocityguard"
version = "1.0.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
    // Official Velocity repository (PaperMC)
    maven("https://repo.papermc.io/repository/maven-public/")
}

val velocityVersion = "4.4.1"

dependencies {
    compileOnly("com.velocitypowered:velocity-api:$velocityVersion")
    compileOnly("com.google.guava:guava:33.8.0-jre")
    compileOnly("org.yaml:snakeyaml:2.7")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filesMatching("velocity-plugin.json") {
        expand(props)
    }
}

tasks.shadowJar {
    archiveClassifier.set("")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

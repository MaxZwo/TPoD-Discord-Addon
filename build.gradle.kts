plugins {
    java
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
}
version = file("src/main/resources/plugin.yml").readLines().first { it.startsWith("version:") }.substringAfter(":").trim()
repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}
dependencies {
    paperweight.paperDevBundle("26.3.build.+")
    compileOnly(files("libs/DiscordSRV.jar"))
}
java.toolchain.languageVersion.set(JavaLanguageVersion.of(26))
tasks.compileJava {
    options.encoding = "UTF-8"
    options.release.set(25)
}
tasks.jar {
    archiveFileName.set("TPoD-Discord-Addon-${project.version}.jar")
    from("src/main/java") {
        include("**/*.java")
        into("META-INF/tpod-discord-source")
    }
}

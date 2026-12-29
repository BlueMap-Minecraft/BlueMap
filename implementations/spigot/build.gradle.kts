plugins {
    bluemap.implementation
    bluemap.modrinth
}

val supportedMinecraftVersions = listOf(
    "26.1", "26.1.1", "26.1.2",
    "26.2",
    "26.3",
    "26.4", "26.4.1"
)

val apiVersion = "1.16"
val spigotVersion = "1.16.5-R0.1-SNAPSHOT"

dependencies {
    api ( project( ":common" ) ) {
        exclude( group = "com.google.code.gson", module = "gson" )
    }

    api ( libs.adventure.gson ) {
        exclude ( group = "com.google.code.gson", module = "gson" )
    }

    shadow ( "org.spigotmc:spigot-api:$spigotVersion" )
    api ( libs.bstats.bukkit )
}

tasks.shadowJar {

    // adventure
    relocate ("net.kyori", "de.bluecolored.shadow.adventure")

    // airlift
    relocate ("io.airlift", "de.bluecolored.shadow.airlift")

    // caffeine
    relocate ("com.github.benmanes.caffeine", "de.bluecolored.shadow.caffeine")
    relocate ("org.checkerframework", "de.bluecolored.shadow.checkerframework")
    relocate ("com.google.errorprone", "de.bluecolored.shadow.errorprone")

    // dbcp2
    relocate ("org.apache.commons", "de.bluecolored.shadow.apache.commons")

    // configurate
    relocate ("org.spongepowered.configurate", "de.bluecolored.shadow.configurate")
    relocate ("com.typesafe.config", "de.bluecolored.shadow.typesafe.config")
    relocate ("io.leangen.geantyref", "de.bluecolored.shadow.geantyref")

    // lz4
    relocate ("net.jpountz", "de.bluecolored.shadow.jpountz")

    // bstats
    relocate ("org.bstats", "de.bluecolored.shadow.bstats")

    // not correctly relocated and not needed -> exclude
    exclude(
        "META-INF/services/net.kyori.adventure*",
        "META-INF/services/org.spongepowered.configurate*"
    )

}

tasks.processResources {
    from("src/main/resources") {
        include("plugin.yml")
        duplicatesStrategy = DuplicatesStrategy.INCLUDE

        expand (
            "version" to project.version,
            "api_version" to apiVersion,
        )
    }
}

modrinth {
    loaders.addAll("spigot")
    gameVersions.addAll(supportedMinecraftVersions)
}

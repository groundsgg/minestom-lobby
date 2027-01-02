rootProject.name = "minestom-lobby"

pluginManagement {
    repositories {
        mavenLocal()
        maven {
            url = uri("https://maven.pkg.github.com/groundsgg/*")
            credentials {
                username = providers.gradleProperty("github.user").get()
                password = providers.gradleProperty("github.token").get()
            }
            authentication { create<org.gradle.authentication.http.BasicAuthentication>("basic") }
        }
        gradlePluginPortal()
    }
}

// Licensed model inputs stay outside this repository and public Maven artifacts.
// Scene and every other dependency continue to resolve from their pinned releases.
providers.gradleProperty("npcResourcepacksDirectory").orNull?.let { directory ->
    require(providers.gradleProperty("npcSourceDirectory").isPresent) {
        "Private NPC builds require -PnpcSourceDirectory"
    }
    require(providers.gradleProperty("npcAddonZip").isPresent) {
        "Private NPC builds require -PnpcAddonZip"
    }
    includeBuild(file(directory)) {
        dependencySubstitution {
            substitute(module("gg.grounds:resourcepacks-catalog"))
                .using(project(":resourcepacks-catalog"))
        }
    }
}

// Preserve the accepted Stage announcement-ownership implementation until its release.
providers.gradleProperty("npcLobbySourceDirectory").orNull?.let { directory ->
    require(providers.gradleProperty("npcResourcepacksDirectory").isPresent) {
        "Pinned Lobby sources belong to the private NPC distribution"
    }
    includeBuild(file(directory)) {
        dependencySubstitution {
            substitute(module("gg.grounds:plugin-lobby-minestom")).using(project(":minestom"))
            substitute(module("gg.grounds:plugin-lobby-scene-catalog"))
                .using(project(":scene-catalog"))
        }
    }
}

// Local qualification uses the exact reviewed sources before the library release exists.
providers.gradleProperty("lodSourceDirectory").orNull?.let { directory ->
    includeBuild(file(directory)) {
        dependencySubstitution {
            substitute(module("gg.grounds:service-maps-lod-runtime")).using(project(":lod-runtime"))
            substitute(module("gg.grounds:service-maps-lod-format")).using(project(":lod-format"))
        }
    }
}

// Qualify the menu and the host together before the next published lobby runtime.
providers.gradleProperty("compassSources").orNull?.let { root ->
    includeBuild(file("$root/library-gui"))
    includeBuild(file("$root/plugin-lobby")) {
        dependencySubstitution {
            substitute(module("gg.grounds:plugin-lobby-minestom")).using(project(":minestom"))
            substitute(module("gg.grounds:plugin-lobby-scene-catalog"))
                .using(project(":scene-catalog"))
        }
    }
}

providers.gradleProperty("spielehubPlayerSources").orNull?.let { root ->
    includeBuild(file(root)) {
        dependencySubstitution {
            substitute(module("gg.grounds:plugin-player-common")).using(project(":common"))
            substitute(module("gg.grounds:plugin-player-minestom")).using(project(":minestom"))
        }
    }
}

// Exercise the wardrobe against the matching plugin sources before package publication.
providers.gradleProperty("cosmeticsSources").orNull?.let { root ->
    includeBuild(file("$root/plugin-lobby")) {
        dependencySubstitution {
            substitute(module("gg.grounds:plugin-lobby-minestom")).using(project(":minestom"))
            substitute(module("gg.grounds:plugin-lobby-scene-catalog"))
                .using(project(":scene-catalog"))
        }
    }
    includeBuild(file("$root/plugin-coins")) {
        dependencySubstitution {
            substitute(module("gg.grounds:plugin-coins-common")).using(project(":common"))
        }
    }
}

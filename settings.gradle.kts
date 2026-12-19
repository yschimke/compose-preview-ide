pluginManagement {
  repositories {
    google {
      mavenContent {
        includeGroupAndSubgroups("androidx")
        includeGroupAndSubgroups("com.android")
        includeGroupAndSubgroups("com.google")
      }
    }
    gradlePluginPortal()
    mavenCentral()
  }
}

rootProject.name = "compose-preview-ide"

// Compose Preview Simulator ships as its own plugin; it has no UI Builder or Compose dependency.
include(":simulator")

// The frontend host is a pinned source dependency, not a published Maven library. An explicit
// local override supports coordinated edits; normal CI and releases use the recorded commit.
val uiBuilderDirectory =
  file(providers.gradleProperty("composeUiBuilderDir").orElse(".upstream/compose-ui-builder").get())

require(uiBuilderDirectory.resolve("settings.gradle.kts").isFile) {
  "Run ./scripts/checkout-ui-builder.sh first, or set -PcomposeUiBuilderDir=<checkout>."
}

// Target IntelliJ Platform 262.10968.63 (IntelliJ IDEA 2026.2.3 / Android Studio Rabbit 2 & 3)
// bundles Compose Multiplatform 1.12.x (Jewel 0.41). Because the plugin ZIP excludes Compose and
// Skiko and runs on the IDE's bundled runtime, both this plugin and the included compose-ui-builder
// JVM modules must compile against the 1.12 ABI even when compose-ui-builder's standalone
// web/desktop
// targets move ahead to 1.13+. Raise these once every supported IDE (including Android Studio)
// ships the newer Compose runtime and `installedPluginSmoke` passes against it.
val ideComposeMultiplatform = "1.12.2"
val ideMaterial3Compose = "1.12.0-alpha03"
val ideWearCmpPort = "1.7.1-cmp02"

System.setProperty("composeUiBuilder.composeMultiplatformOverride", ideComposeMultiplatform)

System.setProperty("composeUiBuilder.material3ComposeOverride", ideMaterial3Compose)

System.setProperty("composeUiBuilder.wearcmpPortOverride", ideWearCmpPort)

// Compiler and IntelliJ build-tool versions come from the same pin as the editor; Compose library
// versions are aligned to the target IDE platform's bundled runtime above.
dependencyResolutionManagement {
  versionCatalogs {
    create("libs") {
      from(files(uiBuilderDirectory.resolve("gradle/libs.versions.toml")))
      version("compose-multiplatform", ideComposeMultiplatform)
      version("material3-compose", ideMaterial3Compose)
      version("wearcmp-port", ideWearCmpPort)
    }
  }
}

includeBuild(uiBuilderDirectory) {
  dependencySubstitution {
    substitute(module("ee.schimke.composeai:compose-preview-ui-builder-host-jvm"))
      .using(project(":ui-builder-host-jvm"))
    substitute(module("ee.schimke.composeai:compose-preview-ui-builder-export"))
      .using(project(":ui-builder-export"))
  }
}

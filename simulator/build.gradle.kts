import org.jetbrains.intellij.platform.gradle.tasks.PublishPluginTask

// The root project applies these plugins with their catalog versions, so they are already on the
// build classpath here.
plugins {
  id("com.ncorti.ktfmt.gradle")
  id("org.jetbrains.kotlin.jvm")
  id("org.jetbrains.intellij.platform")
  id("de.infix.testBalloon")
}

ktfmt { googleStyle() }

kotlin { jvmToolchain(libs.versions.java.ui.builder.get().toInt()) }

// One release version covers every plugin in this repository.
version = rootProject.version

repositories {
  mavenCentral()
  intellijPlatform { defaultRepositories() }
}

dependencies {
  testImplementation(platform(libs.junit.bom))
  testImplementation(kotlin("test"))
  testImplementation(libs.testballoon.framework.core)

  intellijPlatform {
    intellijIdea("2026.2.3")
    // Compile-only against the matching Marketplace Android plugin so the optional
    // `compose-preview-simulator-android.xml` descriptor can register a DeviceProvisionerPlugin in
    // Android Studio while keeping the plugin loadable in IntelliJ IDEA without the Android plugin.
    compatiblePlugin("org.jetbrains.android")
  }
}

intellijPlatform {
  pluginConfiguration {
    name = "Compose Preview Simulator"
    version = project.version.toString()
    ideaVersion {
      // The same platform line the UI Builder is smoke-tested on. This plugin carries no Compose,
      // so the range can widen once installed-plugin smoke covers an older Android Studio.
      sinceBuild = "262.10968.63"
      untilBuild = "262.*"
    }
  }
  publishing {
    token = providers.environmentVariable("JETBRAINS_MARKETPLACE_TOKEN")
    channels =
      providers
        .environmentVariable("JETBRAINS_MARKETPLACE_CHANNEL")
        .map { listOf(it) }
        .orElse(listOf("default"))
  }
}

tasks.named<Zip>("buildPlugin") {
  archiveBaseName.set("compose-preview-simulator-intellij-plugin")
  archiveVersion.set(project.version.toString())
}

// See the root build: release CI publishes the verified ZIP rather than rebuilding it.
providers.gradleProperty("marketplaceDir").orNull?.let { dir ->
  tasks.named<PublishPluginTask>("publishPlugin") {
    archiveFiles.setFrom(
      file(dir).resolve("compose-preview-simulator-intellij-plugin-${project.version}.zip"),
    )
    setDependsOn(emptyList<Any>())
  }
}

tasks.named<Test>("test") { useJUnitPlatform() }

tasks.named("check") { dependsOn("verifyPluginStructure") }

import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.PublishPluginTask

plugins {
  alias(libs.plugins.ktfmt)
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.intellij.platform)
}

ktfmt { googleStyle() }

kotlin { jvmToolchain(libs.versions.java.ui.builder.get().toInt()) }

val integrationTestSourceSet =
  sourceSets.create("integrationTest") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
  }

configurations.getByName("integrationTestImplementation") {
  extendsFrom(configurations.testImplementation.get())
}

// This repository owns the plugin version independently of its pinned UI Builder source.
// CI supplies the release version; local builds use the next-patch snapshot.
version =
  providers.environmentVariable("PLUGIN_VERSION").orNull
    ?: run {
      val manifest = rootDir.resolve(".release-please-manifest.json").readText()
      val current = Regex(""""\.":\s*"([^"]+)"""").find(manifest)!!.groupValues[1]
      val (major, minor, patch) = current.split(".").map { it.toInt() }
      "$major.$minor.${patch + 1}-SNAPSHOT"
    }

repositories {
  google()
  mavenCentral()
  // The IntelliJ Gradle plugin resolves its sandbox from project repositories, so it cannot inherit
  // the root's group-fenced port repository. This is repository metadata, not a port declaration:
  // the port remains declared only by :ui-builder, where the canvas uses it.
  maven("https://raw.githubusercontent.com/yschimke/wear-m3-catalog-out/wear-compose-cmp-maven/") {
    content { includeGroup("ee.schimke.wearcmp") }
  }
  intellijPlatform { defaultRepositories() }
}

dependencies {
  implementation("ee.schimke.composeai:compose-preview-ui-builder-host-jvm:source") {
    // Jewel and the IDE own these classes. Shipping the desktop host's copies creates two Compose
    // runtimes and two native Skiko loaders in one process; keep only libraries above that layer.
    exclude(group = "androidx.compose.runtime")
    exclude(group = "org.jetbrains.compose.animation")
    exclude(group = "org.jetbrains.compose.foundation")
    exclude(group = "org.jetbrains.compose.runtime")
    exclude(group = "org.jetbrains.compose.ui")
    exclude(group = "org.jetbrains.skiko")
  }
  // Compile the @Composable tool-window lambda against the same API the platform bundles. Keeping
  // this compile-only avoids shipping a second Compose runtime inside the plugin.
  compileOnly("org.jetbrains.compose.runtime:runtime:${libs.versions.compose.multiplatform.get()}")
  // Material 3's desktop variant loads this at runtime (for example, SearchBar calls its
  // PredictiveBackHandler). IntelliJ's Compose foundation module does not include it. Keep its
  // transitive Compose runtime/UI dependencies out of the ZIP: those must stay supplied by the
  // platform, or the plugin would load a second Compose runtime and Skiko native library.
  implementation(
    "org.jetbrains.compose.ui:ui-backhandler-desktop:${libs.versions.compose.multiplatform.get()}",
  ) {
    exclude(group = "androidx.compose.runtime")
    exclude(group = "org.jetbrains.compose.runtime")
    exclude(group = "org.jetbrains.compose.ui")
  }
  testImplementation(kotlin("test"))
  // The Compose compiler plugin runs on every source set and refuses one without the runtime.
  testCompileOnly(
    "org.jetbrains.compose.runtime:runtime:${libs.versions.compose.multiplatform.get()}",
  )
  add("integrationTestImplementation", "org.junit.jupiter:junit-jupiter:6.1.3")
  add("integrationTestImplementation", "org.kodein.di:kodein-di-jvm:7.33.0")
  // Starter calls TeamCityReporter even under NoCIServer, but its published Gradle metadata omits
  // the service-message classes that reporter loads at runtime.
  add("integrationTestRuntimeOnly", "org.jetbrains.teamcity:serviceMessages:2024.07")
  add("integrationTestImplementation", libs.kotlinx.coroutines.core)
  add(
    "integrationTestCompileOnly",
    "org.jetbrains.compose.runtime:runtime:${libs.versions.compose.multiplatform.get()}",
  )

  intellijPlatform {
    // IntelliJ uses one unified distribution from the 253 platform onward.
    intellijIdea("2026.2.3")
    bundledModule("intellij.platform.jewel.foundation")
    bundledModule("intellij.platform.jewel.ui")
    bundledModule("intellij.platform.jewel.ideLafBridge")
    bundledModule("intellij.libraries.compose.foundation.desktop")
    bundledModule("intellij.libraries.skiko")
    bundledPlugin("com.intellij.modules.json")
    bundledModule("intellij.json.structureView")
    testFramework(TestFrameworkType.Starter, configurationName = "integrationTestImplementation")
  }
}

intellijPlatform {
  pluginConfiguration {
    // Display name only; the plugin ID stays `ee.schimke.composeai.ui-builder-poc` so existing
    // installations and the Marketplace listing keep updating in place.
    name = "Compose UI Builder"
    version = project.version.toString()
    ideaVersion {
      sinceBuild = "262.10968.63"
      // Pinned to the platform line the plugin is built and smoke-tested against. The ZIP carries
      // no Compose or Skiko of its own (see the excludes above): the editor, compiled against this
      // repository's Compose Multiplatform, runs on whatever Compose the IDE bundles. An open-ended
      // range would let a future IDE with a binary-incompatible Compose install it anyway. Widen
      // this when `installedPluginSmoke` has passed against the next line.
      untilBuild = "262.*"
    }
  }
  // Release CI supplies the token from the `jetbrains-marketplace` environment. JetBrains
  // Marketplace signs every accepted upload, so no author signing key is configured here.
  publishing {
    token = providers.environmentVariable("JETBRAINS_MARKETPLACE_TOKEN")
    channels =
      providers
        .environmentVariable("JETBRAINS_MARKETPLACE_CHANNEL")
        .map { listOf(it) }
        .orElse(listOf("default"))
  }
}

// Release CI uploads the exact ZIP it already verified and smoke-tested instead of a rebuild.
// `marketplaceDir` holds every release ZIP; each plugin project publishes the one it names.
providers.gradleProperty("marketplaceDir").orNull?.let { dir ->
  tasks.named<PublishPluginTask>("publishPlugin") {
    archiveFiles.setFrom(
      file(dir).resolve("compose-ui-builder-intellij-plugin-${project.version}.zip"),
    )
    // The plugin also wires an explicit build/sign dependency; drop it with the default archive.
    setDependsOn(emptyList<Any>())
  }
}

tasks.named<Zip>("buildPlugin") {
  archiveBaseName.set("compose-ui-builder-intellij-plugin")
  archiveVersion.set(project.version.toString())
}

intellijPlatformTesting.testIdeUi.register("installedPluginSmoke") {
  task {
    dependsOn(tasks.named("buildPlugin"), ":simulator:buildPlugin")
    testClassesDirs = integrationTestSourceSet.output.classesDirs
    classpath = integrationTestSourceSet.runtimeClasspath
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
    useJUnitPlatform { excludeEngines("junit-vintage") }
    systemProperty(
      "path.to.build.plugin",
      tasks.named<Zip>("buildPlugin").flatMap { it.archiveFile }.get().asFile.absolutePath,
    )
    // Installed beside the UI Builder so both release ZIPs load together in each supported IDE.
    systemProperty(
      "path.to.simulator.plugin",
      rootDir
        .resolve(
          "simulator/build/distributions/compose-preview-simulator-intellij-plugin-${project.version}.zip",
        )
        .absolutePath,
    )
    systemProperty(
      "ui.builder.smoke.project",
      layout.projectDirectory
        .dir("src/integrationTest/resources/smoke-project")
        .asFile
        .absolutePath,
    )
    systemProperty(
      "ui.builder.smoke.ide",
      providers.systemProperty("ui.builder.smoke.ide").getOrElse("all"),
    )
  }
}

tasks.named<Test>("test") { useJUnitPlatform() }

// Use the exact schemas packaged by the pinned export module, including its canonical IDs.
// Resolving an artifact keeps the producer's task dependency across the composite-build boundary.
val protocolSchemas by configurations.creating {
  isCanBeConsumed = false
  isCanBeResolved = true
  isTransitive = false
  attributes {
    attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
    attribute(
      org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType.attribute,
      org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType.jvm,
    )
  }
}

dependencies { protocolSchemas("ee.schimke.composeai:compose-preview-ui-builder-export:source") }

abstract class ExtractPluginSchemas : DefaultTask() {
  @get:Classpath abstract val protocolJars: ConfigurableFileCollection
  @get:OutputDirectory abstract val outputDirectory: DirectoryProperty
  @get:Inject abstract val archives: ArchiveOperations
  @get:Inject abstract val files: FileSystemOperations

  @TaskAction
  fun extract() {
    files.sync {
      from(protocolJars.map { archives.zipTree(it) })
      include("schemas/*.json")
      into(outputDirectory)
    }
  }
}

val extractPluginSchemas =
  tasks.register<ExtractPluginSchemas>("extractPluginSchemas") {
    protocolJars.from(protocolSchemas)
    outputDirectory.set(layout.buildDirectory.dir("generated/protocolSchemas"))
  }

tasks.named<ProcessResources>("processResources") {
  from(extractPluginSchemas.flatMap { it.outputDirectory })
}

// `check` must validate the installed archive's descriptor, not only compile against bundled IDE
// modules. That catches a misspelled or unavailable runtime module before a release ZIP is
// uploaded.
tasks.named("check") { dependsOn("verifyPluginStructure") }

// Script formatting must not traverse the separately owned pinned source checkout.
tasks.withType<com.ncorti.ktfmt.gradle.tasks.KtfmtBaseTask>().configureEach {
  exclude(".upstream/**", "build/**", ".gradle/**", ".intellijPlatform/**")
}

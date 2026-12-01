package ee.schimke.composeai.uibuilder.intellij

import com.intellij.driver.sdk.invokeAction
import com.intellij.driver.sdk.ui.ui
import com.intellij.driver.sdk.waitFor
import com.intellij.driver.sdk.waitForIndicators
import com.intellij.ide.starter.ci.CIServer
import com.intellij.ide.starter.ci.NoCIServer
import com.intellij.ide.starter.di.di
import com.intellij.ide.starter.driver.engine.runIdeWithDriver
import com.intellij.ide.starter.models.IdeInfo
import com.intellij.ide.starter.models.TestCase
import com.intellij.ide.starter.plugins.PluginConfigurator
import com.intellij.ide.starter.project.LocalProjectInfo
import com.intellij.ide.starter.runner.Starter
import com.intellij.platform.testFramework.teamCity.TeamCityReporter.SyntheticTestKind
import com.intellij.tools.ide.starter.product.android.studio.AndroidStudio
import com.intellij.tools.ide.starter.product.idea.ultimate.IdeaUltimate
import java.nio.file.Path
import kotlin.io.path.absolute
import kotlin.io.path.createDirectories
import kotlin.io.path.isRegularFile
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.minutes
import org.junit.jupiter.api.Test
import org.kodein.di.DI
import org.kodein.di.bindSingleton

/** Launches the packaged ZIPs in the two IDE products the release claims to support. */
class InstalledPluginSmokeTest {
  init {
    di = DI {
      extend(di)
      bindSingleton<CIServer>(overrides = true) {
        object : CIServer by NoCIServer {
          override fun reportTestFailure(
            testName: String,
            message: String,
            details: String,
            linkToLogs: String?,
            kind: SyntheticTestKind,
            generifyTestName: Boolean,
          ) {
            throw AssertionError("$testName failed inside the installed IDE: $message\n$details")
          }
        }
      }
    }
  }

  @Test
  fun `installed plugin opens a uid design and its tool window`() {
    when (System.getProperty("ui.builder.smoke.ide", "all")) {
      "intellij" ->
        smoke(IdeInfo.IdeaUltimate, buildNumber = "262.10968.63", name = "intellij-idea")
      "android-studio" ->
        smoke(
          androidStudio(),
          name = "android-studio",
        )
      "all" -> {
        smoke(IdeInfo.IdeaUltimate, buildNumber = "262.10968.63", name = "intellij-idea")
        smoke(
          androidStudio(),
          name = "android-studio",
        )
      }
      else -> error("unknown ui.builder.smoke.ide")
    }
  }

  // AndroidInstaller calls this field buildNumber but resolves it against the Android Studio
  // release version in JetBrains' maintained release list.
  private fun androidStudio(): IdeInfo = IdeInfo.AndroidStudio.copy(buildNumber = "2026.2.2.3")

  private fun smoke(
    ide: IdeInfo,
    buildNumber: String? = null,
    name: String,
  ) {
    val plugin = Path.of(requireNotNull(System.getProperty("path.to.build.plugin"))).absolute()
    val simulatorPlugin =
      Path.of(requireNotNull(System.getProperty("path.to.simulator.plugin"))).absolute()
    // Starter skips a missing archive silently, which would leave a plugin untested.
    for (archive in listOf(plugin, simulatorPlugin)) {
      check(archive.isRegularFile()) { "Missing plugin archive $archive" }
    }
    val project = Path.of(requireNotNull(System.getProperty("ui.builder.smoke.project"))).absolute()
    var testCase = TestCase(ide, LocalProjectInfo(project))
    buildNumber?.let { testCase = testCase.withBuildNumber(it) }
    Starter.newContext(
        testName = "installed-plugin-$name",
        testCase = testCase,
      )
      .apply {
        // Both release ZIPs load together, as users install them. The simulator registers its
        // Android Studio device provisioner at startup, so a broken descriptor fails here.
        PluginConfigurator(this).installPluginFromPath(plugin)
        PluginConfigurator(this).installPluginFromPath(simulatorPlugin)
        // Use a bundled theme explicitly: the 262 default Islands theme can temporarily lose
        // its editor scheme during startup plugin reloads on a fresh profile.
        paths.configDir
          .resolve("options")
          .createDirectories()
          .resolve("laf.xml")
          .writeText(
            """
            |<application><component name="LafManager" autodetect="false">
            |<laf themeId="Darcula" />
            |</component></application>
            """
              .trimMargin(),
          )
        if (name == "intellij-idea") {
          // InitialConfigImportState recognizes this as an existing profile. Avoid automatic
          // first-run trial activation reloading modules while the smoke test opens its project.
          paths.configDir.resolve("options/ide.general.xml").writeText("<application />")
        }
        applyVMOptionsPatch {
          addSystemProperty("idea.trust.all.projects", true)
          addSystemProperty("ide.show.tips.on.startup.default.value", false)
          // Android Studio has its own consent dialog, separate from JetBrains startup dialogs.
          // Without this test-only switch it blocks project opening on a fresh CI profile.
          // ConsentDialog leaves analytics opted out when the dialog is suppressed.
          addSystemProperty("disable.android.analytics.consent.dialog", true)
        }
      }
      .runIdeWithDriver()
      .useDriverAndCloseIde {
        if (name == "android-studio") {
          // Fresh Studio profiles offer Google sign-in after opening the project. Choosing the
          // offline path lets its startup task finish without a Google account or credentials.
          val skipSignIn = ui.x("//div[@text='Skip for now']")
          waitFor("Android Studio first-run sign-in", 1.minutes) { skipSignIn.present() }
          skipSignIn.click()
        }
        waitForIndicators(5.minutes)
        invokeAction("ActivateComposeUIBuilderToolWindow")
        waitForIndicators(2.minutes)
        // The tool window no longer opens an editor by itself; open the Material 3 one through its
        // registered action, which is what draws the editor on the IDE's own Compose.
        invokeAction("ComposeUiBuilder.OpenM3Editor")
        waitForIndicators(2.minutes)
      }
  }
}

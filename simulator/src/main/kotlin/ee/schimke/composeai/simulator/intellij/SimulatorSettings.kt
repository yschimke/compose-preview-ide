package ee.schimke.composeai.simulator.intellij

import com.intellij.ide.util.PropertiesComponent
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.dsl.builder.COLUMNS_LARGE
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.columns
import com.intellij.ui.dsl.builder.panel

/** The group `plugin.xml` registers; a person can mute or re-style it under Notifications. */
private const val NOTIFICATION_GROUP = "Compose Preview Simulator"

internal fun notifySimulator(
  project: Project,
  content: String,
  type: NotificationType = NotificationType.INFORMATION,
) {
  NotificationGroupManager.getInstance()
    .getNotificationGroup(NOTIFICATION_GROUP)
    .createNotification("Compose Preview Simulator", content, type)
    .notify(project)
}

/** Application settings, stored where every project reads them. */
internal object SimulatorSettings {
  // Unchanged from when the simulator shipped inside the UI Builder plugin, so an existing
  // application-level value carries over to this plugin.
  private const val CLI_EXECUTABLE_PROPERTY = "compose.preview.cli.executable"

  /**
   * Path or command name of the `compose-preview` CLI that launches simulators. Blank falls back to
   * `COMPOSE_PREVIEW_CLI`, then `"compose-preview"` on `PATH`.
   */
  var composePreviewCli: String
    get() = PropertiesComponent.getInstance().getValue(CLI_EXECUTABLE_PROPERTY)?.trim().orEmpty()
    set(value) {
      PropertiesComponent.getInstance().setValue(CLI_EXECUTABLE_PROPERTY, value.trim())
    }

  /** Effective CLI executable path, honoring IDE settings, `COMPOSE_PREVIEW_CLI`, then `PATH`. */
  fun resolveComposePreviewCli(): String = composePreviewCli.ifBlank {
    System.getenv("COMPOSE_PREVIEW_CLI")?.trim().orEmpty().ifBlank { "compose-preview" }
  }
}

/** Settings › Tools › Compose Preview Simulator. */
internal class SimulatorConfigurable : BoundConfigurable("Compose Preview Simulator") {
  override fun createPanel(): DialogPanel = panel {
    row("compose-preview CLI:") {
      textField()
        .bindText(SimulatorSettings::composePreviewCli)
        .columns(COLUMNS_LARGE)
        .comment(
          "Optional path to the compose-preview CLI that launches simulators " +
            "(blank uses COMPOSE_PREVIEW_CLI or compose-preview on PATH).",
        )
    }
  }
}

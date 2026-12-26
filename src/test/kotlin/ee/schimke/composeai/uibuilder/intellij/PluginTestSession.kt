package ee.schimke.composeai.uibuilder.intellij

import de.infix.testBalloon.framework.core.TestSession
import de.infix.testBalloon.framework.core.testScope

/**
 * Runs the tests without TestBalloon's `TestScope`. IntelliJ's own coroutines library comes first
 * on this module's test classpath, and lacks a function that kotlinx-coroutines-test calls to start
 * one.
 */
class PluginTestSession :
  TestSession(testConfig = DefaultConfiguration.testScope(isEnabled = false))

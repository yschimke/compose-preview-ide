package ee.schimke.composeai.uibuilder.intellij

import de.infix.testBalloon.framework.core.testSuite
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull

val UiBuilderDesignSnifferTest by testSuite {
  test("production schemas are recognized even after the embedded design") {
    val text =
      """{"design":{"schema":"compose-ui-builder-document/v1"},"schema":"compose-ui-builder-production/v1"}"""
    assertEquals(true, isProductionDesignSource(text))
    val late =
      "{\"padding\":\"" +
        "x".repeat(DESIGN_HEADER_SNIFF_BYTES * 3) +
        "\",\"schema\":\"compose-ui-builder-production/v1\"}"
    assertEquals("compose-ui-builder-production/v1", scanForDesignSchema(late.byteInputStream()))
  }

  test("reads the declared schema") {
    assertEquals(
      "compose-ui-builder-document/v1",
      sniffDesignSchema("""{ "schema" : "compose-ui-builder-document/v1", "id": "d" }"""),
    )
  }

  test("ignores ordinary json") {
    assertNull(sniffDesignSchema("""{ "name": "app", "version": "1.0.0" }"""))
  }

  test("recognises the checked in smoke design within the window") {
    val head =
      File("src/integrationTest/resources/smoke-project/smoke.uid")
        .readBytes()
        .take(DESIGN_HEADER_SNIFF_BYTES)
        .toByteArray()
        .decodeToString()

    assertEquals("compose-ui-builder-document/v1-candidate", sniffDesignSchema(head))
  }

  test("a future home kind does not prevent the plugin from opening the design") {
    val text =
      File("src/integrationTest/resources/smoke-project/smoke.uid")
        .readText()
        .replaceFirst("{", """{"home":{"kind":"workspace","id":"future"},""")

    val document = decodeProjectDesign(text)

    assertEquals("installed-plugin-smoke", document.id)
    assertNull(document.home)
  }

  test("finds a schema declared past the head window") {
    // Key order means nothing in JSON: a valid design may carry its `schema` after 4 KiB of nodes.
    val late =
      "{ \"nodes\": \"" +
        "x".repeat(DESIGN_HEADER_SNIFF_BYTES * 3) +
        "\", " +
        "\"schema\": \"compose-ui-builder-document/v1\" }"

    assertNull(sniffDesignSchema(late.take(DESIGN_HEADER_SNIFF_BYTES)))
    assertEquals(
      "compose-ui-builder-document/v1",
      scanForDesignSchema(late.byteInputStream()),
    )
  }

  test("finds a declaration split across read chunks") {
    // Placed to straddle the scanner's 64 KiB chunk boundary.
    val padding = "y".repeat(64 * 1024 - 10)
    val text = "{ \"a\": \"$padding\", \"schema\": \"compose-ui-builder-document/v1\" }"

    assertEquals("compose-ui-builder-document/v1", scanForDesignSchema(text.byteInputStream()))
  }

  test("an unrelated schema key does not claim a file") {
    val text = "{ \"schema\": \"https://json.schemastore.org/package\", \"name\": \"app\" }"

    assertNull(scanForDesignSchema(text.byteInputStream()))
  }

  test("the scan stops at its limit") {
    val text = "z".repeat(1024) + "\"schema\": \"compose-ui-builder-document/v1\""

    assertNull(scanForDesignSchema(text.byteInputStream(), limit = 512))
  }

  test("a nested schema near the head does not hide the root one later") {
    val text =
      "{ \"assets\": { \"schema\": \"https://example.com/asset\" }, \"nodes\": \"" +
        "n".repeat(DESIGN_HEADER_SNIFF_BYTES) +
        "\", \"schema\": \"compose-ui-builder-document/v1\" }"

    // The head alone reports the unrelated value, which is why the caller only trusts a UI
    // Builder one there and scans on otherwise.
    assertEquals(
      "https://example.com/asset",
      sniffDesignSchema(text.take(DESIGN_HEADER_SNIFF_BYTES)),
    )
    assertEquals("compose-ui-builder-document/v1", scanForDesignSchema(text.byteInputStream()))
  }
}

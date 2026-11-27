package space.orkestrate.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AgentsLinkExtractTest {
  @Test
  fun returnsTextWhenPresent() {
    val body = """{"status":"done","text":"hello","taskId":"t1"}"""
    assertEquals("hello", AgentsLink.extractAskText(body))
  }

  @Test
  fun returnsErrorWhenTextBlank() {
    val body = """{"status":"error","text":"","error":"bad request"}"""
    assertEquals("bad request", AgentsLink.extractAskText(body))
  }

  @Test
  fun neverDumpsRawJsonOnEmptyText() {
    val body = """{"status":"done","text":"","taskId":"abc"}"""
    val out = AgentsLink.extractAskText(body)
    assertEquals("No text reply (abc)", out)
    assertFalse(out.contains("{"))

    val body2 = """{"status":"working","text":""}"""
    assertEquals("No text reply (working)", AgentsLink.extractAskText(body2))

    val body3 = """{"text":""}"""
    assertEquals("No text reply (done)", AgentsLink.extractAskText(body3))
  }

  @Test
  fun formatPromptPreviewExtractsTextBlocks() {
    val raw = """{"jsonrpc":"2.0","method":"session/prompt","params":{"prompt":[{"type":"text","text":"hello world"}]}}"""
    assertEquals("Prompt: hello world", AgentsLink.formatPromptPreview(raw))
  }

  @Test
  fun formatPromptPreviewJoinsMultipleTextBlocks() {
    val raw = """{"method":"session/prompt","params":{"prompt":[{"type":"text","text":"first"},{"type":"image","text":"ignored"},{"type":"text","text":"second"}]}}"""
    assertEquals("Prompt: first second", AgentsLink.formatPromptPreview(raw))
  }

  @Test
  fun formatPromptPreviewHandlesStringPrompt() {
    val raw = """{"method":"session/prompt","params":{"prompt":"do the thing"}}"""
    assertEquals("Prompt: do the thing", AgentsLink.formatPromptPreview(raw))
  }

  @Test
  fun formatPromptPreviewFallsBackCleanly() {
    val raw = """{"method":"session/prompt","params":{"prompt":[{"type":"image"}]}}"""
    assertEquals("session/prompt", AgentsLink.formatPromptPreview(raw))
    val long = "x".repeat(150)
    val rawLong = """{"method":"session/prompt","params":{"prompt":"$long"}}"""
    val out = AgentsLink.formatPromptPreview(rawLong)
    assertEquals("Prompt: ${"x".repeat(100)}", out)
    assertFalse(out.contains("["))
  }
}

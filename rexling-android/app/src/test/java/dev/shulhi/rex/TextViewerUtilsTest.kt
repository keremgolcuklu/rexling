package dev.shulhi.rex

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextViewerUtilsTest {
    @Test
    fun detectsTextVsBinaryBytes() {
        assertTrue(TextViewerUtils.isLikelyTextBytes("fun main() {\n\tprintln(\"hi\")\n}".toByteArray()))
        assertTrue(TextViewerUtils.isLikelyTextBytes(ByteArray(0)))
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00)
        assertFalse(TextViewerUtils.isLikelyTextBytes(pngHeader))
    }

    @Test
    fun expandsHomePathsAndFiltersLines() {
        assertEquals("/Users/kerem/package.json", TextViewerUtils.expandHomePath("~/package.json", "/Users/kerem"))
        assertEquals("/Users/kerem", TextViewerUtils.expandHomePath("~", "/Users/kerem/"))
        assertEquals("/tmp/test.log", TextViewerUtils.expandHomePath("/tmp/test.log", "/Users/kerem"))

        val lines = TextViewerUtils.splitLines("alpha\nError: boom\nomega\nerror again")
        val matches = TextViewerUtils.filterMatchingLines(lines, "error")
        assertEquals(listOf(2 to "Error: boom", 4 to "error again"), matches)
    }

    @Test
    fun parsesCapturedOutputJson() {
        val json = JSONObject("""{"requestId": 42, "status": "ok", "content": "hello\nworld", "truncated": true}""")
        val parsed = CapturedOutput.parse(json)!!
        assertEquals(42L, parsed.requestId)
        assertEquals("ok", parsed.status)
        assertEquals("hello\nworld", parsed.content)
        assertTrue(parsed.truncated)
    }
}

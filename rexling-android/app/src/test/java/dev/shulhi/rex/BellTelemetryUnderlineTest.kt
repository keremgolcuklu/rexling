package dev.shulhi.rex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class BellTelemetryUnderlineTest {
    @Test
    fun parsesBellRttAndReconnectFromAppState() {
        val state = AppState.parse(
            """
            {
              "revision": 7,
              "phase": "connected",
              "rttMs": 24,
              "reconnectCount": 3,
              "terminalBell": {
                "serial": 9,
                "session": "sess-1",
                "block": "blk-2"
              }
            }
            """.trimIndent(),
        )
        assertEquals(24, state.rttMs)
        assertEquals(3, state.reconnectCount)
        assertNotNull(state.terminalBell)
        assertEquals(9L, state.terminalBell!!.serial)
        assertEquals("sess-1", state.terminalBell!!.session)
        assertEquals("blk-2", state.terminalBell!!.block)
    }

    @Test
    fun bellModeFlagsAndFallback() {
        assertEquals(TerminalBellMode.BOTH, TerminalBellMode.fromKey(null))
        assertEquals(TerminalBellMode.BOTH, TerminalBellMode.fromKey("unknown"))
        assertEquals(TerminalBellMode.OFF, TerminalBellMode.fromKey("off"))
        assertFalse(TerminalBellMode.OFF.visual)
        assertFalse(TerminalBellMode.OFF.haptic)
        assertTrue(TerminalBellMode.VISUAL.visual)
        assertFalse(TerminalBellMode.VISUAL.haptic)
        assertFalse(TerminalBellMode.HAPTIC.visual)
        assertTrue(TerminalBellMode.HAPTIC.haptic)
        assertTrue(TerminalBellMode.BOTH.visual)
        assertTrue(TerminalBellMode.BOTH.haptic)
    }

    @Test
    fun decodesRxt9CurlyAndColoredUnderlineCells() {
        val out = ByteArrayOutputStream()
        fun u8(v: Int) = out.write(v and 0xff)
        fun u16(v: Int) = out.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array())
        fun u32(v: Int) = out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array())
        fun u64(v: Long) = out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array())
        fun text(s: String) {
            val b = s.toByteArray(Charsets.UTF_8)
            u32(b.size)
            out.write(b)
        }

        // RXT9 header + revision 1 + minimal metadata
        out.write("RXT9".toByteArray(Charsets.US_ASCII))
        u64(1L)
        text("""{"revision":1,"phase":"connected"}""")
        // Full frame (flag = 3), 2x1 grid
        u8(3)
        u16(2)
        u16(1)
        u32(0); u32(0) // cursor
        u32(0xFFFFFFFF.toInt()); u32(0xFF000000.toInt()) // fg, bg
        u64(1L); u64(0L); u64(1L) // scroll
        u8(0) // inputFlags
        u8(1) // cursorFlags
        u16(0) // shift
        u16(1) // changed rows = 1
        u16(0) // row 0
        u16(2) // 2 cells
        // Cell 0: curly red underline (attrs bit 6 set)
        u16(0); u8(1); u32(64); u32(0xFFFFFFFF.toInt()); u32(0xFF000000.toInt())
        u8(3) // curly
        u32(0xFFFF3344.toInt()) // red underline color
        text("E")
        // Cell 1: plain cell (attrs = 0, no extra underline bytes)
        u16(1); u8(1); u32(0); u32(0xFFFFFFFF.toInt()); u32(0xFF000000.toInt())
        text("x")
        u16(0) // 0 hyperlinks
        u8(0); u8(0) // overscan above, below
        u32(8); u32(16); u16(0); u16(0) // images
        u32(0); u32(0) // cursor anchor
        u16(0) // 0 previews

        val updates = TerminalUpdates()
        val state = updates.decode(out.toByteArray())
        val screen = state.screen
        assertNotNull(screen)
        val cells = screen!!.lines[0]
        assertEquals(2, cells.size)
        assertEquals(3, cells[0].underlineStyle)
        assertEquals(0xFFFF3344.toInt(), cells[0].underlineColor)
        assertEquals(0, cells[1].underlineStyle)
        assertEquals(0, cells[1].underlineColor)
        assertNull(state.rttMs)
    }
}

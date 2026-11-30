package dev.shulhi.rex

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TerminalNotificationsTest {
    @Test
    fun parsesOsc9NotificationWithEmptyTitle() {
        val json = JSONObject("""{"serial":1,"session":"s1","block":"b1","title":"","body":"Build finished"}""")
        val parsed = TerminalDesktopNotification.parse(json)
        assertEquals(TerminalDesktopNotification(1L, "s1", "b1", "", "Build finished"), parsed)
        assertEquals("Build finished", parsed?.summary)
    }

    @Test
    fun parsesOsc777NotificationWithTitleAndBody() {
        val json = JSONObject("""{"serial":2,"session":"s1","block":"b2","title":"Gradle","body":"All tests passed"}""")
        val parsed = TerminalDesktopNotification.parse(json)
        assertEquals(TerminalDesktopNotification(2L, "s1", "b2", "Gradle", "All tests passed"), parsed)
        assertEquals("Gradle: All tests passed", parsed?.summary)
    }

    @Test
    fun ignoresEmptyOrZeroSerialNotifications() {
        assertNull(TerminalDesktopNotification.parse(JSONObject("""{"serial":0,"title":"Hi","body":"There"}""")))
        assertNull(TerminalDesktopNotification.parse(JSONObject("""{"serial":3,"title":"  ","body":""}""")))
        assertNull(TerminalDesktopNotification.parse(null))
    }

    @Test
    fun appStateParsesTerminalNotificationsList() {
        val state = AppState.parse(
            """
            {
              "revision": 7,
              "phase": "connected",
              "terminalNotifications": [
                {"serial": 1, "session": "s1", "block": "b1", "title": "", "body": "Done"},
                {"serial": 2, "session": "s2", "block": "b9", "title": "Agent", "body": "Needs input"},
                {"serial": 3, "session": "s2", "block": "b9", "title": "", "body": ""}
              ]
            }
            """.trimIndent(),
        )
        assertEquals(2, state.terminalNotifications.size)
        assertEquals("Done", state.terminalNotifications[0].summary)
        assertEquals("Agent: Needs input", state.terminalNotifications[1].summary)
        assertEquals("s2", state.terminalNotifications[1].session)
        assertEquals("b9", state.terminalNotifications[1].block)
    }
}

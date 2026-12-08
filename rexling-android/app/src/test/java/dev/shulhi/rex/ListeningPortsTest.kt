package dev.shulhi.rex

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningPortsTest {
    @Test
    fun parsesTcpPortsResolvesProcessLabelsAndMapsWildcardDialHost() {
        val json = JSONObject(
            """
            {
              "blk-1": {
                "status": "ok",
                "ports": [
                  {"port": 5173, "address": "127.0.0.1", "protocol": "tcp", "pid": 42, "first_seen_at": "2026-12-07T12:00:00Z"},
                  {"port": 8000, "address": "0.0.0.0", "protocol": "tcp", "pid": 99, "first_seen_at": "2026-12-07T12:00:01Z"},
                  {"port": 5353, "address": "0.0.0.0", "protocol": "udp", "pid": 99, "first_seen_at": "2026-12-07T12:00:01Z"}
                ],
                "processes": [
                  {"pid": 42, "user_id": 501, "name": "node", "script": "/Users/kerem/app/node_modules/.bin/vite"},
                  {"pid": 99, "user_id": 501, "name": "python3", "argv0": "python3"}
                ]
              }
            }
            """.trimIndent(),
        )
        val parsed = ListeningPort.parseMap(json)
        assertEquals(2, parsed.size)
        assertEquals(5173, parsed[0].port)
        assertEquals("vite", parsed[0].processLabel)
        assertEquals("127.0.0.1", parsed[0].dialHost)

        assertEquals(8000, parsed[1].port)
        assertEquals("python3", parsed[1].processLabel)
        assertEquals("127.0.0.1", parsed[1].dialHost)
    }

    @Test
    fun parsesDirListingWithFileFlags() {
        val json = JSONObject(
            """
            {
              "requestId": 7,
              "path": "/Users/kerem/Desktop",
              "home": "/Users/kerem",
              "status": "ok",
              "entries": [
                {"name": "rexling", "symlink": false},
                {"name": "README.md", "file": true}
              ]
            }
            """.trimIndent(),
        )
        val listing = DirListing.parse(json)!!
        assertEquals(7L, listing.requestId)
        assertEquals(2, listing.entries.size)
        assertEquals("rexling", listing.entries[0].name)
        assertEquals(false, listing.entries[0].isFile)
        assertEquals("README.md", listing.entries[1].name)
        assertTrue(listing.entries[1].isFile)
    }
}

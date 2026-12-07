package dev.shulhi.rex

import android.content.Context

/**
 * Persists per-tab mute state keyed by (serverId, sessionId, windowId).
 * Muted tabs suppress unread badges, terminal bells, and in-app desktop notifications.
 */
internal object MutedTabsStore {
    private const val PREFS = "rex"
    private const val KEY = "muted_tabs"
    private const val SEP = "\u001F"

    fun key(serverId: String, sessionId: String, windowId: String): String =
        listOf(serverId, sessionId, windowId).joinToString(SEP)

    fun isMuted(keys: Set<String>, serverId: String, sessionId: String, windowId: String): Boolean {
        if (serverId.isBlank() || sessionId.isBlank() || windowId.isBlank()) return false
        return key(serverId, sessionId, windowId) in keys
    }

    fun toggle(keys: Set<String>, serverId: String, sessionId: String, windowId: String): Set<String> {
        if (serverId.isBlank() || sessionId.isBlank() || windowId.isBlank()) return keys
        val k = key(serverId, sessionId, windowId)
        return if (k in keys) keys - k else keys + k
    }

    fun mutedWindowIds(keys: Set<String>, serverId: String, sessionId: String): Set<String> {
        if (keys.isEmpty() || serverId.isBlank() || sessionId.isBlank()) return emptySet()
        val prefix = "$serverId$SEP$sessionId$SEP"
        return keys.mapNotNull { entry ->
            if (entry.startsWith(prefix)) entry.removePrefix(prefix).takeIf { it.isNotEmpty() } else null
        }.toSet()
    }

    fun load(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, 0).getStringSet(KEY, emptySet()).orEmpty().toSet()

    fun save(context: Context, keys: Set<String>) {
        context.getSharedPreferences(PREFS, 0).edit().putStringSet(KEY, keys).apply()
    }
}

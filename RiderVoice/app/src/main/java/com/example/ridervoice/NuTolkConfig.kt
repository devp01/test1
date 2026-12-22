//package com.yourcompany.nutolk
package com.example.ridervoice

import android.app.Notification
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.concurrent.ConcurrentHashMap

data class ReplyActionEntry(
    val appName: String,
    val conversationId: String,
    val action: Notification.Action,
    val timestamp: Long = System.currentTimeMillis()
)

object NuTolkConfig {
    private const val PREFS_NAME = "nutolk_prefs"
    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_CHANNEL = "channel_code"

    // Use your Shared/Published URL — NOT the private ais-dev- URL (which returns 403)
   // const val DEFAULT_SERVER_URL =
    //    "https://ais-pre-7cooltl3jlh3nsjwmc3bze-1031964852966.asia-northeast1.run.app"
const val DEFAULT_SERVER_URL = "https://nutolk.ai.studio"
  
    val WATCHED_APPS: Map<String, String> = mapOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp",
        "com.facebook.orca" to "Messenger",
        // Confirm the exact Talabat rider package name installed on your test phones:
        "com.talabat.rider" to "Talabat",
        "com.logistics.rider.talabat" to "Talabat"
    )

    // In-memory only (cleared when app closes; never written to disk)
    val replyActions = ConcurrentHashMap<String, ReplyActionEntry>()
    val latestActionByApp = ConcurrentHashMap<String, ReplyActionEntry>()
    val recentlySent = ConcurrentHashMap<String, Long>()

    fun getServerUrl(context: Context): String {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
        return raw.trim().trimEnd('/')
    }

    fun getChannel(context: Context): String {
        return (context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CHANNEL, "") ?: "").trim().uppercase()
    }

    fun save(context: Context, serverUrl: String, channelCode: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SERVER_URL, serverUrl.trim().trimEnd('/'))
            .putString(KEY_CHANNEL, channelCode.trim().uppercase())
            .apply()
    }

    fun isValidChannel(code: String): Boolean =
        Regex("^[A-Z0-9]{6,12}$").matches(code.trim().uppercase())

    fun findReplyAction(notification: Notification): Notification.Action? {
        return notification.actions?.firstOrNull { action ->
            action.remoteInputs?.isNotEmpty() == true && action.actionIntent != null
        }
    }

    fun isRecentSelfMessage(text: String): Boolean {
        val now = System.currentTimeMillis()
        recentlySent.entries.removeIf { now - it.value > 15_000L }
        return recentlySent.containsKey(text.trim())
    }

    fun rememberSent(text: String) {
        recentlySent[text.trim()] = System.currentTimeMillis()
    }
}

// package com.yourcompany.nutolk
package com.example.ridervoice

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class NuTolkNotificationListener : NotificationListenerService() {

    private val executor = Executors.newSingleThreadExecutor()

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Automatically start the outgoing reply listener when access is granted
        if (NuTolkConfig.isValidChannel(NuTolkConfig.getChannel(this))) {
            NuTolkReplyService.start(this)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val appName = NuTolkConfig.WATCHED_APPS[sbn.packageName] ?: return
        val notification = sbn.notification ?: return

        // Ignore grouped summary banners so messages are not read twice
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val channel = NuTolkConfig.getChannel(this)
        if (!NuTolkConfig.isValidChannel(channel)) return

        val extras = notification.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val shortText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val messageText = (if (bigText.isNotEmpty()) bigText else shortText).take(2000)

        if (messageText.isEmpty()) return
        if (NuTolkConfig.isRecentSelfMessage(messageText)) return

        val conversationId = "${sbn.packageName}|${sbn.key}"
        val replyAction = NuTolkConfig.findReplyAction(notification)
        val replyable = replyAction != null

        if (replyAction != null) {
            val entry = ReplyActionEntry(
                appName = appName,
                conversationId = conversationId,
                action = replyAction
            )
            NuTolkConfig.replyActions[conversationId] = entry
            NuTolkConfig.latestActionByApp[appName] = entry
        }

        val serverUrl = NuTolkConfig.getServerUrl(this)
        executor.execute {
            postIncoming(serverUrl, channel, appName, sender, conversationId, replyable, messageText)
        }
    }

    private fun postIncoming(
        serverUrl: String,
        channel: String,
        appName: String,
        sender: String,
        conversationId: String,
        replyable: Boolean,
        text: String
    ) {
        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().apply {
                put("channel", channel)
                put("app", appName)
                put("sender", sender.take(80))
                put("conversation_id", conversationId.take(120))
                put("replyable", replyable)
                put("text", text)
            }
            conn = (URL("$serverUrl/api/incoming").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(payload.toString())
            }
            // Do not log message text or sender names
            Log.d("NuTolkBridge", "incoming status=${conn.responseCode} app=$appName")
        } catch (e: Exception) {
            Log.w("NuTolkBridge", "incoming failed: ${e.javaClass.simpleName}")
        } finally {
            conn?.disconnect()
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}

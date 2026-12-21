package com.example.ridervoice

import android.app.Notification
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class JobNotificationService : NotificationListenerService() {

    private data class Seen(val hash: Int, val norm: String, val time: Long)

    private val seen = HashMap<String, Seen>() // sbn.key -> last processed text
    private val numbers = Regex("[0-9:.,]+")
    private val spaces = Regex("\\s+")
    private val chatWords = Regex("chat|message|msg|support|customer|conversation", RegexOption.IGNORE_CASE)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in Settings.allowlist) return // read only allowlisted delivery apps
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (ReplyTargets.isRecentlySent(sbn.key)) return // our own reply echoing back as an update

        // Always remember a reply box first, so "Send to customer" works even for notifications we skip.
        val hasReplyBox = ReplyTargets.remember(sbn)

        val channel = n.channelId
        val channelName = channelName(sbn)
        val ongoing = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0
        val explicitChat = channel != null && channel in Settings.priorityChannels
        val chat = explicitChat || isChat(n, hasReplyBox, channelName)
        if (BuildConfig.DEBUG) {
            Log.d("RiderVoice", "notif pkg=${sbn.packageName} channel=$channel name=$channelName category=${n.category} ongoing=$ongoing chat=$chat id=${sbn.id}")
        }

        // Chats always get through. Other notifications are filtered so live status updates don't bury them.
        if (!chat) {
            if (channel != null && channel in Settings.ignoredChannels) return
            if (Settings.skipOngoing && ongoing && n.category != Notification.CATEGORY_MESSAGE) return
        }

        val text = extractText(n)
        if (text.isBlank()) return

        // Ignore repeats. Chats: only exact repeats. Others: also the same words with only numbers/timers changing.
        val hash = text.hashCode()
        val norm = text.replace(numbers, "").replace(spaces, " ").trim().lowercase()
        val now = System.currentTimeMillis()
        val prev = seen[sbn.key]
        if (prev != null) {
            if (prev.hash == hash) return
            if (!chat && prev.norm == norm && now - prev.time < 60_000) return
        }
        seen[sbn.key] = Seen(hash, norm, now)
        if (seen.size > 200) seen.clear()

        if (BuildConfig.DEBUG) dumpExtras(sbn)
        Pipeline.process(text, sbn.packageName, sbn.key, chat)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        seen.remove(sbn.key)
        ReplyTargets.forget(sbn.key)
    }

    /** Chat-like: has a reply box, is a message/conversation, or sits on a channel named like chat. */
    private fun isChat(n: Notification, hasReplyBox: Boolean, channelName: String?): Boolean {
        if (hasReplyBox) return true
        if (n.category == Notification.CATEGORY_MESSAGE) return true
        val template = n.extras.getString(Notification.EXTRA_TEMPLATE) ?: ""
        if (template.contains("MessagingStyle")) return true
        return channelName != null && chatWords.containsMatchIn(channelName)
    }

    private fun channelName(sbn: StatusBarNotification): String? = try {
        val r = NotificationListenerService.Ranking()
        if (currentRanking.getRanking(sbn.key, r)) r.channel?.name?.toString() else null
    } catch (e: Exception) {
        null
    }

    /** Gathers the text fields an app may use. For chat threads, only the newest message is read. */
    @Suppress("DEPRECATION")
    private fun extractText(n: Notification): String {
        val e = n.extras
        val parts = mutableListOf<String>()
        fun add(cs: CharSequence?) { cs?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) } }

        val messages = e.getParcelableArray(Notification.EXTRA_MESSAGES)
        val last = (messages?.lastOrNull() as? Bundle)?.getCharSequence("text")
        if (!last.isNullOrBlank()) {
            add(e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: e.getCharSequence(Notification.EXTRA_TITLE))
            add(last)
            return parts.distinct().joinToString(". ")
        }
        add(e.getCharSequence(Notification.EXTRA_TITLE))
        add(e.getCharSequence(Notification.EXTRA_TEXT))
        add(e.getCharSequence(Notification.EXTRA_BIG_TEXT))
        add(e.getCharSequence(Notification.EXTRA_SUB_TEXT))
        add(e.getCharSequence(Notification.EXTRA_SUMMARY_TEXT))
        e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { add(it) }
        return parts.distinct().joinToString(". ")
    }

    /** Debug builds only: shows in Logcat (filter RiderVoice) exactly what the notification contains. */
    @Suppress("DEPRECATION")
    private fun dumpExtras(sbn: StatusBarNotification) {
        val e = sbn.notification.extras
        for (k in e.keySet()) {
            val v = e.get(k)
            if (v is CharSequence || v is Array<*> || v is Number || v is Boolean) {
                Log.d("RiderVoice", "extra[${sbn.packageName}] $k = ${if (v is Array<*>) v.joinToString() else v}")
            }
        }
    }
}

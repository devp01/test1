package com.example.ridervoice

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

data class ReplyTarget(
    val key: String,
    val pkg: String,
    val title: String,
    val action: Notification.Action,
    val input: RemoteInput,
)

/**
 * Remembers the inline "Reply" action of recent notifications from allowlisted apps (in memory only),
 * so a confirmed reply can be typed into that notification's reply box.
 */
object ReplyTargets {
    private const val TAG = "RiderVoice"
    private val targets = LinkedHashMap<String, ReplyTarget>()
    private val sentAt = HashMap<String, Long>()
    private val noReplyLogged = HashSet<String>()

    /** Changes whenever a reply box appears or goes away, so screens refresh. */
    var version by mutableIntStateOf(0); private set

    /** Returns true if this notification offers a reply box (and remembers it). */
    fun remember(sbn: StatusBarNotification): Boolean {
        val found = findReplyAction(sbn.notification)
        if (found == null) {
            if (BuildConfig.DEBUG && noReplyLogged.add(sbn.key)) {
                val n = sbn.notification
                val acts = n.actions?.joinToString { "'${it.title}' inputs=${it.remoteInputs?.size ?: 0}" } ?: "none"
                Log.d(TAG, "No reply action on ${sbn.packageName}. actions=[$acts]")
            }
            if (noReplyLogged.size > 200) noReplyLogged.clear()
            return false
        }
        val title = sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?.takeIf { it.isNotBlank() } ?: sbn.packageName
        val t = ReplyTarget(sbn.key, sbn.packageName, title, found.first, found.second)
        synchronized(this) {
            targets.remove(sbn.key)
            targets[sbn.key] = t
            while (targets.size > 30) targets.remove(targets.keys.first())
        }
        version++
        Log.d(TAG, "Reply action found for '$title' (${sbn.packageName})")
        return true
    }

    fun forget(key: String) {
        synchronized(this) { targets.remove(key) }
        noReplyLogged.remove(key)
        version++
    }

    /**
     * The reply box for a message: its own notification's, or (for status messages only, [allowFallback])
     * the most recent chat reply box from the same app. The button shows the recipient's name.
     */
    fun targetFor(key: String, pkg: String, allowFallback: Boolean): ReplyTarget? {
        version // read so screens refresh when reply boxes appear or disappear
        return synchronized(this) {
            targets[key] ?: if (allowFallback) targets.values.lastOrNull { it.pkg == pkg } else null
        }
    }

    /** True for a few seconds after we send a reply, so the app's updated notification isn't treated as a new job. */
    fun isRecentlySent(key: String): Boolean {
        val t = synchronized(this) { sentAt[key] } ?: return false
        return System.currentTimeMillis() - t < 10_000
    }

    /** Returns null on success, or a short reason on failure. */
    fun send(ctx: Context, key: String, pkg: String, allowFallback: Boolean, text: String): String? {
        val t = targetFor(key, pkg, allowFallback)
            ?: return "No reply box for this message (it may have been opened or cleared)."
        return try {
            val intent = Intent()
            val results = Bundle().apply { putCharSequence(t.input.resultKey, text) }
            RemoteInput.addResultsToIntent(arrayOf(t.input), intent, results)
            if (Build.VERSION.SDK_INT >= 28) {
                RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
            }
            synchronized(this) { sentAt[t.key] = System.currentTimeMillis() }
            t.action.actionIntent.send(ctx, 0, intent)
            null
        } catch (e: PendingIntent.CanceledException) {
            forget(t.key)
            "The reply option has expired. Wait for a new message, then try again."
        } catch (e: Exception) {
            Log.e(TAG, "send reply failed", e)
            e.toString()
        }
    }

    private fun findReplyAction(n: Notification): Pair<Notification.Action, RemoteInput>? {
        val all = ArrayList<Notification.Action>()
        n.actions?.let { all.addAll(it) }
        all.addAll(Notification.WearableExtender(n).actions)
        val candidates = all.filter { !it.remoteInputs.isNullOrEmpty() }
        val chosen = candidates.firstOrNull {
            Build.VERSION.SDK_INT >= 28 && it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY
        } ?: candidates.firstOrNull() ?: return null
        val inputs = chosen.remoteInputs
        val input = inputs.firstOrNull { it.allowFreeFormInput } ?: inputs.first()
        return chosen to input
    }
}

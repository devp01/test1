package com.example.ridervoice

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class ReplyStatus { IDLE, LISTENING, TRANSLATING, READY, ERROR }

/**
 * One reply at a time, attached to one message card ([activeId]).
 * Rider speaks -> backend translates -> back-translation is read to the rider ->
 * rider taps to say it to the customer, or to send it through that message's reply box.
 */
object ReplyFlow {
    private const val TAG = "RiderVoice"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Id of the message card that currently has a reply open (0 = none). */
    var activeId by mutableLongStateOf(0L); private set
    var status by mutableStateOf(ReplyStatus.IDLE); private set
    var heard by mutableStateOf(""); private set
    var translation by mutableStateOf(""); private set
    var backTranslation by mutableStateOf(""); private set
    var confidence by mutableStateOf(1.0); private set
    var errorText by mutableStateOf(""); private set
    var spokenLanguage by mutableStateOf(CounterpartLanguage.ENGLISH); private set
    var sendResult by mutableStateOf(""); private set

    private var activeKey = ""
    private var activePkg = ""
    private var activeFallback = false
    private var contextText: String? = null

    /** Called when the rider taps Reply on a message card. */
    fun begin(id: Long, notificationKey: String, pkg: String, allowFallback: Boolean, original: String?) {
        SpeechEngine.stop()
        activeId = id
        activeKey = notificationKey
        activePkg = pkg
        activeFallback = allowFallback
        contextText = original
        heard = ""; translation = ""; backTranslation = ""; errorText = ""; sendResult = ""
        status = ReplyStatus.LISTENING
    }

    fun onHeard(text: String) {
        heard = text
        status = ReplyStatus.TRANSLATING
        val rider = Settings.riderLanguage
        val target = Settings.counterpartLanguage
        val ctx = contextText
        scope.launch {
            try {
                val o = request(text, rider, target, ctx)
                val t = o.optString("translation", "")
                if (t.isBlank()) throw IllegalStateException("empty translation")
                translation = t
                backTranslation = o.optString("back_translation", "")
                confidence = o.optDouble("confidence", 0.0)
                spokenLanguage = target
                status = ReplyStatus.READY
                // Read the meaning back to the rider first, so they can check it by ear.
                if (backTranslation.isNotBlank()) SpeechEngine.speak(backTranslation, rider.locale)
            } catch (e: Exception) {
                Log.e(TAG, "reply failed", e)
                fail(e.message ?: e.toString())
            }
        }
    }

    private suspend fun request(text: String, rider: RiderLanguage, target: CounterpartLanguage, ctx: String?): JSONObject =
        withContext(Dispatchers.IO) {
            val base = BuildConfig.BACKEND_URL
            if (base.isBlank()) throw IllegalStateException("BACKEND_URL is blank")
            val url = base.replace("/translate", "/reply")
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 8000
                conn.readTimeout = 30000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("X-App-Token", BuildConfig.APP_TOKEN)
                val body = JSONObject()
                    .put("text", text)
                    .put("rider_language", rider.code)
                    .put("target_language", if (target == CounterpartLanguage.ARABIC) "ar" else "en")
                    .put("context", ctx ?: "")
                    .toString()
                conn.outputStream.use { it.write(body.toByteArray()) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() }?.take(200) ?: ""
                    throw IllegalStateException("HTTP $code $err")
                }
                JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            } finally {
                conn.disconnect()
            }
        }

    fun sayToCustomer() {
        if (translation.isNotBlank()) SpeechEngine.speak(translation, spokenLanguage.locale)
    }

    /** Types the confirmed translation into this message's notification reply box. */
    fun sendAsMessage(ctx: Context) {
        if (translation.isBlank()) return
        val title = ReplyTargets.targetFor(activeKey, activePkg, activeFallback)?.title ?: ""
        val err = ReplyTargets.send(ctx.applicationContext, activeKey, activePkg, activeFallback, translation)
        sendResult = if (err == null) "Sent to $title." else "Not sent: $err"
    }

    fun readBackAgain() {
        if (backTranslation.isNotBlank()) SpeechEngine.speak(backTranslation, Settings.riderLanguage.locale)
    }

    fun fail(msg: String) {
        errorText = msg
        status = ReplyStatus.ERROR
    }

    fun reset() {
        SpeechEngine.stop()
        activeId = 0L
        activeKey = ""
        contextText = null
        status = ReplyStatus.IDLE
        heard = ""; translation = ""; backTranslation = ""; errorText = ""; sendResult = ""
    }
}

package com.example.ridervoice

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Lets other code ask the UI to jump to the Messages tab. */
object UiSignals {
    var openMessages by mutableIntStateOf(0); private set
    fun showMessages() { openMessages++ }
}

enum class AddressStatus { IDLE, WORKING, ERROR }

/**
 * The rider shares a screenshot (or text) of an order screen to Rider Voice. The backend reads the
 * address, and the app shows it in the rider's language with Navigate buttons.
 * The image is processed in memory and is never saved by the app.
 */
object AddressFlow {
    private const val TAG = "RiderVoice"
    private const val MAX_IMAGE_SIDE = 2600
    private const val MAX_BASE64 = 4_500_000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    var status by mutableStateOf(AddressStatus.IDLE); private set
    var errorText by mutableStateOf(""); private set

    fun handleShare(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val type = intent.type ?: return
        val app = ctx.applicationContext
        val uri: Uri? = if (type.startsWith("image/")) streamUri(intent) else null
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
        if (uri == null && sharedText.isNullOrBlank()) return

        status = AddressStatus.WORKING
        errorText = ""
        UiSignals.showMessages()
        scope.launch {
            try {
                val lang = Settings.riderLanguage
                val image = uri?.let { encodeImage(app, it) }
                val o = request(lang, image, if (image == null) sharedText else null)

                val destinations = buildList {
                    val arr = o.optJSONArray("destinations")
                    if (arr != null) for (i in 0 until arr.length()) {
                        val d = arr.optJSONObject(i) ?: continue
                        val q = d.optString("query", "").trim()
                        if (q.isNotEmpty()) add(Destination(d.optString("label", "Destination"), q))
                    }
                }
                if (!o.optBoolean("address_found", false) || destinations.isEmpty()) {
                    fail("No address found. Try a clearer screenshot of the order screen, with the address visible.")
                    return@launch
                }
                val f = o.optJSONObject("fields")
                val fields = buildMap {
                    f?.keys()?.forEach { k -> if (!f.isNull(k)) put(k, f.get(k).toString()) }
                }
                val critical = o.optJSONArray("critical_fields_present")
                    ?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList()
                val msg = ParsedMessage(
                    type = "address",
                    spokenText = o.optString("spoken_text", ""),
                    displayText = o.optString("display_text", ""),
                    fields = fields,
                    criticalFields = critical,
                    needsConfirmation = true,
                    confidence = o.optDouble("confidence", 0.0),
                    originalText = if (image != null) "Shared screenshot (not saved)" else (sharedText ?: ""),
                    sourcePackage = "share",
                    destinations = destinations,
                )
                MessageStore.add(msg)
                status = AddressStatus.IDLE
                if (Settings.autoSpeak && msg.spokenText.isNotBlank()) {
                    SpeechEngine.speak(msg.spokenText, lang.locale)
                    msg.fields["gate_code"]?.let {
                        SpeechEngine.speak("gate code: " + SpeechEngine.digits(it), lang.locale, queue = true)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "address share failed", e)
                fail(e.message ?: e.toString())
            }
        }
    }

    fun dismiss() { status = AddressStatus.IDLE; errorText = "" }

    private fun fail(msg: String) { errorText = msg; status = AddressStatus.ERROR }

    private fun streamUri(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)

    /** Shrinks and compresses the screenshot so it uploads quickly, then base64-encodes it. */
    private fun encodeImage(ctx: Context, uri: Uri): String {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_IMAGE_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalStateException("Could not read the shared image")
        try {
            for (q in intArrayOf(80, 65, 50)) {
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, q, out)
                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                if (b64.length <= MAX_BASE64) return b64
            }
            throw IllegalStateException("The image is too large")
        } finally {
            bmp.recycle()
        }
    }

    private suspend fun request(lang: RiderLanguage, imageB64: String?, text: String?): JSONObject =
        withContext(Dispatchers.IO) {
            val base = BuildConfig.BACKEND_URL
            if (base.isBlank()) throw IllegalStateException("BACKEND_URL is blank")
            val conn = URL(base.replace("/translate", "/address")).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 8000
                conn.readTimeout = 60000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("X-App-Token", BuildConfig.APP_TOKEN)
                val body = JSONObject().put("language", lang.code)
                if (imageB64 != null) body.put("image_base64", imageB64).put("mime", "image/jpeg")
                else body.put("text", text ?: "")
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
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
}

package com.example.ridervoice

import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object ApiClient {
    private const val TAG = "RiderVoice"

    suspend fun translateAndParse(text: String, lang: RiderLanguage, pkg: String): ParsedMessage =
        withContext(Dispatchers.IO) {
            val url = BuildConfig.BACKEND_URL
            if (url.isBlank()) return@withContext degraded(text, pkg, "BACKEND_URL is blank")
            var reason = ""
            for (attempt in 1..2) {
                var conn: HttpURLConnection? = null
                try {
                    conn = URL(url).openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 8000
                    conn.readTimeout = 30000
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.setRequestProperty("X-App-Token", BuildConfig.APP_TOKEN)
                    val body = JSONObject().put("text", text).put("language", lang.code).toString()
                    conn.outputStream.use { it.write(body.toByteArray()) }
                    val code = conn.responseCode
                    if (code in 200..299) {
                        val json = conn.inputStream.bufferedReader().use { it.readText() }
                        Log.d(TAG, "attempt $attempt HTTP $code body=${json.take(300)}")
                        return@withContext parse(json, text, pkg)
                    } else {
                        val err = conn.errorStream?.bufferedReader()?.use { it.readText() }?.take(200) ?: ""
                        reason = "HTTP $code $err"
                        Log.w(TAG, "attempt $attempt $reason")
                    }
                } catch (e: Exception) {
                    reason = e.toString()
                    Log.e(TAG, "attempt $attempt failed", e)
                } finally {
                    conn?.disconnect()
                }
            }
            degraded(text, pkg, reason)
        }

    private fun parse(json: String, original: String, pkg: String): ParsedMessage {
        val o = JSONObject(json)
        val f = o.optJSONObject("fields")
        val fields = buildMap {
            f?.keys()?.forEach { k -> if (!f.isNull(k)) put(k, f.get(k).toString()) }
        }
        val critical = o.optJSONArray("critical_fields_present")
            ?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList()
        return ParsedMessage(
            type = o.optString("message_type", "other"),
            spokenText = o.optString("spoken_text", ""),
            displayText = o.optString("display_text", ""),
            fields = fields,
            criticalFields = critical,
            needsConfirmation = o.optBoolean("needs_confirmation", true),
            confidence = o.optDouble("confidence", 0.0),
            originalText = original,
            sourcePackage = pkg,
        )
    }

    private fun degraded(text: String, pkg: String, err: String = "") = ParsedMessage(
        type = "other", spokenText = "", displayText = "", fields = emptyMap(),
        criticalFields = emptyList(), needsConfirmation = true, confidence = 0.0,
        originalText = text, sourcePackage = pkg, degraded = true, error = err,
    )
}
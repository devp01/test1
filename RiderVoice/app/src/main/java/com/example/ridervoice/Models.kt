package com.example.ridervoice

import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Languages the rider hears and reads. */
enum class RiderLanguage(val code: String, val label: String, val locale: Locale) {
    HINDI("hi", "हिन्दी", Locale("hi", "IN")),
    URDU("ur", "اردو", Locale("ur", "PK")),
    ARABIC("ar", "العربية", Locale("ar", "AE")),
    MALAYALAM("ml", "മലയാളം", Locale("ml", "IN")),
}

/** Languages spoken to customers and merchants. */
enum class CounterpartLanguage(val label: String, val locale: Locale) {
    ENGLISH("English", Locale.ENGLISH),
    ARABIC("العربية", Locale("ar", "AE")),
}

/** A place the rider can navigate to (customer, pickup). */
data class Destination(val label: String, val query: String)

data class ParsedMessage(
    val id: Long = System.nanoTime(),
    val type: String,
    val spokenText: String,
    val displayText: String,
    val fields: Map<String, String>,
    val criticalFields: List<String>,
    val needsConfirmation: Boolean,
    val confidence: Double,
    val originalText: String,
    val sourcePackage: String,
    val receivedAt: Long = System.currentTimeMillis(),
    val confirmed: Boolean = false,
    /** True when the backend was unavailable and we only have the raw text. */
    val degraded: Boolean = false,
    val error: String = "",
    /** Key of the source notification, used to send a reply back to that exact message. */
    val notificationKey: String = "",
    val destinations: List<Destination> = emptyList(),
    /** True for chat/conversation messages, which are handled with priority. */
    val isChat: Boolean = false,
)

/** In-memory only: raw notification text is not written to disk. */
object MessageStore {
    private val _messages = MutableStateFlow<List<ParsedMessage>>(emptyList())
    val messages: StateFlow<List<ParsedMessage>> = _messages

    fun add(m: ParsedMessage) = _messages.update { (listOf(m) + it).take(50) }

    fun confirm(id: Long) = _messages.update { list ->
        list.map { if (it.id == id) it.copy(confirmed = true) else it }
    }
}

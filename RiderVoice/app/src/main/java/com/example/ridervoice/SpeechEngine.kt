package com.example.ridervoice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/** Wraps Android TextToSpeech with audio ducking so speech doesn't fight navigation audio. */
object SpeechEngine {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = mutableListOf<() -> Unit>()
    private val active = AtomicInteger(0)
    private lateinit var audio: AudioManager

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attrs)
        .build()

    fun init(ctx: Context) {
        val app = ctx.applicationContext
        audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        tts = TextToSpeech(app) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts?.setAudioAttributes(attrs)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) = finished()
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) = finished()
                })
                synchronized(pending) { pending.forEach { it() }; pending.clear() }
            }
        }
    }

    private fun finished() {
        if (active.decrementAndGet() <= 0) {
            active.set(0)
            audio.abandonAudioFocusRequest(focusRequest)
        }
    }

    /** True if the device has a usable voice for this locale (may need a voice-data download). */
    fun isAvailable(locale: Locale): Boolean {
        val r = tts?.isLanguageAvailable(locale) ?: return false
        return r >= TextToSpeech.LANG_AVAILABLE
    }

    fun speak(text: String, locale: Locale, queue: Boolean = false) {
        val action = {
            val engine = tts
            if (engine != null) {
                audio.requestAudioFocus(focusRequest)
                engine.language = locale
                active.incrementAndGet()
                val mode = if (queue) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
                if (!queue) active.set(1)
                engine.speak(text, mode, null, "u${System.nanoTime()}")
            }
        }
        if (ready) action() else synchronized(pending) { pending.add(action) }
    }

    /** "4512" -> "4, 5, 1, 2" so codes are read digit by digit. */
    fun digits(code: String): String = code.filter { !it.isWhitespace() }.toList().joinToString(", ")

    fun stop() { tts?.stop(); active.set(0); audio.abandonAudioFocusRequest(focusRequest) }
}

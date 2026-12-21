package com.example.ridervoice

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Notification text -> backend -> store -> speech.
 * Chat messages have their own lane, so they are never stuck behind ordinary notifications.
 * Each lane handles messages one at a time, in order. If more than 10 are waiting in a lane, the oldest are dropped.
 */
object Pipeline {
    private data class Job(val text: String, val pkg: String, val key: String, val chat: Boolean)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val chatJobs = Channel<Job>(capacity = 10, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val otherJobs = Channel<Job>(capacity = 10, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        for (lane in listOf(chatJobs, otherJobs)) {
            scope.launch {
                for (job in lane) {
                    try {
                        handle(job)
                    } catch (e: Exception) {
                        Log.e("RiderVoice", "pipeline failed", e)
                    }
                }
            }
        }
    }

    fun process(text: String, pkg: String, notificationKey: String = "", chat: Boolean = false) {
        (if (chat) chatJobs else otherJobs).trySend(Job(text, pkg, notificationKey, chat))
    }

    private suspend fun handle(job: Job) {
        val lang = Settings.riderLanguage
        val msg = ApiClient.translateAndParse(job.text, lang, job.pkg)
            .copy(notificationKey = job.key, isChat = job.chat)
        MessageStore.add(msg)
        Log.d("RiderVoice", "parsed chat=${job.chat} degraded=${msg.degraded} spokenBlank=${msg.spokenText.isBlank()}")
        if (Settings.autoSpeak && msg.spokenText.isNotBlank()) {
            // queue = true: messages are read in order instead of cutting each other off
            SpeechEngine.speak(msg.spokenText, lang.locale, queue = true)
            msg.fields["gate_code"]?.let {
                SpeechEngine.speak("gate code: " + SpeechEngine.digits(it), lang.locale, queue = true)
            }
        }
    }
}

//package com.yourcompany.nutolk
package com.example.ridervoice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

class NuTolkReplyService : Service() {

    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null
    private val handledIds = Collections.synchronizedSet(mutableSetOf<String>())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        if (running.compareAndSet(false, true)) {
            workerThread = Thread({ runBridgeLoop() }, "nutolk-outbox").apply { start() }
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val channelId = "nutolk_bridge"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "NuTolk Bridge",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val notif: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("NuTolk bridge active")
            .setContentText("Paired code: ${NuTolkConfig.getChannel(this)}")
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(101, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(101, notif)
        }
    }

    private fun runBridgeLoop() {
        while (running.get()) {
            val serverUrl = NuTolkConfig.getServerUrl(this)
            val channel = NuTolkConfig.getChannel(this)
            if (!NuTolkConfig.isValidChannel(channel)) {
                Thread.sleep(5000)
                continue
            }

            // 1. Drain any replies queued while offline
            pollOutbox(serverUrl, channel)

            // 2. Listen on live SSE stream for instant reply delivery
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$serverUrl/api/outbox/stream?channel=$channel")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 45_000 // server sends keepalive every 25s
                    setRequestProperty("Accept", "text/event-stream")
                }
                if (conn.responseCode == 200) {
                    BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                        var currentEvent = ""
                        var dataLine = StringBuilder()
                        while (running.get()) {
                            val line = reader.readLine() ?: break
                            when {
                                line.startsWith("event:") -> currentEvent = line.removePrefix("event:").trim()
                                line.startsWith("data:") -> dataLine.append(line.removePrefix("data:").trim())
                                line.isEmpty() -> {
                                    if (currentEvent == "reply" && dataLine.isNotEmpty()) {
                                        handleReplyJson(serverUrl, channel, JSONObject(dataLine.toString()))
                                    }
                                    currentEvent = ""
                                    dataLine = StringBuilder()
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("NuTolkBridge", "stream reconnect: ${e.javaClass.simpleName}")
            } finally {
                conn?.disconnect()
            }

            if (running.get()) {
                Thread.sleep(3000)
            }
        }
    }

    private fun pollOutbox(serverUrl: String, channel: String) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$serverUrl/api/outbox?channel=$channel")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode != 200) return
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val replies = JSONObject(body).optJSONArray("replies") ?: return
            for (i in 0 until replies.length()) {
                handleReplyJson(serverUrl, channel, replies.getJSONObject(i))
            }
        } catch (e: Exception) {
            Log.w("NuTolkBridge", "poll failed: ${e.javaClass.simpleName}")
        } finally {
            conn?.disconnect()
        }
    }

    private fun handleReplyJson(serverUrl: String, channel: String, obj: JSONObject) {
        val replyId = obj.optString("id").trim()
        val appName = obj.optString("app", "WhatsApp").trim()
        val conversationId = obj.optString("conversation_id").trim()
        val text = obj.optString("text").trim()
        if (replyId.isEmpty() || text.isEmpty() || !handledIds.add(replyId)) return

        val entry = (if (conversationId.isNotEmpty()) NuTolkConfig.replyActions[conversationId] else null)
            ?: NuTolkConfig.latestActionByApp[appName]

        val sentOk = if (entry != null) sendViaRemoteInput(entry, text) else false
        postAck(serverUrl, channel, replyId, if (sentOk) "delivered" else "failed")
    }

    private fun sendViaRemoteInput(entry: ReplyActionEntry, replyText: String): Boolean {
        return try {
            val remoteInputs = entry.action.remoteInputs ?: return false
            val fillInIntent = Intent()
            val results = Bundle()
            for (input in remoteInputs) {
                results.putCharSequence(input.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(remoteInputs, fillInIntent, results)
            NuTolkConfig.rememberSent(replyText)
            entry.action.actionIntent.send(this, 0, fillInIntent)
            true
        } catch (e: Exception) {
            Log.w("NuTolkBridge", "remoteInput failed: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun postAck(serverUrl: String, channel: String, replyId: String, status: String) {
        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().apply {
                put("channel", channel)
                put("id", replyId)
                put("status", status)
            }
            conn = (URL("$serverUrl/api/outbox/ack").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(payload.toString())
            }
            Log.d("NuTolkBridge", "ack status=$status code=${conn.responseCode}")
        } catch (e: Exception) {
            Log.w("NuTolkBridge", "ack failed: ${e.javaClass.simpleName}")
        } finally {
            conn?.disconnect()
        }
    }

    override fun onDestroy() {
        running.set(false)
        workerThread?.interrupt()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, NuTolkReplyService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NuTolkReplyService::class.java))
        }
    }
}

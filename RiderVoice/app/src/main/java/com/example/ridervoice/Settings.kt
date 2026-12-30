package com.example.ridervoice

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object Settings {
    private lateinit var prefs: SharedPreferences

    private var _riderLanguage by mutableStateOf(RiderLanguage.HINDI)
    private var _counterpartLanguage by mutableStateOf(CounterpartLanguage.ENGLISH)
    private var _autoSpeak by mutableStateOf(true)
    private var _allowlistText by mutableStateOf("com.example.deliveryapp")
    private var _skipOngoing by mutableStateOf(true)
    private var _ignoredChannelsText by mutableStateOf("")
    private var _priorityChannelsText by mutableStateOf("")
    private var _pairingCode by mutableStateOf("")

    val riderLanguage: RiderLanguage get() = _riderLanguage
    val counterpartLanguage: CounterpartLanguage get() = _counterpartLanguage
    val autoSpeak: Boolean get() = _autoSpeak

    /** Comma-separated package names of delivery apps to read. */
    val allowlistText: String get() = _allowlistText
    val allowlist: Set<String>
        get() = _allowlistText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Skip "ongoing" status notifications (live timers, order tracking) that update constantly. */
    val skipOngoing: Boolean get() = _skipOngoing

    /** Notification channel IDs to ignore (find them in Logcat: lines starting "notif pkg="). */
    val ignoredChannelsText: String get() = _ignoredChannelsText
    val ignoredChannels: Set<String>
        get() = _ignoredChannelsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Notification channel IDs that are always treated as chat (priority) messages. */
    val priorityChannelsText: String get() = _priorityChannelsText
    val priorityChannels: Set<String>
        get() = _priorityChannelsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Unique 6–12 character pairing code shown in NuTolk PWA Settings. */
    val pairingCode: String get() = _pairingCode

    fun isValidPairingCode(code: String = _pairingCode): Boolean =
        Regex("^[A-Z0-9]{6,12}$").matches(code.trim().uppercase())

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        _riderLanguage = RiderLanguage.entries.firstOrNull { it.name == prefs.getString("rider", null) } ?: _riderLanguage
        _counterpartLanguage = CounterpartLanguage.entries.firstOrNull { it.name == prefs.getString("counter", null) } ?: _counterpartLanguage
        _autoSpeak = prefs.getBoolean("autoSpeak", true)
        _allowlistText = prefs.getString("allowlist", _allowlistText) ?: _allowlistText
        _skipOngoing = prefs.getBoolean("skipOngoing", true)
        _ignoredChannelsText = prefs.getString("ignoredChannels", "") ?: ""
        _priorityChannelsText = prefs.getString("priorityChannels", "") ?: ""
        _pairingCode = prefs.getString("pairingCode", "") ?: ""
    }

    fun setRiderLanguage(v: RiderLanguage) { _riderLanguage = v; prefs.edit().putString("rider", v.name).apply() }
    fun setCounterpartLanguage(v: CounterpartLanguage) { _counterpartLanguage = v; prefs.edit().putString("counter", v.name).apply() }
    fun setAutoSpeak(v: Boolean) { _autoSpeak = v; prefs.edit().putBoolean("autoSpeak", v).apply() }
    fun setAllowlist(v: String) { _allowlistText = v; prefs.edit().putString("allowlist", v).apply() }
    fun setSkipOngoing(v: Boolean) { _skipOngoing = v; prefs.edit().putBoolean("skipOngoing", v).apply() }
    fun setIgnoredChannels(v: String) { _ignoredChannelsText = v; prefs.edit().putString("ignoredChannels", v).apply() }
    fun setPriorityChannels(v: String) { _priorityChannelsText = v; prefs.edit().putString("priorityChannels", v).apply() }
    fun setPairingCode(v: String) {
        val clean = v.trim().uppercase()
        _pairingCode = clean
        prefs.edit().putString("pairingCode", clean).apply()
    }
}

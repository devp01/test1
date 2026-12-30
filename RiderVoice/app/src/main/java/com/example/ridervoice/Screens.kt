package com.example.ridervoice

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings as AndroidSettings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- Small reusable pieces (look and feel only) ----------

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun CardTitle(@DrawableRes icon: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
    }
}

/** Icon followed by a label, for use inside buttons. */
@Composable
fun RowScope.IconLabel(@DrawableRes icon: Int, text: String, fontSize: TextUnit = TextUnit.Unspecified, iconSize: Int = 20) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(iconSize.dp))
    Spacer(Modifier.width(8.dp))
    Text(text, fontSize = fontSize)
}

@Composable
fun StatusLine(ok: Boolean, text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            painterResource(if (ok) R.drawable.ic_check else R.drawable.ic_warning),
            contentDescription = null,
            modifier = Modifier.size(20.dp).padding(top = 2.dp),
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Text(text, Modifier.weight(1f))
    }
}

@Composable
fun WarnLine(text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.ic_warning), contentDescription = null,
            modifier = Modifier.size(18.dp).padding(top = 2.dp), tint = MaterialTheme.colorScheme.error)
        Text(text, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
    }
}

// ---------- App shell ----------

@Composable
fun RiderApp() {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Setup" to R.drawable.ic_sliders,
        "Messages" to R.drawable.ic_voice_ai,
        "Phrases" to R.drawable.ic_grid,
    )
    LaunchedEffect(UiSignals.openMessages) { if (UiSignals.openMessages > 0) tab = 1 }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(24.dp)) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> SetupScreen()
                1 -> MessagesScreen()
                else -> PhrasesScreen()
            }
        }
    }
}

// ---------- Setup ----------

@Composable
fun SetupScreen() {
    val ctx = LocalContext.current
    var listenerOn by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var pairingCode by remember { mutableStateOf(NuTolkConfig.getChannel(ctx)) }
    var serverUrl by remember { mutableStateOf(NuTolkConfig.getServerUrl(ctx)) }
    var bridgeStatus by remember { mutableStateOf<String?>(null) }
    var bridgeError by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        listenerOn = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        tick++
    }
    val lang = Settings.riderLanguage
    val voiceOk = remember(tick, lang) { SpeechEngine.isAvailable(lang.locale) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(52.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_message), contentDescription = null,
                    modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
            Column {
                Text("NuTolk", style = MaterialTheme.typography.headlineSmall)
                Text("Communication Partner – Listen, Assist, Speak", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SectionCard {
            CardTitle(R.drawable.ic_bell, "Notification access")
            StatusLine(
                listenerOn,
                if (listenerOn) "On. Messages from allowed delivery apps will be read aloud."
                else "Off. Allow access so the app can read job notifications from your delivery apps. Only the apps listed below are read.",
            )
            if (!listenerOn) Button(onClick = {
                ctx.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { IconLabel(R.drawable.ic_bell, "Open notification access") }
        }

        SectionCard {
            CardTitle(R.drawable.ic_sliders, "NuTolk PWA Bridge")
            Text(
                "Enter the unique 6-character pairing code shown in NuTolk PWA Settings on this tester's phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = pairingCode,
                onValueChange = {
                    pairingCode = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(12)
                    bridgeStatus = null
                    bridgeError = false
                },
                label = { Text("Pairing code (e.g. C44EW2)") },
                singleLine = true,
                isError = bridgeError,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = serverUrl,
                onValueChange = {
                    serverUrl = it.trim()
                    bridgeStatus = null
                    bridgeError = false
                },
                label = { Text("NuTolk Server URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            bridgeStatus?.let { msg ->
                StatusLine(!bridgeError, msg)
            }
            Button(
                onClick = {
                    val cleanCode = pairingCode.trim().uppercase()
                    val cleanUrl = serverUrl.trim().trimEnd('/')
                    if (!NuTolkConfig.isValidChannel(cleanCode)) {
                        bridgeError = true
                        bridgeStatus = "Enter the 6–12 character pairing code from NuTolk Settings."
                    } else if (!cleanUrl.startsWith("https://")) {
                        bridgeError = true
                        bridgeStatus = "Server URL must start with https://"
                    } else {
                        NuTolkConfig.save(ctx, cleanUrl, cleanCode)
                        Settings.setPairingCode(cleanCode)
                        NuTolkReplyService.start(ctx)
                        bridgeError = false
                        bridgeStatus = "Saved & bridge started for code $cleanCode"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { IconLabel(R.drawable.ic_check, "Save & Connect") }
            OutlinedButton(
                onClick = {
                    ctx.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { IconLabel(R.drawable.ic_bell, "Enable Notification Access") }
        }

        SectionCard {
            CardTitle(R.drawable.ic_battery, "Keep the app running")
            Text("Set this app to 'Unrestricted' or 'Don't optimise' so the phone doesn't stop it in the background.")
            OutlinedButton(onClick = {
                ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { IconLabel(R.drawable.ic_battery, "Open battery settings") }
        }

        SectionCard {
            CardTitle(R.drawable.ic_globe, "Your language")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RiderLanguage.entries.forEach { l ->
                    FilterChip(selected = lang == l, onClick = { Settings.setRiderLanguage(l) }, label = { Text(l.label) })
                }
            }
            if (voiceOk) StatusLine(true, "Voice available on this phone.")
            else {
                StatusLine(false, "No voice for this language yet. Install voice data, then check again.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        ctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { IconLabel(R.drawable.ic_volume, "Install voice") }
                    OutlinedButton(onClick = { tick++ }) { IconLabel(R.drawable.ic_replay, "Check again") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Read new jobs automatically", Modifier.weight(1f))
                Switch(checked = Settings.autoSpeak, onCheckedChange = { Settings.setAutoSpeak(it) })
            }
        }

        SectionCard {
            CardTitle(R.drawable.ic_message, "Delivery apps to read")
            Text("Package names, comma-separated.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value = Settings.allowlistText, onValueChange = { Settings.setAllowlist(it) }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Skip live status updates (timers, order tracking)", Modifier.weight(1f))
                Switch(checked = Settings.skipOngoing, onCheckedChange = { Settings.setSkipOngoing(it) })
            }
            OutlinedTextField(
                value = Settings.ignoredChannelsText,
                onValueChange = { Settings.setIgnoredChannels(it) },
                label = { Text("Ignore notification channels (IDs, comma-separated)") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = Settings.priorityChannelsText,
                onValueChange = { Settings.setPriorityChannels(it) },
                label = { Text("Always treat as chat (channel IDs, comma-separated)") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = {
                Pipeline.process(
                    "Order #4821. Marina Gate 1, Tower 2, floor 7, flat 703. Gate code 4512. Customer: call on arrival, no sugar please.",
                    ctx.packageName,
                )
            }) { IconLabel(R.drawable.ic_send, "Send a test message") }
            Text("Each test message uses one translation request. Free API tiers have small daily limits.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            CardTitle(R.drawable.ic_image, "Address not in the notification?")
            Text("Take a screenshot of the order screen, tap Share, and choose NuTolk.")
        }
    }
}

// ---------- Messages ----------

@Composable
fun MessagesScreen() {
    val ctx = LocalContext.current
    val messages by MessageStore.messages.collectAsState()
    val lang = Settings.riderLanguage
    val counter = Settings.counterpartLanguage

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val text = if (res.resultCode == Activity.RESULT_OK)
            res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() else null
        if (!text.isNullOrBlank()) ReplyFlow.onHeard(text)
        else if (ReplyFlow.status == ReplyStatus.LISTENING) ReplyFlow.reset()
    }

    fun startListening(m: ParsedMessage) {
        ReplyFlow.begin(m.id, m.notificationKey, m.sourcePackage, !m.isChat, m.originalText)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your reply")
        }
        try {
            launcher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            ReplyFlow.fail("Voice input is not available on this phone. Install or enable the Google app.")
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { AddressBanner() }
        if (messages.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_voice_ai), contentDescription = null,
                        modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                    Text("No messages yet. Job notifications will appear here, or share a screenshot of an order to NuTolk.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(R.drawable.ic_globe), contentDescription = null,
                        modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Your replies will be spoken or sent in:", style = MaterialTheme.typography.labelLarge)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CounterpartLanguage.entries.forEach { c ->
                        FilterChip(selected = counter == c, onClick = { Settings.setCounterpartLanguage(c) }, label = { Text(c.label) })
                    }
                }
            }
        }
        items(messages, key = { it.id }) { m ->
            var showOriginal by remember { mutableStateOf(false) }
            val source = remember(m.sourcePackage) { sourceName(ctx, m.sourcePackage) }
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(R.drawable.ic_message), contentDescription = null,
                        modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(source, style = MaterialTheme.typography.titleSmall)
                    if (m.isChat) {
                        Text(
                            "CHAT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(formatTime(m.receivedAt), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (m.degraded) {
                    WarnLine("Translation unavailable. Original message:")
                    if (m.error.isNotBlank()) Text("Reason: ${m.error}", color = MaterialTheme.colorScheme.error)
                    Text(m.originalText)
                } else {
                    Text(m.displayText.ifBlank { m.spokenText }, fontSize = 20.sp)
                    m.fields.forEach { (k, v) -> Text("${k.replace('_', ' ')}: $v", style = MaterialTheme.typography.bodyMedium) }
                    if (m.confidence < 0.7) WarnLine("Low confidence: check the original.")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (m.spokenText.isNotBlank()) Button(onClick = { SpeechEngine.speak(m.spokenText, lang.locale) }) {
                        IconLabel(R.drawable.ic_volume, "Play")
                    }
                    m.fields["gate_code"]?.let { code ->
                        OutlinedButton(onClick = { SpeechEngine.speak(SpeechEngine.digits(code), lang.locale) }) {
                            IconLabel(R.drawable.ic_volume, "Read code")
                        }
                    }
                    if (m.needsConfirmation && !m.confirmed && !m.degraded) {
                        FilledTonalButton(onClick = { MessageStore.confirm(m.id) }) { IconLabel(R.drawable.ic_check, "Confirm") }
                    }
                }
                if (m.destinations.isNotEmpty()) DestinationButtons(m)

                if (m.type != "address") {
                    Button(
                        onClick = { startListening(m) },
                        enabled = ReplyFlow.status != ReplyStatus.TRANSLATING,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) { IconLabel(R.drawable.ic_mic, "Reply by voice", 18.sp, 24) }

                    if (ReplyFlow.activeId == m.id) ReplyPanel(m, onSpeakAgain = { startListening(m) })
                }

                TextButton(onClick = { showOriginal = !showOriginal }) { Text(if (showOriginal) "Hide original" else "Show original") }
                if (showOriginal && !m.degraded) Text(m.originalText, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** The reply steps for one message, shown inside that message's card. */
@Composable
fun ReplyPanel(m: ParsedMessage, onSpeakAgain: () -> Unit) {
    val ctx = LocalContext.current
    val target = ReplyTargets.targetFor(m.notificationKey, m.sourcePackage, allowFallback = !m.isChat)
    SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
        when (ReplyFlow.status) {
            ReplyStatus.IDLE -> {}
            ReplyStatus.LISTENING -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(R.drawable.ic_mic), contentDescription = null,
                    modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Listening...")
            }
            ReplyStatus.TRANSLATING -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text("Translating...")
            }
            ReplyStatus.ERROR -> {
                WarnLine("Could not translate your reply.")
                Text(ReplyFlow.errorText, color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = { ReplyFlow.reset() }) { IconLabel(R.drawable.ic_close, "Close") }
            }
            ReplyStatus.READY -> {
                Text("You said:", style = MaterialTheme.typography.labelLarge)
                Text(ReplyFlow.heard, fontSize = 18.sp)
                Text("The customer will get:", style = MaterialTheme.typography.labelLarge)
                Text(ReplyFlow.translation, fontSize = 22.sp)
                if (ReplyFlow.backTranslation.isNotBlank()) {
                    Text("In your language this means:", style = MaterialTheme.typography.labelLarge)
                    Text(ReplyFlow.backTranslation, fontSize = 18.sp)
                }
                if (ReplyFlow.confidence < 0.7) {
                    WarnLine("Not sure I understood you. Check the text above, or speak again.")
                }
                Button(onClick = { ReplyFlow.sayToCustomer() }, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                    IconLabel(R.drawable.ic_voice_ai, "Say it to the customer", 20.sp, 24)
                }
                if (target != null) {
                    FilledTonalButton(onClick = { ReplyFlow.sendAsMessage(ctx) }, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                        IconLabel(R.drawable.ic_send, "Send to customer: ${target.title}", 18.sp, 24)
                    }
                } else {
                    Text("This app gives no reply box, so NuTolk can't send it. Copy the reply and paste it into the app's own chat, or say it aloud.",
                        style = MaterialTheme.typography.bodySmall)
                    var copied by remember(ReplyFlow.translation) { mutableStateOf(false) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("reply", ReplyFlow.translation))
                            copied = true
                        }) { IconLabel(if (copied) R.drawable.ic_check else R.drawable.ic_copy, if (copied) "Copied" else "Copy reply") }
                        val launch = remember(m.sourcePackage) { ctx.packageManager.getLaunchIntentForPackage(m.sourcePackage) }
                        if (launch != null) {
                            OutlinedButton(onClick = {
                                ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }) { IconLabel(R.drawable.ic_open, "Open app") }
                        }
                    }
                }
                if (ReplyFlow.sendResult.isNotBlank()) Text(ReplyFlow.sendResult)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { ReplyFlow.readBackAgain() }) { IconLabel(R.drawable.ic_replay, "Hear it again") }
                    OutlinedButton(onClick = onSpeakAgain) { IconLabel(R.drawable.ic_mic, "Speak again") }
                    TextButton(onClick = { ReplyFlow.reset() }) { Text("Close") }
                }
            }
        }
    }
}

/** Shows progress or errors while a shared screenshot is being read. */
@Composable
fun AddressBanner() {
    when (AddressFlow.status) {
        AddressStatus.IDLE -> {}
        AddressStatus.WORKING -> SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text("Reading the address...")
            }
        }
        AddressStatus.ERROR -> SectionCard {
            WarnLine("Could not read the address.")
            Text(AddressFlow.errorText, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { AddressFlow.dismiss() }) { Text("Close") }
        }
    }
}

/** Navigate buttons for each destination found in a shared order screen. */
@Composable
fun DestinationButtons(m: ParsedMessage) {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Check the address above, then start navigation:", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        m.destinations.forEach { d ->
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_pin), contentDescription = null,
                    modifier = Modifier.size(20.dp).padding(top = 2.dp), tint = MaterialTheme.colorScheme.primary)
                Text("${d.label}: ${d.query}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { Navigator.googleMaps(ctx, d.query) }) { IconLabel(R.drawable.ic_navigate, "Google Maps") }
                OutlinedButton(onClick = { Navigator.waze(ctx, d.query) }) { IconLabel(R.drawable.ic_navigate, "Waze") }
            }
        }
    }
}

// ---------- Phrases ----------

@Composable
fun PhrasesScreen() {
    val rider = Settings.riderLanguage
    val counter = Settings.counterpartLanguage
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.ic_globe), contentDescription = null,
                modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Text("Speak to the customer in:", style = MaterialTheme.typography.titleMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CounterpartLanguage.entries.forEach { c ->
                FilterChip(selected = counter == c, onClick = { Settings.setCounterpartLanguage(c) }, label = { Text(c.label) })
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(PHRASES, key = { it.id }) { p ->
                Button(
                    onClick = { SpeechEngine.speak(if (counter == CounterpartLanguage.ENGLISH) p.en else p.ar, counter.locale) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { IconLabel(R.drawable.ic_volume, p.labels[rider] ?: p.en, 22.sp, 26) }
            }
        }
    }
}

/** Friendly app name for a notification source (WhatsApp, Talabat, ...). */
fun sourceName(ctx: Context, pkg: String): String = when (pkg) {
    "share" -> "Shared to NuTolk"
    ctx.packageName -> "Test message"
    else -> try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }
}

fun formatTime(ms: Long): String =
    SimpleDateFormat("EEE d MMM yyyy, h:mm:ss a", Locale.getDefault()).format(Date(ms))

package dev.tara.app.ui

import android.app.Activity
import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tara.app.Bars
import dev.tara.app.Feet
import dev.tara.app.Tara
import dev.tara.app.data.Need
import dev.tara.app.data.Prefs
import dev.tara.engine.Wire
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val HudInk = Color(0xFFB6CAD5)
private val HudDim = Color(0xFF7C94A2)
private val HudCyan = Color(0xFF5FE1FF)
private val HudAmber = Color(0xFFFFB454)
private val HudRed = Color(0xFFFF4350)
private val HudPanel = Color(0xF20A1420)
private val HudLine = Color(0x665FE1FF)

/** Short numbered instructions shared by onboarding and update screens. */
@Composable
internal fun Steps(all: List<String>) {
    if (all.isEmpty()) return
    val p = LocalPaints.current
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        all.forEachIndexed { i, text ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 1.dp, end = 12.dp)
                        .size(24.dp)
                        .background(p.sunk, CircleShape),
                    Alignment.Center,
                ) { Words("${i + 1}", style = Type.small) }
                Words(text, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HudOrb(star: StarState, still: Boolean, sizeDp: androidx.compose.ui.unit.Dp) {
    val spin = rememberInfiniteTransition(label = "hud-spin")
    val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(24000, easing = LinearEasing)), label = "hud-angle")
    Box(Modifier.size(sizeDp), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension / 2f
            drawCircle(HudLine, r * .82f, c, style = Stroke(1.dp.toPx()))
            drawCircle(HudLine.copy(alpha = .45f), r * .66f, c, style = Stroke(1.dp.toPx()))
            drawCircle(HudCyan.copy(alpha = .12f), r * .92f, c)
            for (i in 0 until 24) {
                val a = (i * 15f + if (still) 0f else angle) * Math.PI.toFloat() / 180f
                val inner = r * if (i % 6 == 0) .68f else .75f
                val outer = r * .82f
                drawLine(
                    HudCyan.copy(alpha = if (i % 6 == 0) .85f else .38f),
                    Offset(c.x + kotlin.math.cos(a) * inner, c.y + kotlin.math.sin(a) * inner),
                    Offset(c.x + kotlin.math.cos(a) * outer, c.y + kotlin.math.sin(a) * outer),
                    1.dp.toPx(),
                    StrokeCap.Round,
                )
            }
        }
        Star(star, sizeDp * .58f)
    }
}

@Composable
private fun HudCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, HudLine, RoundedCornerShape(24.dp))
            .background(HudPanel, RoundedCornerShape(24.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) { content() }

@Composable
private fun Progress(at: Int) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        repeat(9) { i ->
            val done = i < at
            val now = i == at
            Box(
                Modifier
                    .weight(1f)
                    .size(0.dp, 3.dp)
                    .background(if (done) HudCyan else if (now) HudCyan.copy(alpha = .8f) else HudCyan.copy(alpha = .16f), CircleShape),
            )
        }
    }
}

/** Raj's first-run setup, kept to one portrait screen with a calm, skippable flow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelloView(prefs: Prefs, done: () -> Unit) {
    val c = LocalContext.current
    val still = LocalStill.current
    val scope = rememberCoroutineScope()
    var at by rememberSaveable { mutableIntStateOf(0) }
    var owner by rememberSaveable { mutableStateOf(prefs.ownerName) }
    var source by rememberSaveable { mutableStateOf(prefs.aiSource) }
    var geminiKey by rememberSaveable { mutableStateOf("") }
    var freeKey by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf(if (prefs.language.isBlank()) "hinglish" else prefs.language) }
    var persona by rememberSaveable { mutableStateOf(prefs.persona) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testJob by remember { mutableStateOf<Job?>(null) }
    var typed by remember { mutableStateOf("") }
    var beat by remember { mutableIntStateOf(0) }
    val star = remember { StarState() }
    star.mood = when (at) {
        0, 8 -> Mood.HAPPY
        1, 7 -> Mood.ASKING
        3, 4 -> Mood.WORKING
        else -> Mood.IDLE
    }

    LaunchedEffect(at) {
        if (at == 0) {
            delay(1500)
            at = 1
        }
    }
    LaunchedEffect(at) {
        val line = when (at) {
            0 -> "Booting Raj"
            1 -> "Scanning your phone"
            2 -> "What should I call you?"
            3 -> "Choose how Raj thinks"
            4 -> "Secure key check"
            5 -> "Your privacy, clearly"
            6 -> "Which language feels natural?"
            7 -> "Your voice, your style"
            8 -> "Ready to begin"
            else -> ""
        }
        typed = ""
        line.forEachIndexed { i, _ ->
            delay(if (still) 0 else 24)
            typed = line.take(i + 1)
        }
    }
    BackHandler(at > 1) { at-- }

    val missing = buildList {
        if (!Allow.has(c, Need.MIC)) add(Need.MIC)
        if (!Allow.has(c, Need.HANDS)) add(Need.HANDS)
        if (!Allow.has(c, Need.NOTICES)) add(Need.NOTICES)
        if (!Allow.has(c, Need.STAY)) add(Need.STAY)
    }

    Bars(true)
    Feet(true)
    Box(Modifier.fillMaxSize().background(Color(0xFF02060A))) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = 36.dp)
                .background(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        0f to HudCyan.copy(alpha = .08f),
                        .55f to Color.Transparent,
                    ),
                ),
        )
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Words("RAJ / SYSTEM", style = Type.smallStrong, color = HudCyan)
                Box(Modifier.weight(1f))
                if (at > 0 && at < 8) Press("Skip", tone = Tone.QUIET) { done() }
            }
            Progress(at.coerceIn(0, 8))

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val orbSize = if (maxHeight < 560.dp) 112.dp else 180.dp
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(.72f).fillMaxWidth(), Alignment.Center) { HudOrb(star, still, orbSize) }
                    AnimatedContent(
                        at,
                        modifier = Modifier.weight(1.28f).fillMaxWidth(),
                        label = "raj-onboarding",
                    ) { stage ->
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            when (stage) {
                                0 -> {
                                    HudCard {
                                        Words("BOOT", style = Type.smallStrong, color = HudCyan)
                                        Words(typed + (if (typed.isNotEmpty()) "|" else ""), Modifier.padding(top = 8.dp), Type.line, HudInk)
                                    }
                                    Box(Modifier.fillMaxWidth().padding(top = 14.dp), Alignment.Center) {
                                        Press("Tap to skip", tone = Tone.QUIET) { at = 1 }
                                    }
                                }
                                1 -> {
                                    HudCard {
                                        Words("System scan", style = Type.line, color = HudInk)
                                        val checks = listOf(
                                            Need.MIC to "Microphone",
                                            Need.HANDS to "Screen access",
                                            Need.NOTICES to "Notifications",
                                            Need.STAY to "Battery access",
                                        )
                                        checks.forEachIndexed { i, (need, label) ->
                                            val ok = beat >= 0 && Allow.has(c, need)
                                            Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 14.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Box(Modifier.size(10.dp).background(if (ok) Color(0xFF45F0A8) else HudAmber, CircleShape))
                                                Words(label, Modifier.padding(start = 10.dp).weight(1f), Type.strong, HudInk)
                                                Words(if (ok) "READY" else "MISSING", style = Type.smallStrong, color = if (ok) Color(0xFF45F0A8) else HudAmber)
                                            }
                                        }
                                        if (missing.isNotEmpty()) {
                                            FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                                                missing.take(4).forEach { need ->
                                                    Press(Allow.name(need), enabled = true) {
                                                        (c as? Activity)?.let { Allow.ask(it, need) }
                                                        beat++
                                                    }
                                                }
                                            }
                                        } else Words("No required permission is missing.", Modifier.padding(top = 12.dp), Type.small, HudDim)
                                    }
                                }
                                2 -> {
                                    HudCard {
                                        Words("Your name", style = Type.line, color = HudInk)
                                        Words("Raj will use this only on this phone.", Modifier.padding(top = 6.dp), Type.small, HudDim)
                                        Field(owner, "What should I call you?", Modifier.padding(top = 14.dp)) { owner = it.take(40) }
                                    }
                                }
                                3 -> {
                                    HudCard {
                                        Words("AI source", style = Type.line, color = HudInk)
                                        Words("Choose Gemini, FreeAI, or Auto.", Modifier.padding(top = 6.dp), Type.small, HudDim)
                                        Choice(
                                            listOf("gemini" to "Gemini", "freeai" to "FreeAI", "auto" to "Auto"),
                                            source,
                                        ) { source = it }
                                    }
                                }
                                4 -> {
                                    HudCard {
                                        Words("Link and test", style = Type.line, color = HudInk)
                                        if (source == "gemini" || source == "auto") {
                                            Words("Gemini key", Modifier.padding(top = 10.dp), Type.strong, HudInk)
                                            Field(geminiKey, "Gemini API key", Modifier.padding(top = 6.dp), done = {}) { geminiKey = it.trim() }
                                        }
                                        if (source == "freeai" || source == "auto") {
                                            Words("FreeAI key", Modifier.padding(top = 10.dp), Type.strong, HudInk)
                                            Field(freeKey, "FreeAI API key", Modifier.padding(top = 6.dp), done = {}) { freeKey = it.trim() }
                                        }
                                        if (source == "auto") Words("Raj will remember the faster source later.", Modifier.padding(top = 8.dp), Type.small, HudDim)
                                        testResult?.let { Words(it, Modifier.padding(top = 10.dp), Type.strong, if (it.startsWith("Linked")) Color(0xFF45F0A8) else HudRed) }
                                        FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                                            Press(if (testing) "Testing..." else "Link and test", tone = Tone.MAIN, enabled = !testing) {
                                                testing = true
                                                testResult = null
                                                testJob = scope.launch {
                                                    val results = mutableListOf<String>()
                                                    if (source == "gemini" || source == "auto") {
                                                        val key = geminiKey
                                                        if (key.isBlank()) results += "Gemini key missing"
                                                        else {
                                                            val started = android.os.SystemClock.elapsedRealtime()
                                                            val (offers, bad) = Tara.talk.check(Wire.GEMINI, key)
                                                            if (bad != null) results += "Gemini failed"
                                                            else {
                                                                val (link, tuneBad) = Tara.talk.tune(Wire.GEMINI, key, offers, prefs.geminiModel) { _, _ -> }
                                                                if (link != null) {
                                                                    Tara.vault.putGemini(key)
                                                                    val ms = android.os.SystemClock.elapsedRealtime() - started
                                                                    results += "Gemini ${ms} ms"
                                                                    Tara.store.prefs.change { it.copy(link = link) }
                                                                } else results += "Gemini ${tuneBad?.snag ?: "not connected"}"
                                                            }
                                                        }
                                                    }
                                                    if (source == "freeai" || source == "auto") {
                                                        val key = freeKey
                                                        if (key.isBlank()) results += "FreeAI key missing"
                                                        else {
                                                            val started = android.os.SystemClock.elapsedRealtime()
                                                            val (offers, bad) = Tara.talk.check(Wire.FREEAI, key)
                                                            if (bad != null) results += "FreeAI failed"
                                                            else {
                                                                val (link, tuneBad) = Tara.talk.tune(Wire.FREEAI, key, offers, null) { _, _ -> }
                                                                if (link != null) {
                                                                    Tara.vault.putFreeAI(key)
                                                                    val ms = android.os.SystemClock.elapsedRealtime() - started
                                                                    results += "FreeAI ${ms} ms"
                                                                    Tara.store.prefs.change { it.copy(link = link) }
                                                                } else results += "FreeAI ${tuneBad?.snag ?: "not connected"}"
                                                            }
                                                        }
                                                    }
                                                    testResult = if (results.any { it.contains(" ms") }) "Linked • " + results.joinToString(" • ") else "Could not link • " + results.joinToString(" • ")
                                                    testing = false
                                                }
                                            }
                                            if (source == "auto") Press("Skip for now", tone = Tone.QUIET) { at = 5 }
                                        }
                                    }
                                }
                                5 -> {
                                    HudCard {
                                        Words("Privacy", style = Type.line, color = HudInk)
                                        Words("What stays on the phone", Modifier.padding(top = 12.dp), Type.strong, HudInk)
                                        Words("Name, routines, notes, remembered answers and sealed keys stay in this phone's app storage.", Modifier.padding(top = 4.dp), Type.small, HudDim)
                                        Words("What can go online", Modifier.padding(top = 12.dp), Type.strong, HudInk)
                                        Words("Only text you ask an AI source to handle. Existing privacy stops remove codes, card numbers and phone numbers before sending.", Modifier.padding(top = 4.dp), Type.small, HudDim)
                                    }
                                }
                                6 -> {
                                    HudCard {
                                        Words("Language", style = Type.line, color = HudInk)
                                        Choice(
                                            listOf("hinglish" to "Hinglish", "hi-IN" to "Hindi", "en-IN" to "English"),
                                            language,
                                        ) { language = it }
                                    }
                                }
                                7 -> {
                                    HudCard {
                                        Words("Voice and persona", style = Type.line, color = HudInk)
                                        Choice(
                                            listOf("calm" to "Calm", "friendly" to "Friendly", "direct" to "Direct"),
                                            persona,
                                        ) { persona = it }
                                        VoicePreview(language)
                                        Words("Spoken replies stay short and use the user's language.", Modifier.padding(top = 10.dp), Type.small, HudDim)
                                    }
                                }
                                8 -> {
                                    HudCard {
                                        Words("Raj is ready", style = Type.line, color = HudInk)
                                        Words(if (owner.isBlank()) "Tap Start to begin." else "Welcome, $owner.", Modifier.padding(top = 8.dp), Type.line, HudCyan)
                                        Words("You can change every permission and AI setting later.", Modifier.padding(top = 6.dp), Type.small, HudDim)
                                        Press("Start", Modifier.padding(top = 16.dp), tone = Tone.MAIN) {
                                            testJob?.cancel()
                                            Tara.store.prefs.change {
                                                it.copy(
                                                    met = true,
                                                    ownerName = owner.trim(),
                                                    aiSource = source,
                                                    language = language,
                                                    persona = persona,
                                                )
                                            }
                                            done()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (at in 1..7) {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(10.dp)) {
                    if (at > 1) Press("Back", tone = Tone.QUIET) { at-- }
                    Box(Modifier.weight(1f))
                    Press("Continue", tone = Tone.MAIN, enabled = at != 4 || testResult?.startsWith("Linked") == true || source == "auto") {
                        when (at) {
                            2 -> Tara.store.prefs.change { it.copy(ownerName = owner.trim()) }
                            3 -> Tara.store.prefs.change { it.copy(aiSource = source) }
                            6 -> Tara.store.prefs.change { it.copy(language = language) }
                            7 -> Tara.store.prefs.change { it.copy(persona = persona) }
                        }
                        at++
                    }
                }
            }
        }
    }
}

@Composable
private fun VoicePreview(language: String) {
    val c = LocalContext.current
    var voice by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        val tts = TextToSpeech(c) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val locale = if (language == "hi-IN" || language == "hinglish") Locale("hi", "IN") else Locale.ENGLISH
                voice?.language = locale
            }
        }
        voice = tts
        onDispose { tts.stop(); tts.shutdown() }
    }
    Press("Preview voice", Modifier.padding(top = 12.dp), tone = Tone.PLAIN) {
        val locale = if (language == "hi-IN" || language == "hinglish") Locale("hi", "IN") else Locale.ENGLISH
        voice?.language = locale
        val text = if (locale.language == "hi") "Namaste, main Raj hoon." else "Hello, I'm Raj."
        voice?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "raj-preview")
    }
}

package fr.lecnote.ui.screens

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.lecnote.LecNoteApplication
import fr.lecnote.data.NoteSetup
import fr.lecnote.data.Stats
import fr.lecnote.input.NoteInput
import fr.lecnote.music.Clef
import fr.lecnote.music.ClefMode
import fr.lecnote.music.KeySignature
import fr.lecnote.music.NoteNaming
import fr.lecnote.music.Pitch
import fr.lecnote.notes.KeyFeedback
import fr.lecnote.notes.NoteConfig
import fr.lecnote.notes.NoteGenerator
import fr.lecnote.notes.NoteKind
import fr.lecnote.notes.NoteTrainer
import fr.lecnote.notes.SessionMode
import fr.lecnote.ui.keyboard.PianoKeyboard
import fr.lecnote.ui.staff.NoteStaff
import fr.lecnote.ui.staff.StaffChord
import fr.lecnote.ui.theme.FeedbackColors

private val LEDGER_LABELS = listOf("Dans la portée", "+1 ligne", "+2 lignes", "+3 lignes", "Personnalisée")
private val INTERVAL_NAMES = listOf("Unisson", "Seconde", "Tierce", "Quarte", "Quinte", "Sixte", "Septième", "Octave")

fun NoteSetup.range(): IntRange {
    if (ledger >= 0) return mode.rangeForLedger(ledger)
    val max = mode.maxRange
    val lo = customLow.coerceIn(max)
    val hi = customHigh.coerceIn(max)
    return if (hi - lo >= 2) lo..hi else mode.rangeForLedger(1)
}

/** Les notes les plus ratées d'une clé (pour « Mes erreurs »). */
fun reviewPool(stats: Stats, mode: ClefMode): List<Pair<Clef, Pitch>> =
    stats.notes.entries
        .filter { it.key.startsWith("${mode.name}:") && it.value.errors > 0 }
        .sortedByDescending { it.value.errorRate }
        .take(12)
        .mapNotNull { (k, _) ->
            val p = k.split(":")
            val clef = Clef.entries.firstOrNull { it.name == p.getOrNull(1) } ?: return@mapNotNull null
            clef to Pitch(p[2].toInt(), p[3].toInt())
        }

private fun keyLabel(k: Int, naming: NoteNaming) = when (k) {
    NoteSetup.KEY_NONE -> "Aucune"
    NoteSetup.KEY_RANDOM -> "Au hasard"
    0 -> "Do"
    else -> KeySignature(k).majorName(naming).substringBefore(" ") +
        " (" + (if (k > 0) "$k♯" else "${-k}♭") + ")"
}

@Composable
fun NoteSetupScreen(app: LecNoteApplication, onBack: () -> Unit, onStart: (NoteConfig, Boolean) -> Unit) {
    var setup by remember { mutableStateOf(app.settings.noteSetup()) }
    val settings by app.settings.settings.collectAsState()
    val stats by app.stats.stats.collectAsState()
    val naming = settings.naming
    var progressionLevel by remember(setup.mode) { mutableIntStateOf(app.settings.progressionLevel(setup.mode)) }

    // Les modes « progression » et « mes erreurs » ne concernent que les notes seules.
    val sessions = if (setup.kind == NoteKind.SINGLE) SessionMode.entries else listOf(SessionMode.COUNT, SessionMode.TIMED)
    val session = if (setup.session in sessions) setup.session else SessionMode.COUNT
    val pool = remember(stats, setup.mode) { reviewPool(stats, setup.mode) }
    val usesRange = session == SessionMode.COUNT || session == SessionMode.TIMED
    val canStart = session != SessionMode.REVIEW || pool.size >= 2

    Scaffold(topBar = { BackTopBar("Lecture de notes", onBack) }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        ) {
            Section("Exercice") {
                ChipChoice(NoteKind.entries, setup.kind, { it.label }) { setup = setup.copy(kind = it) }
            }
            Section("Clé") {
                ChipChoice(ClefMode.entries, setup.mode, { it.label }) { m ->
                    setup = setup.copy(mode = m, customLow = m.rangeForLedger(1).first, customHigh = m.rangeForLedger(1).last)
                }
            }
            Section("Déroulement") {
                ChipChoice(sessions, session, { it.label }) { setup = setup.copy(session = it) }
                when (session) {
                    SessionMode.COUNT -> {
                        Spacer(Modifier.height(6.dp))
                        ChipChoice(listOf(10, 20, 50, 0), setup.count, { if (it == 0) "Illimité" else "$it" }) {
                            setup = setup.copy(count = it)
                        }
                    }
                    SessionMode.TIMED -> {
                        Spacer(Modifier.height(6.dp))
                        ChipChoice(listOf(30, 60, 120), setup.timeLimitSec, { "$it s" }) { setup = setup.copy(timeLimitSec = it) }
                        val best = stats.timedBest["${setup.mode.name}:${setup.kind.name}:${setup.timeLimitSec}"]
                        Hint(if (best != null) "Record : $best ${setup.kind.unit} justes" else "Un maximum de bonnes réponses avant la fin du temps !")
                    }
                    SessionMode.PROGRESSION -> {
                        val n = NoteGenerator.landmarks(setup.mode).size + progressionLevel
                        Hint("Commence par quelques notes repères, puis une nouvelle note s'ajoute dès que tu maîtrises les précédentes. Notes débloquées : $n / ${NoteGenerator.progressionOrder(setup.mode).size}.")
                        if (progressionLevel > 0) TextButton(onClick = {
                            app.settings.setProgressionLevel(setup.mode, 0); progressionLevel = 0
                        }) { Text("Recommencer la progression") }
                    }
                    SessionMode.REVIEW -> Hint(
                        if (pool.size >= 2) "Session avec tes ${pool.size} notes les plus ratées : " +
                            pool.joinToString(", ") { naming.name(it.second) }
                        else "Pas encore assez d'erreurs enregistrées pour cette clé. Fais d'abord quelques sessions !"
                    )
                }
            }
            if (usesRange) {
                Section("Armure") {
                    val keys = listOf(NoteSetup.KEY_NONE) + (-4..4).filter { it != 0 } + NoteSetup.KEY_RANDOM
                    ChipChoice(keys, setup.key, { keyLabel(it, naming) }) { setup = setup.copy(key = it) }
                }
                Section("Tessiture") {
                    ChipChoice((0..4).toList(), if (setup.ledger < 0) 4 else setup.ledger, { LEDGER_LABELS[it] }) { i ->
                        setup = if (i == 4) {
                            val r = setup.range()
                            setup.copy(ledger = -1, customLow = r.first, customHigh = r.last)
                        } else setup.copy(ledger = i)
                    }
                    val r = setup.range()
                    if (setup.ledger < 0) {
                        val max = setup.mode.maxRange
                        RangeSlider(
                            value = r.first.toFloat()..r.last.toFloat(),
                            onValueChange = { v -> setup = setup.copy(customLow = v.start.toInt(), customHigh = v.endInclusive.toInt()) },
                            valueRange = max.first.toFloat()..max.last.toFloat(),
                            steps = max.last - max.first - 1,
                        )
                    }
                    Text("De ${naming.name(Pitch(r.first))} à ${naming.name(Pitch(r.last))}", style = MaterialTheme.typography.bodyMedium)
                    val ks = setup.keyChoice.fixed ?: KeySignature.NONE
                    NoteStaff(
                        mode = setup.mode,
                        range = r,
                        keySig = ks,
                        chords = listOf(
                            StaffChord(setup.mode.stavesFor(r.first).last(), listOf(Pitch(r.first)), listOf(MaterialTheme.colorScheme.primary), 0.15f),
                            StaffChord(setup.mode.stavesFor(r.last).first(), listOf(Pitch(r.last)), listOf(MaterialTheme.colorScheme.primary), 0.85f),
                        ),
                        staffColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().height(if (setup.mode == ClefMode.GRAND) 190.dp else 130.dp).padding(top = 8.dp),
                    )
                }
                Section("Options") {
                    if (setup.key == NoteSetup.KEY_NONE && setup.kind != NoteKind.MELODY) {
                        SwitchRow("Altérations (♯ ♭)", setup.accidentals, "Dièses et bémols : réponse sur les touches noires") {
                            setup = setup.copy(accidentals = it)
                        }
                    }
                    SwitchRow("Son du piano", setup.sound) { setup = setup.copy(sound = it) }
                }
            } else {
                Section("Options") {
                    SwitchRow("Son du piano", setup.sound) { setup = setup.copy(sound = it) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                enabled = canStart,
                onClick = {
                    val s = setup.copy(session = session)
                    app.settings.saveNoteSetup(s)
                    onStart(
                        NoteConfig(
                            mode = s.mode,
                            range = s.range(),
                            accidentals = s.accidentals && s.kind != NoteKind.MELODY,
                            count = if (session == SessionMode.COUNT) s.count else 0,
                            kind = s.kind,
                            session = session,
                            keys = s.keyChoice,
                            timeLimitSec = s.timeLimitSec,
                            pool = if (session == SessionMode.REVIEW) pool else null,
                        ),
                        s.sound,
                    )
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("Commencer", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
}

@Composable
fun NoteTrainingScreen(app: LecNoteApplication, config: NoteConfig, sound: Boolean, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val trainer = remember(config) { NoteTrainer(config, app.stats, app.settings, app.sound, scope, sound) }
    val settings by app.settings.settings.collectAsState()
    val s = trainer.state
    val cfg = trainer.config
    val q = s.question
    val view = LocalView.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val naming = settings.naming

    // Accords : le micro ne sait reconnaître qu'une note à la fois.
    val micAllowed = cfg.kind != NoteKind.CHORD && cfg.kind != NoteKind.INTERVAL
    ExternalNotes(app, enableMic = micAllowed) { input ->
        var midi = input.midi
        if (input.source == NoteInput.Source.MIC && settings.micOctaveTolerant) {
            trainer.expectedMidis().firstOrNull { Math.floorMod(it - midi, 12) == 0 }?.let { midi = it }
        }
        val external = input.source == NoteInput.Source.MIC || !settings.midiEcho
        trainer.onKey(midi, external = external)
    }

    val blink = rememberInfiniteTransition(label = "blink")
    val blinkAlpha by blink.animateFloat(
        initialValue = 1f, targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "alpha",
    )

    val highlights = buildMap {
        s.reveal.forEach { put(it, FeedbackColors.reveal.copy(alpha = blinkAlpha)) }
        if (cfg.kind != NoteKind.MELODY) s.found.forEach { put(q.midis[it], FeedbackColors.correct.copy(alpha = 0.6f)) }
        s.pressed?.let { (m, f) -> put(m, if (f == KeyFeedback.CORRECT) FeedbackColors.correct else FeedbackColors.wrong) }
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val wrongNow = s.pressed?.second == KeyFeedback.WRONG
    val chords: List<StaffChord> = if (cfg.kind == NoteKind.MELODY) {
        val n = q.pitches.size
        q.pitches.mapIndexed { i, p ->
            val c = when {
                i in s.found -> if (i in s.missedIdx) FeedbackColors.off else FeedbackColors.correct
                i == s.melodyIndex -> if (wrongNow) FeedbackColors.wrong else MaterialTheme.colorScheme.primary
                else -> ink
            }
            StaffChord(q.clef, listOf(p), listOf(c), if (n == 1) 0.5f else i / (n - 1f), filled = true)
        }
    } else {
        val colors = q.pitches.indices.map { i ->
            when {
                i in s.found && s.wrongThisQuestion -> FeedbackColors.reveal
                i in s.found -> FeedbackColors.correct
                wrongNow -> FeedbackColors.wrong
                else -> ink
            }
        }
        listOf(StaffChord(q.clef, q.pitches, colors, 0.45f))
    }

    val title = when (cfg.session) {
        SessionMode.TIMED -> "${cfg.mode.label} · ${s.remainingSec ?: cfg.timeLimitSec} s"
        SessionMode.PROGRESSION -> "${cfg.mode.label} · ${s.progressionSize} notes"
        else -> if (cfg.kind == NoteKind.SINGLE) cfg.mode.label else "${cfg.kind.label} · ${cfg.mode.label}"
    }

    Scaffold(
        topBar = {
            BackTopBar(
                title = title,
                onBack = { trainer.finish(); onBack() },
                actions = {
                    InputStatus(app, enableMic = micAllowed)
                    val open = cfg.session == SessionMode.PROGRESSION || cfg.session == SessionMode.REVIEW || (cfg.session == SessionMode.COUNT && cfg.count == 0)
                    if (open && s.answered > 0) TextButton(onClick = { trainer.finish() }) { Text("Terminer") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val total = if (cfg.session == SessionMode.COUNT && cfg.count > 0) "${s.number.coerceAtMost(cfg.count)}/${cfg.count}" else "${s.number}"
                Stat(cfg.kind.label.substringBefore(" ").removeSuffix("s"), total)
                Stat("Réussite", if (s.answered == 0) "–" else "${s.percent} %")
                Stat("Série", "${s.streak}")
                Stat("Temps moyen", if (s.meanMs == 0L) "–" else "%.1f s".format(s.meanMs / 1000.0))
            }
            if (s.message != null) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text(s.message, modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.titleSmall)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                NoteStaff(
                    mode = cfg.mode,
                    range = cfg.range,
                    keySig = q.keySig,
                    chords = chords,
                    staffColor = ink,
                    wide = cfg.kind == NoteKind.MELODY,
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                )
            }
            Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.Center) {
                val text = when {
                    s.wrongThisQuestion && !s.noteSolved -> when (cfg.kind) {
                        NoteKind.MELODY -> "C'est ${naming.name(q.pitches[s.melodyIndex])}"
                        NoteKind.SINGLE -> "C'est ${naming.name(q.pitch)}"
                        else -> q.pitches.sortedBy { it.diatonic }.joinToString(" – ") { naming.name(it) }
                    }
                    s.noteSolved && cfg.kind == NoteKind.INTERVAL -> {
                        val d = kotlin.math.abs(q.pitches[1].diatonic - q.pitches[0].diatonic)
                        INTERVAL_NAMES.getOrElse(d) { "" }
                    }
                    s.noteSolved && cfg.kind == NoteKind.CHORD -> q.pitches.sortedBy { it.diatonic }.joinToString(" – ") { naming.name(it, false) }
                    q.keySig.fifths != 0 && s.number <= 1 && !s.noteSolved -> "Armure : ${q.keySig.majorName(naming)}"
                    else -> null
                }
                if (text != null) {
                    Text(text, style = MaterialTheme.typography.titleMedium, color = FeedbackColors.reveal, fontWeight = FontWeight.Bold)
                }
            }
            PianoKeyboard(
                low = trainer.keyboardRange.first,
                high = trainer.keyboardRange.last,
                highlights = highlights,
                label = { m ->
                    val p = Pitch.fromMidi(m)
                    when {
                        settings.showKeyNames -> naming.name(p, withOctave = p.step == 0)
                        p.step == 0 && p.octave == 4 -> naming.name(p)  // repère : Do central
                        else -> null
                    }
                },
                onKey = { m, _ ->
                    if (settings.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    trainer.onKey(m)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (landscape) 0.48f else 0.36f)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }

    if (s.finished) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(if (s.timedRecord) "Nouveau record !" else "Session terminée") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (cfg.session == SessionMode.TIMED) {
                        Text("${s.correctFirstTry} ${cfg.kind.unit} justes en ${cfg.timeLimitSec} s", style = MaterialTheme.typography.titleLarge)
                        if (!s.timedRecord && s.timedBest > 0) Text("Record : ${s.timedBest}")
                    }
                    Text("${s.correctFirstTry} réussies du premier coup sur ${s.answered}", style = MaterialTheme.typography.bodyLarge)
                    Text("Réussite : ${s.percent} %", style = MaterialTheme.typography.titleMedium)
                    if (s.meanMs > 0) Text("Temps moyen : %.1f s".format(s.meanMs / 1000.0))
                    Text("Meilleure série : ${s.bestStreak}")
                }
            },
            confirmButton = { Button(onClick = { trainer.restart() }) { Text("Rejouer") } },
            dismissButton = { TextButton(onClick = onBack) { Text("Terminer") } },
        )
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

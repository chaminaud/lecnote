package fr.lecnote.ui.screens

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.lecnote.LecNoteApplication
import fr.lecnote.data.RhythmSetup
import fr.lecnote.music.Pitch
import fr.lecnote.rhythm.DictationTrainer
import fr.lecnote.rhythm.HitGrade
import fr.lecnote.rhythm.RhythmKind
import fr.lecnote.ui.keyboard.PianoKeyboard
import fr.lecnote.rhythm.RhythmLevel
import fr.lecnote.rhythm.RhythmPhase
import fr.lecnote.rhythm.RhythmScore
import fr.lecnote.rhythm.RhythmTrainer
import fr.lecnote.ui.staff.RhythmStaff
import fr.lecnote.ui.theme.FeedbackColors
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun RhythmSetupScreen(app: LecNoteApplication, onBack: () -> Unit, onStart: (RhythmSetup) -> Unit) {
    var setup by remember { mutableStateOf(app.settings.rhythmSetup()) }
    Scaffold(topBar = { BackTopBar("Lecture de rythme", onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Section("Exercice") {
                for (k in RhythmKind.entries) {
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = setup.kind == k, onClick = { setup = setup.copy(kind = k) })
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = setup.kind == k, onClick = null)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(k.label, style = MaterialTheme.typography.bodyLarge)
                            Text(k.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (setup.kind == RhythmKind.PITCHED) {
                    Spacer(Modifier.height(6.dp))
                    ChipChoice(listOf(false, true), setup.bass, { if (it) "Clé de Fa" else "Clé de Sol" }) { setup = setup.copy(bass = it) }
                }
            }
            Section("Niveau") {
                for (l in RhythmLevel.entries) {
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = setup.level == l, onClick = { setup = setup.copy(level = l) })
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = setup.level == l, onClick = null)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(l.label, style = MaterialTheme.typography.bodyLarge)
                            Text(l.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Section("Mesure") {
                ChipChoice(listOf(2, 3, 4), setup.beats, { "$it/4" }) { setup = setup.copy(beats = it) }
            }
            Section("Tempo : ${setup.tempo} BPM") {
                Slider(
                    value = setup.tempo.toFloat(),
                    onValueChange = { setup = setup.copy(tempo = (it / 5).roundToInt() * 5) },
                    valueRange = 40f..140f,
                )
            }
            Section("Nombre de mesures") {
                val choices = if (setup.kind == RhythmKind.DICTATION) listOf(1, 2) else listOf(1, 2, 3, 4)
                ChipChoice(choices, setup.measures.coerceAtMost(choices.last()), { "$it" }) { setup = setup.copy(measures = it) }
            }
            Section("Options") {
                SwitchRow("Métronome pendant l'exercice", setup.metronome, "Le décompte est toujours joué") {
                    setup = setup.copy(metronome = it)
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { app.settings.saveRhythmSetup(setup); onStart(setup) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("Commencer", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun gradeColor(g: HitGrade) = when (g) {
    HitGrade.PERFECT -> FeedbackColors.correct
    HitGrade.GOOD -> FeedbackColors.good
    HitGrade.OFF -> FeedbackColors.off
    HitGrade.WRONG_NOTE -> FeedbackColors.wrongNote
    HitGrade.MISSED -> FeedbackColors.wrong
}

@Composable
fun RhythmTrainingScreen(app: LecNoteApplication, setup: RhythmSetup, onBack: () -> Unit) {
    if (setup.kind == RhythmKind.DICTATION) {
        DictationScreen(app, setup, onBack)
        return
    }
    val scope = rememberCoroutineScope()
    val trainer = remember(setup) {
        RhythmTrainer(setup, app.stats, app.sound, scope) { app.settings.settings.value.latencyMs }
    }
    DisposableEffect(trainer) { onDispose { trainer.stop() } }
    val settings by app.settings.settings.collectAsState()
    val view = LocalView.current
    val phase = trainer.phase
    val score = trainer.score

    // Rafraîchissement du curseur à chaque image pendant la lecture.
    var frameTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(phase) {
        if (phase == RhythmPhase.PLAYING || phase == RhythmPhase.LISTENING) {
            while (true) withFrameNanos { frameTick = it }
        }
    }

    // Clavier MIDI : chaque note jouée compte comme une frappe (avec sa hauteur), horodatée par le clavier.
    ExternalNotes(app, enableMic = false) { input ->
        trainer.tap(input.nanos, input.midi, external = !settings.midiEcho)
    }

    val noteColors = remember(score) {
        score?.hits?.mapIndexed { i, h -> i to gradeColor(h.grade) }?.toMap() ?: emptyMap()
    }

    Scaffold(topBar = {
        BackTopBar("${setup.level.label} · ${setup.beats}/4 · ${setup.tempo} BPM", { trainer.stop(); onBack() }) {
            InputStatus(app, enableMic = false)
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            ) {
                RhythmStaff(
                    exercise = trainer.exercise,
                    color = MaterialTheme.colorScheme.onSurface,
                    noteColors = noteColors,
                    cursorTick = { frameTick; trainer.cursorTick() },
                    cursorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    modifier = Modifier.padding(top = 8.dp),
                )
                StatusText(phase, trainer.countIn)
                if (score != null && (phase == RhythmPhase.RESULT || phase == RhythmPhase.IDLE)) ResultCard(score)
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val busy = phase == RhythmPhase.COUNT_IN || phase == RhythmPhase.PLAYING ||
                    phase == RhythmPhase.LISTEN_COUNT_IN || phase == RhythmPhase.LISTENING
                val pad = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                OutlinedButton(onClick = { trainer.listen() }, enabled = !busy, contentPadding = pad, modifier = Modifier.weight(1f)) {
                    Text("Écouter", maxLines = 1, softWrap = false)
                }
                OutlinedButton(onClick = { trainer.newExercise() }, enabled = !busy, contentPadding = pad, modifier = Modifier.weight(1f)) {
                    Text("Nouveau", maxLines = 1, softWrap = false)
                }
                // Bouton principal plus large pour que « Recommencer » tienne sur une ligne.
                if (busy) {
                    Button(onClick = { trainer.stop() }, contentPadding = pad, modifier = Modifier.weight(1.5f)) {
                        Text("Arrêter", maxLines = 1, softWrap = false)
                    }
                } else {
                    Button(onClick = { trainer.start() }, contentPadding = pad, modifier = Modifier.weight(1.5f)) {
                        Text(if (score == null) "Commencer" else "Recommencer", maxLines = 1, softWrap = false)
                    }
                }
            }
            if (trainer.pitched) {
                val clef = trainer.exercise.clef!!
                val lo = Pitch(clef.bottomLine - 2).midi
                val hi = Pitch(clef.topLine + 2).midi
                PianoKeyboard(
                    low = lo, high = hi,
                    highlights = emptyMap(),
                    label = { m ->
                        val p = Pitch.fromMidi(m)
                        if (settings.showKeyNames) settings.naming.name(p, withOctave = p.step == 0)
                        else if (p.step == 0 && p.octave == 4) settings.naming.name(p) else null
                    },
                    onKey = { m, nanos ->
                        if (settings.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        trainer.tap(nanos, m)
                    },
                    modifier = Modifier.fillMaxWidth().height(170.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                )
            } else {
                TapPad(
                    active = phase == RhythmPhase.COUNT_IN || phase == RhythmPhase.PLAYING,
                    onTap = { nanos ->
                        if (settings.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        trainer.tap(nanos)
                    },
                    modifier = Modifier.fillMaxWidth().height(170.dp).padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun StatusText(phase: RhythmPhase, countIn: Int) {
    val text = when (phase) {
        RhythmPhase.IDLE -> "Lis la partition, puis appuie sur Commencer. Après le décompte, joue chaque note au bon moment."
        RhythmPhase.COUNT_IN, RhythmPhase.LISTEN_COUNT_IN -> "Décompte… $countIn"
        RhythmPhase.PLAYING -> "À toi !"
        RhythmPhase.LISTENING -> "Écoute…"
        RhythmPhase.RESULT -> ""
    }
    if (text.isNotEmpty()) {
        Text(
            text,
            style = if (phase == RhythmPhase.IDLE) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.headlineSmall,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ResultCard(score: RhythmScore) {
    Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${score.percent} %", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Legend(FeedbackColors.correct, "Parfait ${score.perfect}")
                Legend(FeedbackColors.good, "Bien ${score.good}")
                Legend(FeedbackColors.wrong, "Raté ${score.missed}")
            }
            if (score.wrongNotes > 0) Legend(FeedbackColors.wrongNote, "Fausses notes ${score.wrongNotes}")
            if (score.extraTaps > 0) Text("Frappes en trop : ${score.extraTaps}")
            score.meanDeltaMs?.let { d ->
                val ms = abs(d).roundToInt()
                Text(
                    when {
                        ms < 15 -> "Placement moyen : bien en place"
                        d < 0 -> "Tu es en avance de $ms ms en moyenne"
                        else -> "Tu es en retard de $ms ms en moyenne"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "Orange = frappe imprécise, rouge = note manquée.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        Text(text, modifier = Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Gros pavé de frappe : l'instant est pris au moment du contact (horodatage de l'événement tactile). */
@Composable
fun TapPad(active: Boolean, onTap: (Long) -> Unit, modifier: Modifier = Modifier, label: String = "TAPE ICI") {
    val pulse = remember { Animatable(1f) }
    val currentOnTap by rememberUpdatedState(onTap)
    val scope = rememberCoroutineScope()
    val bg = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier
            .scale(pulse.value)
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val ageMs = SystemClock.uptimeMillis() - down.uptimeMillis
                    currentOnTap(System.nanoTime() - ageMs.coerceAtLeast(0) * 1_000_000L)
                    scope.launch {
                        pulse.snapTo(0.96f)
                        pulse.animateTo(1f)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}


@Composable
fun DictationScreen(app: LecNoteApplication, setup: RhythmSetup, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val trainer = remember(setup) { DictationTrainer(setup, app.stats, app.sound, scope) }
    DisposableEffect(trainer) { onDispose { trainer.stop() } }
    val chosen = trainer.chosen

    Scaffold(topBar = {
        BackTopBar("Dictée · ${setup.level.label} · ${setup.tempo} BPM", { trainer.stop(); onBack() }) {
            if (trainer.asked > 0) Text("${trainer.correct}/${trainer.asked}", modifier = Modifier.padding(end = 16.dp), style = MaterialTheme.typography.titleMedium)
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Text(
                if (chosen == null) "Écoute le rythme, puis touche la partition qui correspond."
                else if (chosen == trainer.answerIndex) "Bravo !" else "Non : la bonne réponse est en vert.",
                style = if (chosen == null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleLarge,
                color = when {
                    chosen == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    chosen == trainer.answerIndex -> FeedbackColors.correct
                    else -> FeedbackColors.wrong
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                trainer.options.forEachIndexed { i, ex ->
                    val border = when {
                        chosen == null -> null
                        i == trainer.answerIndex -> FeedbackColors.correct
                        i == chosen -> FeedbackColors.wrong
                        else -> null
                    }
                    Card(
                        onClick = { trainer.choose(i) },
                        enabled = chosen == null,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        border = border?.let { androidx.compose.foundation.BorderStroke(3.dp, it) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${'A' + i}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 12.dp))
                            RhythmStaff(
                                exercise = ex,
                                color = MaterialTheme.colorScheme.onSurface,
                                noteColors = emptyMap(),
                                cursorTick = { null },
                                cursorColor = Color.Transparent,
                                maxSpaceDp = 9f,
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { trainer.play() }, enabled = !trainer.playing, modifier = Modifier.weight(1f).height(52.dp)) {
                    Text(if (trainer.playing) "Écoute…" else "Écouter", maxLines = 1)
                }
                Button(onClick = { trainer.next() }, enabled = chosen != null, modifier = Modifier.weight(1f).height(52.dp)) {
                    Text("Suivant", maxLines = 1)
                }
            }
        }
    }
}

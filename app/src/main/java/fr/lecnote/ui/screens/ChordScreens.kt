package fr.lecnote.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.lecnote.LecNoteApplication
import fr.lecnote.chords.ChordConfig
import fr.lecnote.chords.ChordExercise
import fr.lecnote.chords.ChordGenerator
import fr.lecnote.chords.ChordLessons
import fr.lecnote.chords.ChordTrainer
import fr.lecnote.input.NoteInput
import fr.lecnote.music.Chord
import fr.lecnote.music.ChordQuality
import fr.lecnote.music.ClefMode
import fr.lecnote.music.KeySignature
import fr.lecnote.music.NoteNaming
import fr.lecnote.music.Pitch
import fr.lecnote.ui.keyboard.PianoKeyboard
import fr.lecnote.ui.staff.NoteStaff
import fr.lecnote.ui.staff.StaffChord
import fr.lecnote.ui.theme.FeedbackColors

private val LEVEL_DESC = listOf(
    "Majeurs et mineurs",
    "+ diminués et augmentés",
    "+ accords de septième",
    "+ renversements",
)

/** Clavier des exercices d'accords : Do4 à Si5. */
private const val KB_LOW = 60
private const val KB_HIGH = 83

@Composable
fun ChordHomeScreen(
    app: LecNoteApplication,
    onBack: () -> Unit,
    onLesson: (String) -> Unit,
    onExercise: (ChordConfig) -> Unit,
) {
    val stats by app.stats.stats.collectAsState()
    var level by remember { mutableIntStateOf(app.settings.chordLevel()) }
    Scaffold(topBar = { BackTopBar("Accords", onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Section("Niveau") {
                ChipChoice((1..4).toList(), level, { "Niveau $it" }) { level = it; app.settings.setChordLevel(it) }
                Text(LEVEL_DESC.take(level).joinToString(" ") , style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            Section("S'entraîner") {
                for (ex in ChordExercise.entries) {
                    val st = stats.chords["${ex.name}:L$level"]
                    Card(
                        onClick = { onExercise(ChordConfig(ex, level)) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(ex.label, style = MaterialTheme.typography.titleMedium)
                                Text(ex.description, style = MaterialTheme.typography.bodySmall)
                            }
                            if (st != null) Text("${st.mean} %", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            Section("Leçons") {
                for (l in ChordLessons.all) {
                    val locked = l.level > level
                    Card(
                        onClick = { onLesson(l.id) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    ) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                                color = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            Text("niv. ${l.level}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChordLessonScreen(app: LecNoteApplication, lessonId: String, onBack: () -> Unit, onPractice: (ChordConfig) -> Unit) {
    val lesson = remember(lessonId) { ChordLessons.byId(lessonId) }
    val settings by app.settings.settings.collectAsState()
    val naming = settings.naming
    val scope = rememberCoroutineScope()
    val player = remember { ChordTrainer(ChordConfig(ChordExercise.PLAY, 4), app.stats, app.sound, scope, playSound = false) }
    var root by remember { mutableStateOf(lesson.exampleRoot) }
    var quality by remember { mutableStateOf(lesson.quality) }
    var inversion by remember { mutableIntStateOf(0) }

    val chord = remember(root, quality, inversion) {
        var d = 28
        while (Math.floorMod(d, 7) != root.first) d++
        Chord(Pitch(d, root.second), quality, inversion.coerceAtMost(quality.size - 1))
    }
    val voicing = ChordGenerator.keyboardVoicing(chord)
    val roles = listOf("fondamentale", "tierce", "quinte", "septième")

    Scaffold(topBar = { BackTopBar(lesson.title, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (lesson.formula != null) {
                Card(Modifier.fillMaxWidth().padding(vertical = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Text(lesson.formula, Modifier.padding(14.dp), style = MaterialTheme.typography.titleSmall)
                }
            }
            for (p in lesson.paragraphs) Text(p, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 5.dp))

            Section("Exemple") {
                if (lesson.id == "build" || lesson.inversions) {
                    ChipChoice(ChordQuality.entries, quality, { it.label }) { quality = it; inversion = inversion.coerceAtMost(it.size - 1) }
                    Spacer(Modifier.height(6.dp))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in Chord.ROOTS) {
                        val c = Chord(Pitch(28 + r.first, r.second), quality)
                        if (!c.valid) continue
                        androidx.compose.material3.FilterChip(
                            selected = r == root, onClick = { root = r },
                            label = { Text(naming.name(Pitch(r.first, r.second), withOctave = false)) },
                        )
                    }
                }
                if (lesson.inversions) {
                    ChipChoice((0 until quality.size).toList(), inversion, { Chord.INVERSION_NAMES[it] }) { inversion = it }
                }
                Text(
                    chord.name(naming) + if (chord.inversion > 0) ", ${chord.inversionName()}" else "",
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    chord.pitches.joinToString("  –  ") { p ->
                        val role = roles[chord.rootPosition.indexOfFirst { it.step == p.step }]
                        "${naming.name(p, false)} ($role)"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                NoteStaff(
                    mode = ClefMode.TREBLE, range = 26..44, keySig = KeySignature.NONE,
                    chords = listOf(StaffChord(fr.lecnote.music.Clef.TREBLE, chord.pitches, chord.pitches.map { MaterialTheme.colorScheme.primary }, 0.4f)),
                    staffColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                )
                PianoKeyboard(
                    low = KB_LOW, high = KB_HIGH,
                    highlights = voicing.associateWith { MaterialTheme.colorScheme.primary.copy(alpha = 0.75f) },
                    label = { m -> if (m in voicing) naming.name(chord.pitches[voicing.indexOf(m)], false) else null },
                    onKey = { m, _ -> app.sound.playPiano(m) },
                    minWhiteWidthDp = 24f,
                    modifier = Modifier.fillMaxWidth().height(140.dp).padding(vertical = 6.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { player.playBlock(chord) }, modifier = Modifier.weight(1f)) { Text("Plaqué") }
                    OutlinedButton(onClick = { player.playArpeggio(chord) }, modifier = Modifier.weight(1f)) { Text("Arpège") }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val only = if (lesson.id == "build" || lesson.inversions) null else listOf(lesson.quality)
                    onPractice(ChordConfig(ChordExercise.PLAY, if (lesson.inversions) 4 else maxOf(lesson.level, 1), only))
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(if (lesson.inversions) "S'entraîner aux renversements" else if (lesson.id == "build") "S'entraîner" else "S'entraîner : ${lesson.quality.label.lowercase()}") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChordTrainingScreen(app: LecNoteApplication, config: ChordConfig, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val trainer = remember(config) { ChordTrainer(config, app.stats, app.sound, scope) }
    val settings by app.settings.settings.collectAsState()
    val naming = settings.naming
    val s = trainer.state
    val chord = s.chord
    val view = LocalView.current

    if (config.exercise == ChordExercise.PLAY) {
        ExternalNotes(app, enableMic = false) { input ->
            trainer.onKey(input.midi, external = input.source == NoteInput.Source.MIC || !settings.midiEcho)
        }
    }

    val blink = rememberInfiniteTransition(label = "blink")
    val blinkAlpha by blink.animateFloat(1f, 0.3f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "a")
    val voicing = ChordGenerator.keyboardVoicing(chord)
    val ink = MaterialTheme.colorScheme.onSurface
    val title = config.exercise.label + if (config.only != null) " · " + config.only.joinToString { it.label.lowercase() } else " · niveau ${config.level}"

    Scaffold(topBar = {
        BackTopBar(title, { trainer.finish(); onBack() }) {
            if (config.exercise == ChordExercise.PLAY) InputStatus(app, enableMic = false)
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Accord ${s.number.coerceAtMost(config.count)}/${config.count}", style = MaterialTheme.typography.titleSmall)
                Text("Réussite ${if (s.answered == 0) "–" else "${s.percent} %"}", style = MaterialTheme.typography.titleSmall)
                Text("Série ${s.streak}", style = MaterialTheme.typography.titleSmall)
            }

            when (config.exercise) {
                ChordExercise.PLAY -> {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text("Joue :", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(chord.name(naming), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
                            color = if (s.solved && !s.wrong) FeedbackColors.correct else MaterialTheme.colorScheme.primary)
                        if (chord.inversion > 0) Text(chord.inversionName(), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        val msg = s.message ?: when {
                            s.solved -> chord.pitches.joinToString(" – ") { naming.name(it, false) }
                            s.reveal -> "Les bonnes touches clignotent en bleu"
                            else -> "Appuie sur les ${chord.quality.size} notes, dans l'octave de ton choix"
                        }
                        Text(msg, style = MaterialTheme.typography.bodyMedium, color = if (s.reveal && !s.solved) FeedbackColors.reveal else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (s.solved) {
                            NoteStaff(
                                mode = ClefMode.TREBLE, range = 26..44, keySig = KeySignature.NONE,
                                chords = listOf(StaffChord(fr.lecnote.music.Clef.TREBLE, chord.pitches, chord.pitches.map { ink }, 0.4f)),
                                staffColor = ink, modifier = Modifier.fillMaxWidth().height(110.dp),
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { trainer.clearSelection() }, enabled = !s.solved && s.selected.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("Effacer") }
                        if (s.solved && s.wrong) Button(onClick = { trainer.next() }, modifier = Modifier.weight(1f)) { Text("Suivant") }
                    }
                    val highlights = buildMap {
                        if (s.reveal && !s.solved) voicing.forEach { put(it, FeedbackColors.reveal.copy(alpha = blinkAlpha)) }
                        s.selected.forEach { put(it, FeedbackColors.correct) }
                        s.pressedWrong?.let { put(it, FeedbackColors.wrong) }
                    }
                    PianoKeyboard(
                        low = KB_LOW, high = KB_HIGH, highlights = highlights,
                        label = { m ->
                            val p = Pitch.fromMidi(m)
                            when {
                                settings.showKeyNames -> naming.name(p, withOctave = p.step == 0)
                                m == 60 -> naming.name(p)
                                else -> null
                            }
                        },
                        onKey = { m, _ ->
                            if (settings.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            trainer.onKey(m)
                        },
                        minWhiteWidthDp = 26f,
                        modifier = Modifier.fillMaxWidth().height(200.dp).padding(4.dp),
                    )
                }

                ChordExercise.NAME -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val mode = if (s.clef == fr.lecnote.music.Clef.BASS) ClefMode.BASS else ClefMode.TREBLE
                        val colors = chord.pitches.map {
                            when {
                                !s.solved -> ink
                                s.wrong -> FeedbackColors.reveal
                                else -> FeedbackColors.correct
                            }
                        }
                        NoteStaff(
                            mode = mode, range = mode.rangeForLedger(2), keySig = KeySignature.NONE,
                            chords = listOf(StaffChord(s.clef, chord.pitches, colors, 0.45f)),
                            staffColor = ink, modifier = Modifier.fillMaxSize().padding(8.dp),
                        )
                    }
                    if (s.solved) {
                        Text(
                            chord.name(naming) + (if (chord.inversion > 0) ", ${chord.inversionName()}" else "") + " : " +
                                chord.pitches.joinToString(" – ") { naming.name(it, false) },
                            style = MaterialTheme.typography.titleMedium, color = if (s.wrong) FeedbackColors.reveal else FeedbackColors.correct,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    ChoiceGrid(
                        labels = s.options.map { it.name(naming) },
                        correctIndex = s.options.indexOf(chord),
                        chosen = s.chosen,
                        onChoose = { trainer.choose(it) },
                    )
                    BottomActions(s.solved, onListen = { trainer.playBlock() }, onNext = { trainer.next() })
                }

                ChordExercise.EAR -> {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(if (s.solved) chord.name(naming) else "Quel type d'accord entends-tu ?",
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                            color = if (!s.solved) ink else if (s.wrong) FeedbackColors.reveal else FeedbackColors.correct)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { trainer.playBlock() }) { Text("Plaqué") }
                            OutlinedButton(onClick = { trainer.playArpeggio() }) { Text("Arpège") }
                        }
                        if (s.solved) {
                            NoteStaff(
                                mode = ClefMode.TREBLE, range = 26..44, keySig = KeySignature.NONE,
                                chords = listOf(StaffChord(fr.lecnote.music.Clef.TREBLE, chord.pitches, chord.pitches.map { ink }, 0.4f)),
                                staffColor = ink, modifier = Modifier.fillMaxWidth().height(110.dp),
                            )
                        }
                    }
                    ChoiceGrid(
                        labels = trainer.earChoices.map { it.label },
                        correctIndex = trainer.earChoices.indexOf(chord.quality),
                        chosen = s.chosen,
                        onChoose = { trainer.choose(it) },
                    )
                    BottomActions(s.solved, onListen = null, onNext = { trainer.next() })
                }
            }
        }
    }

    if (s.finished) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Série terminée") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${s.correctFirstTry} réussis du premier coup sur ${s.answered}", style = MaterialTheme.typography.bodyLarge)
                    Text("Réussite : ${s.percent} %", style = MaterialTheme.typography.titleLarge)
                }
            },
            confirmButton = { Button(onClick = { trainer.restart() }) { Text("Rejouer") } },
            dismissButton = { TextButton(onClick = onBack) { Text("Terminer") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceGrid(labels: List<String>, correctIndex: Int, chosen: Int?, onChoose: (Int) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 2,
    ) {
        labels.forEachIndexed { i, label ->
            val container = when {
                chosen == null -> MaterialTheme.colorScheme.secondaryContainer
                i == correctIndex -> FeedbackColors.correct
                i == chosen -> FeedbackColors.wrong
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val content = if (chosen != null && (i == correctIndex || i == chosen)) Color.White else MaterialTheme.colorScheme.onSecondaryContainer
            Button(
                onClick = { onChoose(i) },
                enabled = true,
                colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text(label, maxLines = 1, style = MaterialTheme.typography.titleSmall) }
        }
    }
}

@Composable
private fun BottomActions(solved: Boolean, onListen: (() -> Unit)?, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onListen != null) OutlinedButton(onClick = onListen, modifier = Modifier.weight(1f).height(52.dp)) { Text("Écouter") }
        Button(onClick = onNext, enabled = solved, modifier = Modifier.weight(1f).height(52.dp)) { Text("Suivant") }
    }
}


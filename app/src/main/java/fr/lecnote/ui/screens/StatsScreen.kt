package fr.lecnote.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.lecnote.LecNoteApplication
import fr.lecnote.music.ClefMode
import fr.lecnote.music.Pitch
import fr.lecnote.rhythm.RhythmKind
import fr.lecnote.rhythm.RhythmLevel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import fr.lecnote.ui.theme.FeedbackColors
import java.text.DateFormat
import java.util.Date

@Composable
fun StatsScreen(app: LecNoteApplication, onBack: () -> Unit) {
    val stats by app.stats.stats.collectAsState()
    val settings by app.settings.settings.collectAsState()
    var confirmReset by remember { mutableStateOf(false) }

    Scaffold(topBar = {
        BackTopBar("Statistiques", onBack) { TextButton(onClick = { confirmReset = true }) { Text("Effacer") } }
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Régularité : 14 derniers jours
            val today = LocalDate.now()
            val days = (13 downTo 0).map { today.minusDays(it.toLong()) }
            val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
            Text("Régularité", style = MaterialTheme.typography.titleLarge)
            Text(
                "Série : ${stats.streak(settings.dailyGoalMin * 60_000L)} jour(s) avec l'objectif de ${settings.dailyGoalMin} min atteint",
                style = MaterialTheme.typography.bodyMedium,
            )
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Minutes d'entraînement par jour", style = MaterialTheme.typography.titleSmall)
                    DailyBarChart(
                        points = days.map { d ->
                            val ms = stats.day(d).practiceMs
                            DayPoint(d.dayOfMonth.toString(), dayFmt.format(d), if (ms > 0) ms / 60000f else null)
                        },
                        goal = settings.dailyGoalMin.toFloat(),
                        unit = "min",
                    )
                    Text("Réussite en lecture de notes (%)", style = MaterialTheme.typography.titleSmall)
                    DailyLineChart(
                        points = days.map { d ->
                            DayPoint(d.dayOfMonth.toString(), dayFmt.format(d), stats.day(d).successRate?.let { (it * 100).toFloat() })
                        },
                        unit = "%",
                    )
                }
            }

            Text("Lecture de notes", style = MaterialTheme.typography.titleLarge)
            val played = ClefMode.entries.filter { (stats.clefs[it]?.attempts ?: 0) > 0 }
            if (played.isEmpty()) Text("Pas encore de session.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (mode in played) {
                val c = stats.clefs.getValue(mode)
                // Notes les plus ratées pour cette clé
                val worst = stats.notes.entries
                    .filter { it.key.startsWith("${mode.name}:") && it.value.errors > 0 }
                    .sortedWith(compareByDescending<Map.Entry<String, fr.lecnote.data.NoteCounter>> { it.value.errorRate }.thenByDescending { it.value.errors })
                    .take(6)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(mode.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            Text("Réussite ${(c.successRate * 100).toInt()} %")
                            Text("Temps moyen %.1f s".format(c.meanMs / 1000.0))
                        }
                        LinearProgressIndicator(
                            progress = { c.successRate.toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                            color = FeedbackColors.correct,
                        )
                        Text("${c.attempts} notes · ${c.sessions} sessions", style = MaterialTheme.typography.bodySmall)
                        if (worst.isNotEmpty()) {
                            Text("Notes à retravailler :", style = MaterialTheme.typography.bodyMedium)
                            for ((k, n) in worst) {
                                val parts = k.split(":")
                                val p = Pitch(parts[2].toInt(), parts[3].toInt())
                                val clefTxt = if (mode == ClefMode.GRAND) (if (parts[1] == "TREBLE") " (Sol)" else " (Fa)") else ""
                                Row(Modifier.fillMaxWidth()) {
                                    Text(settings.naming.name(p) + clefTxt, Modifier.weight(1f))
                                    Text("${(n.errorRate * 100).toInt()} % d'erreurs (${n.errors}/${n.attempts})", color = FeedbackColors.wrong)
                                }
                            }
                        }
                    }
                }
            }

            Text("Lecture de rythme", style = MaterialTheme.typography.titleLarge)
            val keys = RhythmKind.entries.flatMap { k -> RhythmLevel.entries.map { l -> Triple("${k.name}:${l.name}", k, l) } }
                .filter { (stats.rhythm[it.first]?.sessions ?: 0) > 0 }
            if (keys.isEmpty()) Text("Pas encore d'exercice.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            for ((key, k, l) in keys) {
                val r = stats.rhythm.getValue(key)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${k.label} · ${l.label}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(l.description, style = MaterialTheme.typography.bodySmall)
                        Text(if (k == RhythmKind.DICTATION) "Bonnes réponses ${r.mean} % · ${r.sessions} séances" else "Précision moyenne ${r.mean} % · meilleur ${r.best} % · ${r.sessions} essais")
                        LinearProgressIndicator(progress = { r.mean / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            Text("Accords", style = MaterialTheme.typography.titleLarge)
            val chordKeys = stats.chords.keys.sorted()
            if (chordKeys.isEmpty()) Text("Pas encore de série.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (k in chordKeys) {
                val r = stats.chords.getValue(k)
                val ex = fr.lecnote.chords.ChordExercise.entries.firstOrNull { it.name == k.substringBefore(":") } ?: continue
                // Types d'accords les plus ratés pour cet exercice
                val weak = stats.chordQualities.entries
                    .filter { it.key.startsWith("${ex.name}:") && it.value.errors > 0 }
                    .sortedByDescending { it.value.errorRate }
                    .take(3)
                    .mapNotNull { e -> fr.lecnote.music.ChordQuality.entries.firstOrNull { it.name == e.key.substringAfter(":") }?.let { it.label to e.value } }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${ex.label} · niveau ${k.substringAfter(":L")}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Réussite moyenne ${r.mean} % · meilleure ${r.best} % · ${r.sessions} séries")
                        LinearProgressIndicator(progress = { r.mean / 100f }, modifier = Modifier.fillMaxWidth())
                        if (weak.isNotEmpty()) Text(
                            "À retravailler : " + weak.joinToString { (label, n) -> "$label (${(n.errorRate * 100).toInt()} % d'erreurs)" },
                            style = MaterialTheme.typography.bodySmall, color = FeedbackColors.wrong,
                        )
                    }
                }
            }

            if (stats.history.isNotEmpty()) {
                Text("Historique", style = MaterialTheme.typography.titleLarge)
                val fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                for (h in stats.history) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(h.detail, style = MaterialTheme.typography.bodyMedium)
                            Text(fmt.format(Date(h.time)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${h.score} %", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Effacer les statistiques ?") },
            text = { Text("Toutes les statistiques et l'historique seront supprimés.") },
            confirmButton = { TextButton(onClick = { app.stats.reset(); confirmReset = false }) { Text("Effacer") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Annuler") } },
        )
    }
}

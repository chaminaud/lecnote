package fr.lecnote.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import fr.lecnote.LecNoteApplication
import java.time.LocalDate
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import fr.lecnote.ui.staff.Glyph
import fr.lecnote.ui.staff.rememberMusicFont

@Composable
fun HomeScreen(app: LecNoteApplication, onNotes: () -> Unit, onRhythm: () -> Unit, onChords: () -> Unit, onStats: () -> Unit, onSettings: () -> Unit) {
    val stats by app.stats.stats.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val goalMs = settings.dailyGoalMin * 60_000L
    val todayMs = stats.day(LocalDate.now()).practiceMs
    val streak = stats.streak(goalMs)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("LecNote", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
            Text("Entraînement à la lecture musicale au piano", style = MaterialTheme.typography.bodyLarge)
            Card(onClick = onStats, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Aujourd'hui", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(
                            if (streak > 0) "Série : $streak jour${if (streak > 1) "s" else ""}" else "Pas encore de série",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (todayMs.toFloat() / goalMs).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                    )
                    Text(
                        if (todayMs >= goalMs) "Objectif atteint : ${todayMs / 60000} min sur ${settings.dailyGoalMin}. Bravo !"
                        else "${todayMs / 60000} min sur ${settings.dailyGoalMin} min d'objectif",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            BigCard(
                title = "Lecture de notes",
                subtitle = "Clé de Sol, de Fa, grande portée, clé d'Ut 3e. Réponds sur le clavier.",
                glyph = Glyph.G_CLEF,
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = onNotes,
            )
            BigCard(
                title = "Lecture de rythme",
                subtitle = "Tape le rythme en mesure après le décompte du métronome.",
                glyph = Glyph.REST_QUARTER,
                container = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = onRhythm,
            )
            BigCard(
                title = "Accords",
                subtitle = "Leçons, jouer un accord, le nommer, le reconnaître à l'oreille.",
                glyph = CHORD_GLYPH,
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
                onClick = onChords,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onStats, modifier = Modifier.weight(1f)) { Text("Statistiques") }
                OutlinedButton(onClick = onSettings, modifier = Modifier.weight(1f)) { Text("Réglages") }
            }
        }
    }
}

@Composable
private fun BigCard(title: String, subtitle: String, glyph: String, container: Color, content: Color, onClick: () -> Unit) {
    val font = rememberMusicFont()
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(56.dp, 72.dp)) {
                val s = size.height / 7f
                if (glyph == CHORD_GLYPH) {
                    // Trois rondes empilées en tierces
                    for (i in 0..2) font.draw(this, Glyph.HEAD_WHOLE, size.width / 2, size.height * 0.75f - i * s, s, content, android.graphics.Paint.Align.CENTER)
                } else {
                    font.draw(this, glyph, size.width / 2, size.height * 0.68f, s, content, android.graphics.Paint.Align.CENTER)
                }
            }
            Column(Modifier.padding(start = 16.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private const val CHORD_GLYPH = "chord"

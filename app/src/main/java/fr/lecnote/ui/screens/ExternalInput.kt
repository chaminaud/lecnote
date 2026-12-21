package fr.lecnote.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import fr.lecnote.LecNoteApplication
import fr.lecnote.input.NoteInput

/**
 * Branche l'écran sur les instruments externes (clavier MIDI, micro) tant qu'il est affiché.
 * [enableMic] : false pour les exercices où le micro n'a pas de sens (accords, rythme minuté).
 */
@Composable
fun ExternalNotes(app: LecNoteApplication, enableMic: Boolean = true, onNote: (NoteInput) -> Unit) {
    val settings by app.settings.settings.collectAsState()
    val context = LocalContext.current
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val micOn = enableMic && settings.micEnabled && granted
    DisposableEffect(micOn) {
        if (micOn) app.mic.start()
        onDispose { if (micOn) app.mic.stop() }
    }
    val current by rememberUpdatedState(onNote)
    LaunchedEffect(Unit) {
        app.noteInputs.collect { current(it) }
    }
}

/** Petit indicateur des entrées externes actives (pour la barre du haut). */
@Composable
fun InputStatus(app: LecNoteApplication, enableMic: Boolean = true) {
    val settings by app.settings.settings.collectAsState()
    val devices by app.midi.devices.collectAsState()
    val level by app.mic.level.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
        if (devices.isNotEmpty()) Text("MIDI", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        if (enableMic && settings.micEnabled) {
            Text(" Micro ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Box(
                Modifier.width(6.dp).height(20.dp).clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(Modifier.width(6.dp).fillMaxHeight(level.coerceIn(0.05f, 1f)).background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}

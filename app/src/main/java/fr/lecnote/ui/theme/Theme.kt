package fr.lecnote.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF3949AB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF001257),
    secondary = Color(0xFF8E4D2F),
    secondaryContainer = Color(0xFFFFDBCC),
    onSecondaryContainer = Color(0xFF351000),
    tertiaryContainer = Color(0xFFD4ECD9),
    onTertiaryContainer = Color(0xFF0B2E17),
    background = Color(0xFFFFFBF7),
    surface = Color(0xFFFFFBF7),
    surfaceVariant = Color(0xFFF1ECE6),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB9C3FF),
    onPrimary = Color(0xFF08218A),
    primaryContainer = Color(0xFF2A3A9C),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = Color(0xFFFFB693),
    secondaryContainer = Color(0xFF71361B),
    onSecondaryContainer = Color(0xFFFFDBCC),
    tertiaryContainer = Color(0xFF1F4D2E),
    onTertiaryContainer = Color(0xFFCDEFD5),
)

object FeedbackColors {
    val correct = Color(0xFF43A047)
    val good = Color(0xFF9CCC65)
    val off = Color(0xFFFB8C00)
    val wrong = Color(0xFFE53935)
    val reveal = Color(0xFF42A5F5)
    val wrongNote = Color(0xFFAB47BC)
}

@Composable
fun LecNoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

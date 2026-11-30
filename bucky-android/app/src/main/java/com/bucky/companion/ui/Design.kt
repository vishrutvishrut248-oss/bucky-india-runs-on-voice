package com.bucky.companion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bucky.companion.R

/**
 * The look of the app: the same colours, round corners and typeface as the first version of Bucky (the web simulator): deep teal ink on pale green-grey paper, large radii, Familjen Grotesk for
 * words and IBM Plex Mono for numbers. Devanagari falls back to the phone's own font (Noto Sans Devanagari on almost every Android phone).
 */
object Ink {
    val Bg = Color(0xFFF7F9F8)
    val Surface = Color(0xFFEBF0EE)
    val Surface2 = Color(0xFFE0E8E5)
    val Surface3 = Color(0xFFCBD8D4)
    val Ink = Color(0xFF06515B)
    val InkDeep = Color(0xFF03353C)
    val Muted = Color(0xFF2B6A73)
    val Faint = Color(0xFF6C8E93)
    val Line = Color(0x2406515B)
    val LineStrong = Color(0x6106515B)
    val Danger = Color(0xFFB3261E)
    val Ok = Color(0xFF1F7A4D)
    val Warn = Color(0xFFB45309)
    val White = Color(0xFFFFFFFF)
    val Glow = Color(0xFF1FA8B5)
}

object Radius {
    val Sm = 10.dp
    val Md = 16.dp
    val Lg = 24.dp
}

val Grotesk = FontFamily(
    Font(R.font.familjen_grotesk_regular, FontWeight.Normal), Font(R.font.familjen_grotesk_medium, FontWeight.Medium),
    Font(R.font.familjen_grotesk_semibold, FontWeight.SemiBold), Font(R.font.familjen_grotesk_bold, FontWeight.Bold),
)
val Mono = FontFamily(Font(R.font.ibm_plex_mono_regular, FontWeight.Normal), Font(R.font.ibm_plex_mono_medium, FontWeight.Medium))

private fun t(size: Int, weight: FontWeight = FontWeight.Normal, line: Int = size + 6, spacing: Float = 0f) = TextStyle(fontFamily = Grotesk, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = spacing.sp)

val BuckyTypography = Typography(
    displaySmall = t(34, FontWeight.SemiBold, 40), headlineMedium = t(26, FontWeight.SemiBold, 32), headlineSmall = t(22, FontWeight.SemiBold, 28),
    titleLarge = t(20, FontWeight.SemiBold, 26), titleMedium = t(17, FontWeight.SemiBold, 23), titleSmall = t(15, FontWeight.SemiBold, 20),
    bodyLarge = t(17, line = 24), bodyMedium = t(15, line = 21), bodySmall = t(13, line = 18), labelLarge = t(15, FontWeight.Medium, 20), labelMedium = t(13, FontWeight.Medium, 17), labelSmall = t(11, FontWeight.Medium, 14, 0.4f),
)

@Composable
fun BuckyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(primary = Ink.Ink, onPrimary = Ink.Bg, secondary = Ink.Muted, onSecondary = Ink.Bg, background = Ink.Bg, onBackground = Ink.Ink, surface = Ink.Bg, onSurface = Ink.Ink,
            surfaceVariant = Ink.Surface, onSurfaceVariant = Ink.Muted, outline = Ink.LineStrong, outlineVariant = Ink.Line, error = Ink.Danger, onError = Color.White, primaryContainer = Ink.Surface2, onPrimaryContainer = Ink.Ink),
        typography = BuckyTypography, content = content,
    )
}

/** A titled card: the building block of the settings-like screens. */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, hint: String? = null, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Lg)).background(Ink.White).border(BorderStroke(1.dp, Ink.Line), RoundedCornerShape(Radius.Lg)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ink.Ink)
        hint?.let { Note(it) }
        content()
    }
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = Ink.Muted)

/** A small rounded label: a source, a state, a timing. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, tone: PillTone = PillTone.Quiet, mono: Boolean = false) {
    val (bg, fg, edge) = when (tone) {
        PillTone.Quiet -> Triple(Ink.Surface, Ink.Muted, Ink.Line)
        PillTone.Strong -> Triple(Ink.Ink, Ink.Bg, Ink.Ink)
        PillTone.Good -> Triple(Color(0xFFE3F3EA), Ink.Ok, Color(0x331F7A4D))
        PillTone.Warn -> Triple(Color(0xFFFBEFD9), Ink.Warn, Color(0x33B45309))
        PillTone.Bad -> Triple(Color(0xFFFBE4E2), Ink.Danger, Color(0x33B3261E))
    }
    Box(modifier.clip(CircleShape).background(bg).border(BorderStroke(1.dp, edge), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall.copy(fontFamily = if (mono) Mono else Grotesk), color = fg, maxLines = 1)
    }
}

enum class PillTone { Quiet, Strong, Good, Warn, Bad }

/** A person as a coloured disc with their initial: the colour comes from the name, so the same person always looks the same. */
@Composable
fun Avatar(name: String, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val palette = listOf(Color(0xFF06515B), Color(0xFF7A3E1D), Color(0xFF4B3A8F), Color(0xFF2F6B3A), Color(0xFF8C2F4A), Color(0xFF36556B))
    val color = palette[(name.lowercase().sumOf { it.code }) % palette.size]
    Box(modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(name.trim().firstOrNull()?.uppercase() ?: "?", color = Color.White, style = MaterialTheme.typography.titleMedium.copy(fontSize = (size.value * 0.42f).sp))
    }
}

/** A row with a title, a line of explanation and a control on the right. */
@Composable
fun SettingRow(title: String, sub: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, control: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Ink.Ink)
            sub?.let { Note(it) }
        }
        control()
    }
}

/** A switch drawn the way the rest of the app is: a pill with a round knob. */
@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val track = if (!enabled) Ink.Surface2 else if (checked) Ink.Ink else Ink.Surface3
    // Keep the visual switch compact, but give it a 48 dp hit area and native switch semantics.
    Box(
        modifier.size(width = 52.dp, height = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(width = 52.dp, height = 30.dp).clip(CircleShape).background(track).padding(3.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(if (enabled) Color.White else Ink.Surface))
        }
    }
}

/** One choice out of a few, as a row of pills. */
@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(CircleShape).background(Ink.Surface).padding(3.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).height(48.dp).clip(CircleShape).background(if (on) Ink.Ink else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(value) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Ink.Bg else Ink.Muted, maxLines = 1)
            }
        }
    }
}

/** The main action of a screen. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false) {
    Box(modifier.heightIn48().clip(CircleShape).background(if (!enabled) Ink.Surface3 else if (danger) Ink.Danger else Ink.Ink).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Color.White else Ink.Faint, maxLines = 1)
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(modifier.heightIn48().clip(CircleShape).border(BorderStroke(1.dp, if (enabled) Ink.LineStrong else Ink.Line), CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Ink.Ink else Ink.Faint, maxLines = 1)
    }
}

private fun Modifier.heightIn48() = this.height(48.dp).widthIn(min = 48.dp)

/** A thin divider in the colour of the lines of the app. */
@Composable
fun Rule(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Ink.Line))

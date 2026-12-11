package dev.ma.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ma.app.ui.theme.Mincho
import dev.ma.app.ui.theme.Mono

@Composable
fun ScreenHeader(title: String, kanji: String, line: String, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(top = 32.dp, bottom = 20.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = c.onBackground)
            Spacer(Modifier.height(6.dp))
            Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        Text(kanji, fontFamily = Mincho, fontSize = 52.sp, color = c.onBackground.copy(alpha = 0.10f))
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 28.dp, bottom = 10.dp),
    )
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

@Composable
fun QuietField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onAction: () -> Unit = {},
) {
    val c = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge.let { if (mono) it.copy(fontFamily = Mono) else it }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = style.copy(color = c.onSurface),
        cursorBrush = SolidColor(c.primary),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            keyboardType = keyboardType,
            imeAction = imeAction,
        ),
        keyboardActions = KeyboardActions(onAny = { onAction() }),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Column {
                Box(Modifier.padding(vertical = 12.dp)) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant.copy(alpha = 0.7f))
                    }
                    inner()
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.outline))
            }
        },
    )
}

/** The toggle: an empty ring, or a filled stone. Like placing a go stone. */
@Composable
fun Stone(on: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val fill by animateFloatAsState(if (on) 1f else 0f, tween(280), label = "stone")
    val ink = MaterialTheme.colorScheme.primary
    val ring = MaterialTheme.colorScheme.outline
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2 - 1.dp.toPx()
        drawCircle(if (on) ink else ring, radius = r, style = Stroke(1.5.dp.toPx()))
        if (fill > 0f) drawCircle(ink, radius = r * fill)
    }
}

@Composable
fun StoneRow(
    title: String,
    detail: String?,
    on: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Switch, onClick = onToggle)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Stone(on)
    }
}

@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (enabled) c.primary else c.outline)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) c.onPrimary else c.onSurfaceVariant)
    }
}

@Composable
fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, c.outline, RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = c.onSurface)
    }
}

@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    )
}

/** A hanko: the one place the vermilion appears. */
@Composable
fun SealMark(modifier: Modifier = Modifier, size: Dp = 56.dp, char: String = "間") {
    val c = MaterialTheme.colorScheme.tertiary
    Box(
        modifier
            .size(size)
            .rotate(-4f)
            .border(1.5.dp, c, RoundedCornerShape(size / 9))
            .padding(size / 14)
            .background(c.copy(alpha = 0.07f), RoundedCornerShape(size / 12)),
        contentAlignment = Alignment.Center,
    ) {
        Text(char, fontFamily = Mincho, fontSize = (size.value * 0.48f).sp, color = c)
    }
}

@Composable
fun StatusDot(state: Boolean?, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier
            .size(10.dp)
            .clip(CircleShape)
            .then(
                when (state) {
                    true -> Modifier.background(c.secondary)
                    false -> Modifier.border(1.5.dp, c.outline, CircleShape)
                    null -> Modifier.border(1.dp, c.outlineVariant, CircleShape)
                }
            )
    )
}

@Composable
fun PinDots(count: Int, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(modifier.semantics { contentDescription = "$count digits" }, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(maxOf(4, count)) { i ->
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .then(if (i < count) Modifier.background(c.onSurface) else Modifier.border(1.dp, c.outline, CircleShape))
            )
        }
    }
}

@Composable
fun Keypad(onDigit: (Char) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("123", "456", "789").forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { d -> Key(d.toString(), d.toString()) { onDigit(d) } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Spacer(Modifier.size(72.dp))
            Key("0", "0") { onDigit('0') }
            Key("←", "Erase") { onBack() }
        }
    }
}

@Composable
private fun Key(label: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontFamily = Mono, fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** A few lines of the person's own words. Saves when focus leaves, through [onValueChange]. */
@Composable
fun QuietArea(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minLines: Int = 2,
) {
    val c = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        minLines = minLines,
        maxLines = 12,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
        cursorBrush = SolidColor(c.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (value.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant.copy(alpha = 0.75f))
                }
                inner()
            }
        },
    )
}

/** A small selectable word, for choices like hungry, angry, lonely, tired. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .then(if (selected) Modifier.background(c.primary) else Modifier.border(1.dp, c.outline, RoundedCornerShape(50)))
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) c.onPrimary else c.onSurface)
    }
}

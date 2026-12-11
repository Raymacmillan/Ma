package dev.ma.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import dev.ma.app.path.Metal
import dev.ma.app.path.Milestone
import dev.ma.app.ui.theme.Akagane
import dev.ma.app.ui.theme.Gin
import dev.ma.app.ui.theme.GinNight
import dev.ma.app.ui.theme.Kogane
import dev.ma.app.ui.theme.KoganeNight
import dev.ma.app.ui.theme.Mincho
import dev.ma.app.ui.theme.Seiji
import dev.ma.app.ui.theme.SeijiNight

@Composable
fun metalColor(metal: Metal): Color {
    val night = MaterialTheme.colorScheme.background.luminance() < 0.2f
    return when (metal) {
        Metal.BRONZE -> Akagane
        Metal.SILVER -> if (night) GinNight else Gin
        Metal.GOLD -> if (night) KoganeNight else Kogane
        Metal.JADE -> if (night) SeijiNight else Seiji
    }
}

/**
 * A round seal for a milestone: double ring, the count in kanji. Earned seals carry
 * their metal; seals still ahead are a faint outline, a place waiting to be filled.
 */
@Composable
fun MedalSeal(m: Milestone, earned: Boolean, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val ink = if (earned) metalColor(m.metal) else MaterialTheme.colorScheme.outline
    Box(
        modifier
            .size(size)
            .rotate(if (earned) -6f else 0f)
            .border(if (earned) 1.6.dp else 1.dp, ink, CircleShape)
            .padding(size / 16)
            .border(0.8.dp, ink.copy(alpha = if (earned) 0.7f else 0.4f), CircleShape)
            .background(if (earned) ink.copy(alpha = 0.10f) else Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val chars = m.kanji
        Text(
            chars,
            fontFamily = Mincho,
            fontSize = (size.value * if (chars.length > 1) 0.27f else 0.42f).sp,
            lineHeight = (size.value * 0.3f).sp,
            color = if (earned) ink else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        )
    }
}

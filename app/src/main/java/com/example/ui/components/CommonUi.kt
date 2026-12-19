package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ServerScorer
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalRahaColors

@Composable
fun LtrMonoText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    fontSizeSp: Int = 13,
    fontWeight: FontWeight = FontWeight.Medium,
    maxLines: Int = 1
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = text,
            modifier = modifier,
            color = color,
            fontFamily = JetBrainsMonoFamily,
            fontSize = fontSizeSp.sp,
            fontWeight = fontWeight,
            maxLines = maxLines
        )
    }
}

@Composable
fun pingStatusColor(pingMs: Int): Color {
    val rahaColors = LocalRahaColors.current
    return when (ServerScorer.pingTier(pingMs)) {
        ServerScorer.PingTier.EXCELLENT -> rahaColors.connected
        ServerScorer.PingTier.MODERATE -> rahaColors.connecting
        ServerScorer.PingTier.POOR -> rahaColors.danger
        ServerScorer.PingTier.UNTESTED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
fun BadgeChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    isMono: Boolean = false
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(0.5.dp, contentColor.copy(alpha = 0.25f))
    ) {
        if (isMono) {
            LtrMonoText(
                text = text,
                color = contentColor,
                fontSizeSp = 10,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        } else {
            Text(
                text = text,
                color = contentColor,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

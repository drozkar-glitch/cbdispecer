package cz.mares.cbdispecer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val AccentCyanDark = Color(0xFF38BDF8)
val AccentCyanLight = Color(0xFF0284C7)
val OkGreen = Color(0xFF059669)
val OkGreenBright = Color(0xFF10B981)
val WarnAmber = Color(0xFFD97706)
val ErrRed = Color(0xFFDC2626)

val DispecerDarkScheme = darkColorScheme(
    primary = AccentCyanDark,
    onPrimary = Color(0xFF041322),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF151F32),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF293548)
)

val DispecerLightScheme = lightColorScheme(
    primary = AccentCyanLight,
    onPrimary = Color.White,
    background = Color(0xFFF1F5F9),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF8FAFC),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1)
)

@Composable
fun Shield3DLogo(modifier: Modifier = Modifier.size(32.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val outer = Path().apply {
            moveTo(w * 0.50f, h * 0.06f)
            lineTo(w * 0.88f, h * 0.20f)
            lineTo(w * 0.83f, h * 0.62f)
            lineTo(w * 0.50f, h * 0.95f)
            lineTo(w * 0.17f, h * 0.62f)
            lineTo(w * 0.12f, h * 0.20f)
            close()
        }
        drawPath(
            path = outer,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFB45309)),
                start = Offset.Zero,
                end = Offset(w, h)
            )
        )
        val inner = Path().apply {
            moveTo(w * 0.50f, h * 0.15f)
            lineTo(w * 0.79f, h * 0.26f)
            lineTo(w * 0.75f, h * 0.59f)
            lineTo(w * 0.50f, h * 0.85f)
            lineTo(w * 0.25f, h * 0.59f)
            lineTo(w * 0.21f, h * 0.26f)
            close()
        }
        drawPath(
            path = inner,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF38BDF8), Color(0xFF0284C7), Color(0xFF0C4A6E)),
                start = Offset(w * 0.2f, h * 0.15f),
                end = Offset(w * 0.8f, h * 0.85f)
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF6EE7B7), Color(0xFF10B981), Color(0xFF065F46)),
                center = Offset(w * 0.47f, h * 0.45f),
                radius = w * 0.20f
            ),
            radius = w * 0.17f,
            center = Offset(w * 0.50f, h * 0.48f)
        )
    }
}

@Composable
fun DispecerCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            content = content
        )
    }
}

@Composable
fun EqualHeightRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
fun StatusPill(text: String, borderColor: Color, textColor: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun ActionTileButton(
    label: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color = containerColor,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(13.dp),
        border = BorderStroke(1.2.dp, borderColor),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
        colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = contentColor)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SecondaryTileButton(
    label: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val brd = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    ActionTileButton(
        label = label,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        borderColor = brd,
        modifier = modifier,
        onClick = onClick
    )
}

@Composable
fun ThemeSelectorBar(currentMode: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf("auto" to "🌗 Auto", "light" to "☀️ Den", "dark" to "🌙 Noc").forEach { (code, title) ->
            val active = currentMode == code
            val brd = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            val txt = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            val bg = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
            Surface(
                onClick = { onSelect(code) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(11.dp),
                color = bg,
                border = BorderStroke(if (active) 1.6.dp else 1.dp, brd)
            ) {
                Text(
                    text = title,
                    color = txt,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                )
            }
        }
    }
}

package cz.mares.cbdispecer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

fun formatNormCoord(v: Float): String {
    val bp = (v.coerceIn(0f, 1f) * 10000f).roundToInt().coerceIn(0, 10000)
    if (bp == 10000) return "1.0000"
    return "0.${bp.toString().padStart(4, '0')}"
}

private data class PreviewZoomPreset(
    val id: String,
    val label: String,
    val rx0: Float,
    val ry0: Float,
    val rw: Float,
    val rh: Float
)

private val PREVIEW_ZOOM_PRESETS: List<PreviewZoomPreset> = listOf(
    PreviewZoomPreset("full", "🖥️ Celá", 0f, 0f, 1f, 1f),
    PreviewZoomPreset("center", "🔍 Střed", 0.22f, 0.18f, 0.56f, 0.64f),
    PreviewZoomPreset("left", "↖️ Levá", 0.0f, 0.12f, 0.55f, 0.68f),
    PreviewZoomPreset("right", "↗️ Pravá", 0.45f, 0.12f, 0.55f, 0.68f)
)

@Composable
private fun ZoomPresetChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val borderCol = if (selected) WarnAmber else MaterialTheme.colorScheme.outline
    val bgCol = if (selected) WarnAmber.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surfaceVariant
    val txtCol = if (selected) WarnAmber else MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = bgCol,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderCol)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = txtCol,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun KiControlsSectionCard(
    status: DispecerStatus,
    activeSpec: FoeWorldSpec,
    onToggleKi: () -> Unit,
    onEnterKi: () -> Unit
) {
    val ki = status.ki
    DispecerCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🌀 Kvantové invaze (KI • Artilerie)",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            val pillTxt: String
            val pillCol: Color
            when {
                ki.active -> {
                    pillTxt = "🟢 KI: BĚŽÍ (${ki.sessionFights})"
                    pillCol = OkGreenBright
                }
                ki.inKiMap -> {
                    pillTxt = "🗺️ Mapa KI (${ki.sessionFights})"
                    pillCol = AccentCyanLight
                }
                else -> {
                    pillTxt = "⏸ KI: VYP (${ki.sessionFights})"
                    pillCol = MaterialTheme.colorScheme.outline
                }
            }
            StatusPill(text = pillTxt, borderColor = pillCol, textColor = pillCol)
        }

        EqualHeightRow {
            ActionTileButton(
                label = if (ki.active) "⏸ Pozastavit KI (F6)" else "⚡ Zapnout KI (F6)",
                containerColor = if (ki.active) WarnAmber else OkGreen,
                contentColor = Color.White,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onToggleKi
            )
            ActionTileButton(
                label = if (ki.inKiMap) "✅ Mapa KI (${activeSpec.letter})" else "🌀 Vstoupit do KI",
                containerColor = if (ki.inKiMap) MaterialTheme.colorScheme.surfaceVariant else AccentCyanLight,
                contentColor = if (ki.inKiMap) OkGreenBright else Color.White,
                borderColor = if (ki.inKiMap) OkGreenBright else AccentCyanLight,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onEnterKi
            )
        }

        val infoTxt = when {
            status.online && !ki.supported ->
                "Pro Kvantové invaze (F6) nainstaluj aktualizovaný PC server PmCbDispecer."
            ki.note.isNotBlank() -> ki.note
            else ->
                "Otevři bojový uzel v KI (nebo ťukni v živém náhledu níže) a zapni KI Automat."
        }
        Text(
            text = infoTxt,
            fontSize = 12.sp,
            color = if (status.online && !ki.supported) WarnAmber else MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Vstup přes doraz RT (${ki.kiEntryX}, ${ki.kiEntryY}) mimo boční nabídky • 10/10 zdraví • 0 💎",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun InteractivePreviewAndLogsCard(
    showPreviewImg: Boolean,
    onTogglePreview: () -> Unit,
    previewBitmap: ImageBitmap?,
    remoteClickArmed: Boolean,
    onToggleRemoteClick: () -> Unit,
    lastClickInfo: String,
    onRemoteClick: (Float, Float) -> Unit,
    showLogs: Boolean,
    onToggleLogs: () -> Unit,
    logs: List<String>
) {
    var zoomId by remember { mutableStateOf("full") }
    var lastTapInCrop by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    val preset = PREVIEW_ZOOM_PRESETS.firstOrNull { it.id == zoomId } ?: PREVIEW_ZOOM_PRESETS.first()

    DispecerCard {
        EqualHeightRow {
            SecondaryTileButton(
                label = if (showPreviewImg) "🔼 Skrýt náhled PC" else "📺 Živý náhled PC",
                highlighted = showPreviewImg,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = {
                    lastTapInCrop = null
                    onTogglePreview()
                }
            )
            SecondaryTileButton(
                label = if (showLogs) "🔼 Skrýt deník" else "📜 Deník PC",
                highlighted = showLogs,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onToggleLogs
            )
        }

        if (showPreviewImg) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryTileButton(
                    label = if (remoteClickArmed) "👆 Klikání do PC: ZAPNUTO" else "👆 Zapnout klikání do PC",
                    highlighted = remoteClickArmed,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        lastTapInCrop = null
                        onToggleRemoteClick()
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (zp in PREVIEW_ZOOM_PRESETS) {
                    ZoomPresetChip(
                        label = zp.label,
                        selected = zp.id == preset.id,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            zoomId = zp.id
                            lastTapInCrop = null
                        }
                    )
                }
            }

            val bmp = previewBitmap
            if (bmp != null && bmp.width > 4 && bmp.height > 4) {
                val srcX = (preset.rx0 * bmp.width).roundToInt().coerceIn(0, bmp.width - 2)
                val srcY = (preset.ry0 * bmp.height).roundToInt().coerceIn(0, bmp.height - 2)
                val srcW = (preset.rw * bmp.width).roundToInt().coerceIn(2, bmp.width - srcX)
                val srcH = (preset.rh * bmp.height).roundToInt().coerceIn(2, bmp.height - srcY)
                val ratio = (srcW.toFloat() / srcH.toFloat()).coerceIn(0.6f, 2.8f)

                val frameShape = RoundedCornerShape(12.dp)
                val borderCol = if (remoteClickArmed) WarnAmber else MaterialTheme.colorScheme.outline
                val tapModifier = if (remoteClickArmed) {
                    Modifier.pointerInput(srcX, srcY, srcW, srcH, bmp.width, bmp.height) {
                        detectTapGestures { offset ->
                            val cw = size.width.toFloat()
                            val ch = size.height.toFloat()
                            if (cw > 1f && ch > 1f) {
                                val rx = (offset.x / cw).coerceIn(0f, 1f)
                                val ry = (offset.y / ch).coerceIn(0f, 1f)
                                lastTapInCrop = rx to ry
                                val nx = ((srcX + rx * srcW) / bmp.width.toFloat()).coerceIn(0f, 1f)
                                val ny = ((srcY + ry * srcH) / bmp.height.toFloat()).coerceIn(0f, 1f)
                                onRemoteClick(nx, ny)
                            }
                        }
                    }
                } else {
                    Modifier
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = frameShape,
                    border = BorderStroke(if (remoteClickArmed) 2.dp else 1.dp, borderCol),
                    color = Color.Black
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(ratio)
                            .clip(frameShape)
                            .then(tapModifier)
                    ) {
                        drawImage(
                            image = bmp,
                            srcOffset = IntOffset(srcX, srcY),
                            srcSize = IntSize(srcW, srcH),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(
                                size.width.roundToInt().coerceAtLeast(1),
                                size.height.roundToInt().coerceAtLeast(1)
                            )
                        )
                        lastTapInCrop?.let { (tx, ty) ->
                            val center = Offset(tx * size.width, ty * size.height)
                            val rad = 10.dp.toPx()
                            drawCircle(color = Color(0xAAEA580C), radius = rad, center = center)
                            drawCircle(
                                color = Color.White,
                                radius = rad,
                                center = center,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }
                }

                val hint = when {
                    lastClickInfo.isNotBlank() -> lastClickInfo
                    remoteClickArmed -> "👆 Ťukni přímo do snímku (pro menší tlačítka přepni výřez na 🔍 Střed)."
                    else -> "Náhled je chráněný proti nechtěnému dotyku • pro kliknutí zapni 👆 výše."
                }
                Text(
                    text = hint,
                    fontSize = 11.5.sp,
                    color = if (remoteClickArmed) WarnAmber else MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "⏳ Načítám živý snímek obrazovky z PC...",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (showLogs) {
            if (showPreviewImg) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (logs.isEmpty()) {
                        Text(
                            text = "Zatím žádné záznamy v deníku serveru.",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        for (line in logs) {
                            Text(
                                text = line,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

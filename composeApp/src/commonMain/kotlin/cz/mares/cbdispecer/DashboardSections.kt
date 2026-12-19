package cz.mares.cbdispecer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldsSectionCard(
    status: DispecerStatus,
    selectedWorld: String,
    showExtraWorlds: Boolean,
    onToggleExtraWorlds: () -> Unit,
    onSelectWorld: (FoeWorldSpec) -> Unit,
    onFocusWorldWindow: (FoeWorldSpec) -> Unit,
    onOpenWorldNewWindow: (FoeWorldSpec) -> Unit
) {
    val primarySpecs = ALL_FOE_WORLDS.filter { it.isPrimary }
    val extraSpecs = ALL_FOE_WORLDS.filter { !it.isPrimary }
    val watchedSet = status.watchedWorlds.toSet()
    val anyExtraLiveOrSelected = extraSpecs.any {
        it.letter == selectedWorld || status.worlds[it.letter]?.online == true || status.worlds[it.letter]?.f9Armed == true || it.letter in watchedSet
    }
    val selectedSpec = findWorldSpec(selectedWorld)
    val selectedRuntime = status.worlds[selectedSpec.letter]
    val selectedIsLive = selectedRuntime?.online == true

    DispecerCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🌍 Světy FoE (priorita H)",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                onClick = onToggleExtraWorlds,
                shape = RoundedCornerShape(9.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (showExtraWorlds || anyExtraLiveOrSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Text(
                    text = if (showExtraWorlds) "🔼 Skrýt C až G" else "⋯ Další (C až G)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }

        EqualHeightRow {
            primarySpecs.forEach { spec ->
                val rt = status.worlds[spec.letter]
                val isSelected = spec.letter == selectedSpec.letter
                val isLive = rt?.online == true
                val isArmed = rt?.f9Armed == true || spec.letter in watchedSet
                val borderCol = when {
                    isSelected -> MaterialTheme.colorScheme.primary
                    isArmed -> OkGreenBright
                    isLive -> OkGreenBright.copy(alpha = 0.7f)
                    else -> MaterialTheme.colorScheme.outline
                }
                val bgCol = when {
                    isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    isArmed -> OkGreen.copy(alpha = 0.12f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val subTxt = when {
                    !status.online -> spec.czCode
                    isArmed && isLive && rt?.attrition != null -> "F9 • Osl. ${rt.attrition}"
                    isArmed -> "F9 hlídá"
                    isLive && rt?.attrition != null -> "Osl. ${rt.attrition}"
                    isLive && rt?.inCbMap == true -> "Mapa CB"
                    isLive -> "Ve městě"
                    else -> "${spec.czCode} • vyp"
                }

                Surface(
                    onClick = { onSelectWorld(spec) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    shape = RoundedCornerShape(13.dp),
                    color = bgCol,
                    border = BorderStroke(if (isSelected) 1.8.dp else if (isArmed) 1.5.dp else 1.dp, borderCol)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isArmed) {
                                Text(text = "🎯", fontSize = 11.sp, maxLines = 1)
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isLive) OkGreenBright else MaterialTheme.colorScheme.outline)
                                )
                            }
                            Text(
                                text = spec.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = subTxt,
                            fontSize = 11.sp,
                            color = if (isLive || isArmed) OkGreenBright else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (showExtraWorlds || anyExtraLiveOrSelected) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                extraSpecs.forEach { spec ->
                    val rt = status.worlds[spec.letter]
                    val isLive = rt?.online == true
                    val isArmed = rt?.f9Armed == true || spec.letter in watchedSet
                    val isSelected = spec.letter == selectedSpec.letter
                    val brd = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        isArmed || isLive -> OkGreenBright
                        else -> MaterialTheme.colorScheme.outline
                    }
                    Surface(
                        onClick = { onSelectWorld(spec) },
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            isArmed -> OkGreen.copy(alpha = 0.12f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = BorderStroke(if (isSelected) 1.6.dp else 1.dp, brd)
                    ) {
                        val dot = when {
                            isArmed -> "🎯 "
                            isLive -> "🟢 "
                            else -> ""
                        }
                        Text(
                            text = "$dot${spec.letter} (${spec.czCode})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        if (selectedIsLive) {
            EqualHeightRow {
                SecondaryTileButton(
                    label = "🖥️ Do popředí (${selectedSpec.letter})",
                    highlighted = true,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { onFocusWorldWindow(selectedSpec) }
                )
                SecondaryTileButton(
                    label = "🪟 Nové okno (${selectedSpec.czCode})",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { onOpenWorldNewWindow(selectedSpec) }
                )
            }
        } else {
            ActionTileButton(
                label = "🪟 Otevřít ${selectedSpec.title} (${selectedSpec.czCode}) v novém okně",
                containerColor = AccentCyanLight,
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenWorldNewWindow(selectedSpec) }
            )
        }
    }
}

@Composable
fun TargetsSectionCard(targets: List<SectorTargetItem>) {
    DispecerCard {
        Text(
            text = "Sledované sektory v CB",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (targets.isEmpty()) {
            Text(
                text = "Žádný sledovaný terč v limitu (nebo čekám na telemetrii z CB).",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            targets.forEachIndexed { idx, item ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val ic = if (item.isFocus) "🎯" else "⚔️"
                    Text(
                        text = "$ic ${item.shortName} (${item.penalty}%)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = item.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun LimitsSectionCard(
    status: DispecerStatus,
    penInput: String,
    attInput: String,
    marInput: String,
    onPenChange: (String) -> Unit,
    onAttChange: (String) -> Unit,
    onMarChange: (String) -> Unit,
    onLoadFromPc: () -> Unit,
    onSaveToPc: () -> Unit
) {
    DispecerCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Limity autopilota",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                onClick = onLoadFromPc,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    text = "🔄 Z PC (${status.maxPenalty}%/${status.maxAttrition})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabeledNumberField("Postih %", penInput, 3, onPenChange, Modifier.weight(1f))
            LabeledNumberField("Stop osl.", attInput, 4, onAttChange, Modifier.weight(1f))
            LabeledNumberField("Rezerva", marInput, 2, onMarChange, Modifier.weight(1f))
        }
        ActionTileButton(
            label = "💾 Uložit limity do hry",
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.fillMaxWidth(),
            onClick = onSaveToPc
        )
    }
}

@Composable
private fun LabeledNumberField(
    caption: String,
    value: String,
    maxDigits: Int,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = caption,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        OutlinedTextField(
            value = value,
            onValueChange = { onValueChange(it.filter { ch -> ch.isDigit() }.take(maxDigits)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun PreviewAndLogsCard(
    showPreviewImg: Boolean,
    onTogglePreview: () -> Unit,
    previewBitmap: ImageBitmap?,
    showLogs: Boolean,
    onToggleLogs: () -> Unit,
    logs: List<String>
) {
    DispecerCard {
        EqualHeightRow {
            SecondaryTileButton(
                label = if (showPreviewImg) "🙈 Skrýt náhled" else "📺 Náhled PC",
                highlighted = showPreviewImg,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onTogglePreview
            )
            SecondaryTileButton(
                label = if (showLogs) "📜 Skrýt deník" else "📜 Deník PC",
                highlighted = showLogs,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onToggleLogs
            )
        }

        if (showPreviewImg) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap,
                    contentDescription = "Živý náhled obrazovky PC (pouze čtení)",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                )
            } else {
                Text("Načítám snímek obrazovky PC...", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (showLogs) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                val logTxt = if (logs.isEmpty()) "Žádné záznamy z PC serveru." else logs.takeLast(12).joinToString("\n")
                Text(
                    text = logTxt,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(PaddingValues(10.dp))
                )
            }
        }
    }
}

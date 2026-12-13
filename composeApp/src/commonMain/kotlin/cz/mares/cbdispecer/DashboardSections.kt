package cz.mares.cbdispecer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TargetsSectionCard(targets: List<SectorTargetItem>) {
    DispecerCard {
        Text("Sledované sektory v CB", fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val ic = if (item.isFocus) "🎯" else "⚔️"
                    Text("$ic ${item.shortName} (${item.penalty}%)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(item.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Limity autopilota", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Surface(
                onClick = onLoadFromPc,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    text = "🔄 Načíst z PC (${status.maxPenalty}% / ${status.maxAttrition})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = penInput,
                onValueChange = { onPenChange(it.filter { ch -> ch.isDigit() }.take(3)) },
                label = { Text("Postih %") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = attInput,
                onValueChange = { onAttChange(it.filter { ch -> ch.isDigit() }.take(4)) },
                label = { Text("Stop osl.") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = marInput,
                onValueChange = { onMarChange(it.filter { ch -> ch.isDigit() }.take(2)) },
                label = { Text("Rezerva") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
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
fun PreviewAndLogsCard(
    showPreviewImg: Boolean,
    onTogglePreview: () -> Unit,
    previewBitmap: ImageBitmap?,
    showLogs: Boolean,
    onToggleLogs: () -> Unit,
    logs: List<String>
) {
    DispecerCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryTileButton(
                label = if (showPreviewImg) "🙈 Skrýt náhled PC" else "📺 Náhled obrazovky PC",
                highlighted = showPreviewImg,
                modifier = Modifier.weight(1f),
                onClick = onTogglePreview
            )
            SecondaryTileButton(
                label = if (showLogs) "📜 Skrýt deník" else "📜 Deník PC",
                highlighted = showLogs,
                modifier = Modifier.weight(1f),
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

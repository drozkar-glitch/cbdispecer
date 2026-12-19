package cz.mares.cbdispecer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun CbtWorldChip(
    spec: FoeWorldSpec,
    selected: Boolean,
    enabled: Boolean,
    savedTrial: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val borderCol = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val bgCol = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val txtCol = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .alpha(if (enabled || selected) 1f else 0.55f)
            .clip(shape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = bgCol,
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, borderCol)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Svět ${spec.letter}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = txtCol,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (savedTrial != null) "Zk. $savedTrial" else spec.czCode,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TrialStepButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CbTrialSectionCard(
    status: DispecerStatus,
    selectedTrialWorld: String,
    trialInput: String,
    onSelectTrialWorld: (String) -> Unit,
    onTrialInputChange: (String) -> Unit,
    onSaveTrial: (String, Int) -> Unit,
    onArmTrial: (String, Int) -> Unit,
    onDisarmTrial: () -> Unit
) {
    val cbt = status.cbTrial
    val armed = cbt.armed
    val worldSpec = findWorldSpec(if (armed) cbt.targetWorld else selectedTrialWorld)
    val parsedTrial = (trialInput.toIntOrNull() ?: cbt.trial).coerceIn(1, 50)

    fun stepTrial(delta: Int) {
        if (armed) return
        val next = (parsedTrial + delta).coerceIn(1, 50)
        onTrialInputChange(next.toString())
    }

    DispecerCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🎯 Start kola CB a Zkouška (1 až 50)",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            val pillTxt = if (armed) "🟢 AKTIVNÍ (${cbt.targetWorld} • Zk. ${cbt.trial})" else "⏸ VYPNUTO"
            val pillCol = if (armed) OkGreenBright else MaterialTheme.colorScheme.outline
            StatusPill(text = pillTxt, borderColor = pillCol, textColor = pillCol)
        }

        Text(
            text = "Svět pro automatický start kola CB:",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val rows = CBT_ORDERED_WORLDS.chunked(4)
        for (rowSpecs in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (spec in rowSpecs) {
                    CbtWorldChip(
                        spec = spec,
                        selected = spec.letter == worldSpec.letter,
                        enabled = !armed,
                        savedTrial = cbt.trialsByWorld[spec.letter],
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectTrialWorld(spec.letter) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrialStepButton("-5", enabled = !armed, modifier = Modifier.weight(0.85f)) { stepTrial(-5) }
            TrialStepButton("-1", enabled = !armed, modifier = Modifier.weight(0.85f)) { stepTrial(-1) }
            OutlinedTextField(
                value = if (armed) cbt.trial.toString() else trialInput,
                onValueChange = { raw ->
                    if (!armed) {
                        val digits = raw.filter { it.isDigit() }.take(2)
                        val num = digits.toIntOrNull()
                        onTrialInputChange(
                            when {
                                digits.isEmpty() -> ""
                                num != null && num > 50 -> "50"
                                num != null && num < 1 -> "1"
                                else -> digits
                            }
                        )
                    }
                },
                enabled = !armed,
                singleLine = true,
                label = { Text("Zkouška") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1.4f)
            )
            TrialStepButton("+1", enabled = !armed, modifier = Modifier.weight(0.85f)) { stepTrial(1) }
            TrialStepButton("+5", enabled = !armed, modifier = Modifier.weight(0.85f)) { stepTrial(5) }
        }

        EqualHeightRow {
            SecondaryTileButton(
                label = "💾 Uložit (${worldSpec.letter}: $parsedTrial)",
                modifier = Modifier.weight(1f).fillMaxHeight().alpha(if (armed) 0.5f else 1f),
                onClick = {
                    if (!armed) {
                        onTrialInputChange(parsedTrial.toString())
                        onSaveTrial(worldSpec.letter, parsedTrial)
                    }
                }
            )
            ActionTileButton(
                label = if (armed) "⏹ Zrušit start CB" else "🎯 Zapnout start CB",
                containerColor = if (armed) WarnAmber else OkGreen,
                contentColor = Color.White,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = {
                    if (armed) {
                        onDisarmTrial()
                    } else {
                        onTrialInputChange(parsedTrial.toString())
                        onArmTrial(worldSpec.letter, parsedTrial)
                    }
                }
            )
        }

        val infoTxt = when {
            status.online && !cbt.supported ->
                "Pro automatický start kola CB a nastavení zkoušky nainstaluj aktualizovaný PC server PmCbDispecer."
            cbt.note.isNotBlank() -> cbt.note
            else ->
                "Před 8:00 zkontroluje/restartuje Chrome, počká na start CB (i po 8:05), nastaví zkoušku 1 až 50 a předá do F9."
        }
        Text(
            text = infoTxt,
            fontSize = 11.5.sp,
            color = if (status.online && !cbt.supported) WarnAmber else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

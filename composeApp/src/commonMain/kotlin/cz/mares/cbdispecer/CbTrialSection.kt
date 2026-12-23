package cz.mares.cbdispecer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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

fun resolveEffectiveNextDayTrial(
    status: DispecerStatus,
    worldLetter: String
): Int? {
    val rt = status.worlds[worldLetter]
    val today = rt?.activeTrial ?: if (status.telemetryWorld == worldLetter) status.activeTrial else null
    val liveSel = rt?.selectedTrial ?: if (status.telemetryWorld == worldLetter) status.selectedTrial else null
    if (today != null && liveSel != null) {
        return if (liveSel != today) liveSel else null
    }
    val fromServerMap = status.cbTrial.nextDayTrialsByWorld[worldLetter]
    if (today != null && fromServerMap != null && fromServerMap == today) {
        return null
    }
    return fromServerMap
}

fun resolveEffectiveWorldTrialValue(
    status: DispecerStatus,
    worldLetter: String
): Int {
    val rt = status.worlds[worldLetter]
    val liveSel = rt?.selectedTrial ?: if (status.telemetryWorld == worldLetter) status.selectedTrial else null
    if (liveSel != null && liveSel in 1..50) return liveSel
    resolveEffectiveNextDayTrial(status, worldLetter)?.let { return it }
    status.cbTrial.trialsByWorld[worldLetter]?.let { return it }
    val today = rt?.activeTrial ?: if (status.telemetryWorld == worldLetter) status.activeTrial else null
    if (today != null && today in 1..50) return today
    return status.cbTrial.trial.coerceIn(1, 50)
}

@Composable
private fun CbtWorldChip(
    spec: FoeWorldSpec,
    selected: Boolean,
    enabled: Boolean,
    isRunning: Boolean,
    todayTrial: Int?,
    savedTrial: Int?,
    nextDayTrial: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val borderCol = when {
        selected -> MaterialTheme.colorScheme.primary
        isRunning -> OkGreenBright.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outline
    }
    val bgCol = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val txtCol = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val subTxt = when {
        todayTrial != null && nextDayTrial != null -> "$todayTrial → $nextDayTrial"
        nextDayTrial != null -> "Zítra $nextDayTrial"
        todayTrial != null -> "Dnes $todayTrial"
        savedTrial != null -> "Zk. $savedTrial"
        else -> spec.czCode
    }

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isRunning) OkGreenBright else MaterialTheme.colorScheme.outline)
                )
                Text(
                    text = "Svět ${spec.letter}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = txtCol,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = subTxt,
                fontSize = 10.5.sp,
                color = when {
                    nextDayTrial != null -> AccentCyanLight
                    todayTrial != null -> OkGreenBright
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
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
    onSetNextDayTrial: (String, Int) -> Unit,
    onArmTrial: (String, Int) -> Unit,
    onDisarmTrial: () -> Unit
) {
    val cbt = status.cbTrial
    val armed = cbt.armed
    val ndBusy = cbt.nextDayBusy
    val controlsLocked = armed || cbt.busy || ndBusy
    val worldSpec = findWorldSpec(if (armed || ndBusy) cbt.targetWorld else selectedTrialWorld)
    val parsedTrial = (trialInput.toIntOrNull() ?: resolveEffectiveWorldTrialValue(status, worldSpec.letter)).coerceIn(1, 50)
    val worldRt = status.worlds[worldSpec.letter]
    val isWorldRunning = worldRt?.windowOpen == true || worldRt?.online == true
    val todayTrial = worldRt?.activeTrial ?: if (status.telemetryWorld == worldSpec.letter) status.activeTrial else null
    val scheduledNextTrial = resolveEffectiveNextDayTrial(status, worldSpec.letter)

    fun stepTrial(delta: Int) {
        if (controlsLocked) return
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
                text = "🎯 Zkouška CB (1 až 50) a Start kola",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            val pillTxt: String
            val pillCol: Color
            when {
                ndBusy -> {
                    pillTxt = "📅 MĚNÍM (${cbt.targetWorld} • Zk. ${cbt.trial})"
                    pillCol = AccentCyanLight
                }
                armed -> {
                    pillTxt = "🟢 START (${cbt.targetWorld} • Zk. ${cbt.trial})"
                    pillCol = OkGreenBright
                }
                todayTrial != null && scheduledNextTrial != null -> {
                    pillTxt = "Dnes $todayTrial → Zítra $scheduledNextTrial"
                    pillCol = AccentCyanLight
                }
                todayTrial != null -> {
                    pillTxt = "Dnes Zk. $todayTrial"
                    pillCol = OkGreenBright
                }
                else -> {
                    pillTxt = "⏸ VYPNUTO"
                    pillCol = MaterialTheme.colorScheme.outline
                }
            }
            StatusPill(text = pillTxt, borderColor = pillCol, textColor = pillCol)
        }

        Text(
            text = "Vyber svět pro změnu zkoušky na další den (T) nebo start nového kola:",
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
                    val rt = status.worlds[spec.letter]
                    val chipToday = rt?.activeTrial ?: if (status.telemetryWorld == spec.letter) status.activeTrial else null
                    val chipNext = resolveEffectiveNextDayTrial(status, spec.letter)
                    CbtWorldChip(
                        spec = spec,
                        selected = spec.letter == worldSpec.letter,
                        enabled = !controlsLocked,
                        isRunning = rt?.windowOpen == true || rt?.online == true,
                        todayTrial = chipToday,
                        savedTrial = cbt.trialsByWorld[spec.letter],
                        nextDayTrial = chipNext,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectTrialWorld(spec.letter) }
                    )
                }
            }
        }

        val worldStateLine = buildString {
            if (isWorldRunning) {
                append("🟢 ${worldSpec.title} je zapnutý")
                if (todayTrial != null) append(" • Dnes běží Zk. $todayTrial")
                if (scheduledNextTrial != null) {
                    append(" • Na další den: Zk. $scheduledNextTrial (od půlnoci)")
                } else if (todayTrial != null) {
                    append(" (na další den beze změny)")
                } else {
                    append(" (změna platí od půlnoci)")
                }
            } else {
                append("⚪ ${worldSpec.title} není zapnutý • pro změnu na další den (klávesa T) ho nejprve otevři")
            }
        }
        Text(
            text = worldStateLine,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isWorldRunning) OkGreenBright else MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrialStepButton("-5", enabled = !controlsLocked, modifier = Modifier.weight(0.85f)) { stepTrial(-5) }
            TrialStepButton("-1", enabled = !controlsLocked, modifier = Modifier.weight(0.85f)) { stepTrial(-1) }
            OutlinedTextField(
                value = if (armed || ndBusy) cbt.trial.toString() else trialInput,
                onValueChange = { raw ->
                    if (!controlsLocked) {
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
                enabled = !controlsLocked,
                singleLine = true,
                label = { Text("Zkouška") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1.4f)
            )
            TrialStepButton("+1", enabled = !controlsLocked, modifier = Modifier.weight(0.85f)) { stepTrial(1) }
            TrialStepButton("+5", enabled = !controlsLocked, modifier = Modifier.weight(0.85f)) { stepTrial(5) }
        }

        val canChangeNextDay = status.online && isWorldRunning && !controlsLocked
        val nextDayLabel = when {
            ndBusy -> "⏳ Nastavuji Zkoušku ${cbt.trial} v mapě CB (klávesa T)..."
            isWorldRunning -> "📅 Změnit na další den (T • ${worldSpec.title}: Zk. $parsedTrial)"
            else -> "📅 Změnit na další den (T) — otevři ${worldSpec.title}"
        }
        ActionTileButton(
            label = nextDayLabel,
            containerColor = when {
                ndBusy -> WarnAmber
                canChangeNextDay -> AccentCyanLight
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (ndBusy || canChangeNextDay) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            borderColor = when {
                ndBusy -> WarnAmber
                canChangeNextDay -> AccentCyanLight
                else -> MaterialTheme.colorScheme.outline
            },
            modifier = Modifier.fillMaxWidth().alpha(if (canChangeNextDay || ndBusy) 1f else 0.6f),
            onClick = {
                if (canChangeNextDay) {
                    onTrialInputChange(parsedTrial.toString())
                    onSetNextDayTrial(worldSpec.letter, parsedTrial)
                }
            }
        )

        EqualHeightRow {
            SecondaryTileButton(
                label = "💾 Uložit (${worldSpec.letter}: $parsedTrial)",
                modifier = Modifier.weight(1f).fillMaxHeight().alpha(if (controlsLocked) 0.5f else 1f),
                onClick = {
                    if (!controlsLocked) {
                        onTrialInputChange(parsedTrial.toString())
                        onSaveTrial(worldSpec.letter, parsedTrial)
                    }
                }
            )
            ActionTileButton(
                label = if (armed) "⏹ Zrušit start CB" else "🎯 Zapnout start CB",
                containerColor = if (armed) WarnAmber else OkGreen,
                contentColor = Color.White,
                modifier = Modifier.weight(1f).fillMaxHeight().alpha(if (ndBusy) 0.5f else 1f),
                onClick = {
                    if (!ndBusy) {
                        if (armed) {
                            onDisarmTrial()
                        } else {
                            onTrialInputChange(parsedTrial.toString())
                            onArmTrial(worldSpec.letter, parsedTrial)
                        }
                    }
                }
            )
        }

        val infoTxt = when {
            status.online && !cbt.supported ->
                "Pro změnu zkoušky a automatický start kola CB nainstaluj aktualizovaný PC server PmCbDispecer."
            status.online && cbt.supported && !cbt.nextDaySupported ->
                "Pro přímou změnu zkoušky na další den přes klávesu T aktualizuj PC server PmCbDispecer."
            cbt.note.isNotBlank() -> cbt.note
            else ->
                "Tlačítko 📅 otevře v mapě CB zkoušky klávesou T, nalistuje zkoušku 1 až 50 na další den (od půlnoci) a zavře okno."
        }
        Text(
            text = infoTxt,
            fontSize = 11.5.sp,
            color = if (status.online && (!cbt.supported || !cbt.nextDaySupported)) {
                WarnAmber
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class WolDispatchResult(
    val sentCount: Int,
    val summary: String
)

interface WolSender {
    suspend fun sendWakePacket(
        macAddress: String,
        targetHosts: List<String>,
        port: Int = 9
    ): Result<WolDispatchResult>
}

@Composable
expect fun rememberWolSender(): WolSender

fun normalizeMacAddress(raw: String): String {
    val hex = buildString {
        for (ch in raw) {
            val up = ch.uppercaseChar()
            if (up in '0'..'9' || up in 'A'..'F') append(up)
        }
    }
    if (hex.length != 12 || hex == "000000000000") return ""
    return "${hex.substring(0, 2)}:${hex.substring(2, 4)}:${hex.substring(4, 6)}:" +
        "${hex.substring(6, 8)}:${hex.substring(8, 10)}:${hex.substring(10, 12)}"
}

fun parseMacBytes(rawMac: String): ByteArray? {
    val clean = normalizeMacAddress(rawMac)
    if (clean.isEmpty()) return null
    val parts = clean.split(':')
    if (parts.size != 6) return null
    val out = ByteArray(6)
    for (i in 0 until 6) {
        val v = parts[i].toIntOrNull(16) ?: return null
        out[i] = v.toByte()
    }
    return out
}

fun buildWolMagicPacket(rawMac: String): ByteArray? {
    val macBytes = parseMacBytes(rawMac) ?: return null
    val packet = ByteArray(102)
    for (i in 0 until 6) {
        packet[i] = 0xFF.toByte()
    }
    for (rep in 0 until 16) {
        macBytes.copyInto(packet, destinationOffset = 6 + rep * 6)
    }
    return packet
}

fun extractHostFromServerUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ""
    val afterScheme = if ("://" in trimmed) trimmed.substringAfter("://") else trimmed
    return afterScheme.substringBefore("/").substringBefore(":").trim()
}

fun deriveSubnetBroadcastIpv4(ip: String): String? {
    val parts = ip.trim().split('.')
    if (parts.size != 4) return null
    val nums = parts.map { it.toIntOrNull() ?: return null }
    if (nums.any { it !in 0..255 }) return null
    if (nums[0] == 127 || nums[0] == 0 || nums[3] == 255) return null
    return "${nums[0]}.${nums[1]}.${nums[2]}.255"
}

fun collectWolTargetHosts(
    primaryUrl: String,
    secondaryUrl: String = "",
    rememberedLanIp: String = ""
): List<String> {
    val set = LinkedHashSet<String>()
    listOf(
        extractHostFromServerUrl(primaryUrl),
        rememberedLanIp.trim(),
        extractHostFromServerUrl(secondaryUrl)
    ).forEach { host ->
        if (host.isNotEmpty() && host != "127.0.0.1" && host != "localhost") {
            set.add(host)
            deriveSubnetBroadcastIpv4(host)?.let { set.add(it) }
        }
    }
    set.add("255.255.255.255")
    return set.toList()
}

fun formatWatchdogCountdown(sec: Int): String {
    if (sec <= 0) return "čeká na klid"
    val mins = sec / 60
    val remS = sec % 60
    return if (mins >= 1) "${mins}m ${remS.toString().padStart(2, '0')}s" else "${remS}s"
}

private val WATCHDOG_INTERVAL_OPTIONS: List<Pair<Int, String>> = listOf(
    0 to "Vyp",
    45 to "45m",
    60 to "60m",
    90 to "90m",
    120 to "120m"
)

@Composable
private fun WatchdogIntervalChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val borderCol = if (selected) OkGreenBright else MaterialTheme.colorScheme.outline
    val bgCol = if (selected) OkGreen.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant
    val txtCol = if (selected) OkGreenBright else MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = bgCol,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderCol)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = txtCol,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
fun PcPowerSectionCard(
    status: DispecerStatus,
    activeWorldTitle: String,
    onDisplayOff: () -> Unit,
    onDisplayOn: () -> Unit,
    onSelectWatchdogInterval: (Int) -> Unit,
    onRestartBrowserNow: () -> Unit
) {
    var confirmRestart by remember { mutableStateOf(false) }
    val wd = status.watchdog

    DispecerCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "💻 Obrazovka a údržba Chrome",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            val badgeTxt: String
            val badgeCol: Color
            when {
                wd.restarting -> {
                    badgeTxt = "🔄 Restartuji FoE"
                    badgeCol = WarnAmber
                }
                wd.intervalMin <= 0 -> {
                    badgeTxt = "⏸ Restart: VYP"
                    badgeCol = MaterialTheme.colorScheme.outline
                }
                !status.autoToggle -> {
                    badgeTxt = "⏸ ${wd.intervalMin}m (čeká F9)"
                    badgeCol = WarnAmber
                }
                else -> {
                    badgeTxt = "♻️ ${formatWatchdogCountdown(wd.remainingSec)}"
                    badgeCol = OkGreenBright
                }
            }
            StatusPill(text = badgeTxt, borderColor = badgeCol, textColor = badgeCol)
        }

        EqualHeightRow {
            SecondaryTileButton(
                label = "🌙 Zhasnout displej",
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onDisplayOff
            )
            SecondaryTileButton(
                label = "☀️ Rozsvítit displej",
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onDisplayOn
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Text(
            text = "♻️ Automatický restart Chrome při nečinnosti (F9)",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for ((mins, lbl) in WATCHDOG_INTERVAL_OPTIONS) {
                WatchdogIntervalChip(
                    label = lbl,
                    selected = wd.intervalMin == mins,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectWatchdogInterval(mins) }
                )
            }
        }

        if (!confirmRestart) {
            SecondaryTileButton(
                label = if (wd.restarting) {
                    "⏳ Probíhá restart Chrome a návrat do CB..."
                } else {
                    "🔄 Restartovat FoE hned ($activeWorldTitle → CB)"
                },
                highlighted = wd.restarting,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (!wd.restarting) confirmRestart = true
                }
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(13.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.2.dp, OkGreenBright)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Čistě zavře a znovu otevře okno $activeWorldTitle v Chrome, počká na načtení města, vstoupí zpět do mapy CB a srovná LT.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    EqualHeightRow {
                        ActionTileButton(
                            label = "🔄 Ano, restartovat",
                            containerColor = OkGreen,
                            contentColor = Color.White,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = {
                                confirmRestart = false
                                onRestartBrowserNow()
                            }
                        )
                        SecondaryTileButton(
                            label = "✖ Zrušit",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = { confirmRestart = false }
                        )
                    }
                }
            }
        }

        val footerTxt = when {
            !wd.supported ->
                "Pro automatický restart Chrome nainstaluj i aktualizovaný PC server PmCbDispecer."
            wd.note.isNotBlank() -> wd.note
            wd.intervalMin <= 0 ->
                "Automatický restart prohlížeče je vypnutý (můžeš ho kdykoliv spustit ručně výše)."
            else -> {
                val lastPart = if (wd.lastRestartTxt.isNotBlank()) " • poslední: ${wd.lastRestartTxt}" else ""
                "Interval ${wd.intervalMin} min (jen při F9 a 60 s klidu myši/klávesnice) • restartů: ${wd.restartCount}$lastPart"
            }
        }
        Text(
            text = footerTxt,
            fontSize = 11.sp,
            color = if (!wd.supported) WarnAmber else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

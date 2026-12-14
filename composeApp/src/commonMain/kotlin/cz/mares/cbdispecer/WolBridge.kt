package cz.mares.cbdispecer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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

@Composable
fun PcPowerSectionCard(
    status: DispecerStatus,
    savedMac: String,
    onDisplayOff: () -> Unit,
    onDisplayOn: () -> Unit,
    onSleepPc: () -> Unit
) {
    var confirmSleep by remember { mutableStateOf(false) }
    val effMac = savedMac.ifBlank { status.wol.mac }

    DispecerCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "💻 Napájení a obrazovka PC",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            val badgeTxt: String
            val badgeCol: Color
            when {
                status.wol.wakeArmed -> {
                    badgeTxt = "🟢 WoL aktivní"
                    badgeCol = OkGreenBright
                }
                effMac.isNotBlank() -> {
                    badgeTxt = "⚡ MAC uložena"
                    badgeCol = WarnAmber
                }
                else -> {
                    badgeTxt = "⚪ Bez MAC"
                    badgeCol = MaterialTheme.colorScheme.outline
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

        if (!confirmSleep) {
            SecondaryTileButton(
                label = "💤 Uspat notebook do spánku (S3)",
                modifier = Modifier.fillMaxWidth(),
                onClick = { confirmSleep = true }
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(13.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.2.dp, WarnAmber)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Opravdu uspat notebook do režimu S3 spánku? Pro následné probuzení přes Wi-Fi měj připojenou nabíječku.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    EqualHeightRow {
                        ActionTileButton(
                            label = "💤 Ano, uspat PC",
                            containerColor = WarnAmber,
                            contentColor = Color.White,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = {
                                confirmSleep = false
                                onSleepPc()
                            }
                        )
                        SecondaryTileButton(
                            label = "✖ Zrušit",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = { confirmSleep = false }
                        )
                    }
                }
            }
        }

        val diagLine = when {
            status.wol.note.isNotBlank() -> status.wol.note
            effMac.isNotBlank() -> "Uložená WoL MAC: $effMac"
            else -> "MAC adresa se uloží automaticky po spojení s aktualizovaným PC serverem."
        }
        Text(
            text = diagLine,
            fontSize = 11.sp,
            color = if (status.wol.mac.isNotBlank() && !status.wol.wakeArmed) WarnAmber else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

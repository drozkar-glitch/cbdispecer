@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package cz.mares.cbdispecer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import platform.posix.AF_INET
import platform.posix.IPPROTO_UDP
import platform.posix.SOCK_DGRAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_BROADCAST
import platform.posix.close
import platform.posix.sendto
import platform.posix.setsockopt
import platform.posix.sockaddr_in
import platform.posix.socket

private fun hostToNetPort(port: Int): UShort {
    val p = port and 0xFFFF
    return (((p and 0xFF) shl 8) or ((p ushr 8) and 0xFF)).toUShort()
}

private fun parseIpv4ToNetOrder(ip: String): UInt? {
    val parts = ip.trim().split('.')
    if (parts.size != 4) return null
    val b0 = parts[0].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
    val b1 = parts[1].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
    val b2 = parts[2].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
    val b3 = parts[3].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
    return (b3.toUInt() shl 24) or (b2.toUInt() shl 16) or (b1.toUInt() shl 8) or b0.toUInt()
}

private object IosWolSender : WolSender {
    override suspend fun sendWakePacket(
        macAddress: String,
        targetHosts: List<String>,
        port: Int
    ): Result<WolDispatchResult> = withContext(Dispatchers.Default) {
        val cleanMac = normalizeMacAddress(macAddress)
        val magicBytes = buildWolMagicPacket(cleanMac)
            ?: return@withContext Result.failure(IllegalArgumentException("Neplatná MAC adresa pro Wake-on-LAN"))

        val ipv4Targets = targetHosts.mapNotNull { h -> parseIpv4ToNetOrder(h) }.distinct()
        if (ipv4Targets.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Žádná platná IPv4 adresa pro WoL"))
        }

        val primaryPort = port.coerceIn(1, 65535)
        val ports = if (primaryPort == 7) listOf(7, 9) else listOf(primaryPort, 7)
        var sentPackets = 0

        repeat(3) { burstIdx ->
            val fd = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
            if (fd >= 0) {
                try {
                    memScoped {
                        val bcastOpt = alloc<IntVar>()
                        bcastOpt.value = 1
                        setsockopt(fd, SOL_SOCKET, SO_BROADCAST, bcastOpt.ptr, sizeOf<IntVar>().convert())
                        magicBytes.usePinned { pinned ->
                            for (netIp in ipv4Targets) {
                                for (p in ports) {
                                    val addr = alloc<sockaddr_in>()
                                    addr.sin_len = sizeOf<sockaddr_in>().toUByte()
                                    addr.sin_family = AF_INET.toUByte()
                                    addr.sin_port = hostToNetPort(p)
                                    addr.sin_addr.s_addr = netIp
                                    val rc = sendto(
                                        fd,
                                        pinned.addressOf(0),
                                        magicBytes.size.convert(),
                                        0,
                                        addr.ptr.reinterpret(),
                                        sizeOf<sockaddr_in>().convert()
                                    )
                                    if (rc > 0) sentPackets++
                                }
                            }
                        }
                    }
                } finally {
                    close(fd)
                }
            }
            if (burstIdx < 2) delay(65L)
        }

        if (sentPackets <= 0) {
            Result.failure(IllegalStateException("Nepodařilo se odeslat UDP WoL paket"))
        } else {
            Result.success(WolDispatchResult(sentPackets, "Magic Packet ($cleanMac) odeslán"))
        }
    }
}

@Composable
actual fun rememberWolSender(): WolSender = remember { IosWolSender }

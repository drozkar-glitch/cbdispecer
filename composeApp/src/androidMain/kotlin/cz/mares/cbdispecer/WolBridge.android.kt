package cz.mares.cbdispecer

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private class AndroidWolSender(private val appContext: Context) : WolSender {
    override suspend fun sendWakePacket(
        macAddress: String,
        targetHosts: List<String>,
        port: Int
    ): Result<WolDispatchResult> = withContext(Dispatchers.IO) {
        val cleanMac = normalizeMacAddress(macAddress)
        val magicBytes = buildWolMagicPacket(cleanMac)
            ?: return@withContext Result.failure(IllegalArgumentException("Neplatná MAC adresa pro Wake-on-LAN"))

        val cm = runCatching {
            appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()

        val candidateNetworks = ArrayList<Pair<String, Network?>>()
        val extraBroadcasts = LinkedHashSet<String>()

        if (cm != null) {
            val allNets = runCatching { cm.allNetworks.toList() }.getOrDefault(emptyList())
            for (net in allNets) {
                val caps = runCatching { cm.getNetworkCapabilities(net) }.getOrNull() ?: continue
                val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                val isEth = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                when {
                    isVpn -> candidateNetworks.add("VPN" to net)
                    isWifi -> candidateNetworks.add("Wi-Fi" to net)
                    isEth -> candidateNetworks.add("LAN" to net)
                }

                if (isVpn || isWifi || isEth) {
                    val lp = runCatching { cm.getLinkProperties(net) }.getOrNull()
                    lp?.linkAddresses?.forEach { la ->
                        val addr = la.address
                        val prefix = la.prefixLength
                        if (addr is Inet4Address && !addr.isLoopbackAddress && prefix in 8..30) {
                            val raw = addr.address
                            val ipInt = ((raw[0].toInt() and 0xFF) shl 24) or
                                ((raw[1].toInt() and 0xFF) shl 16) or
                                ((raw[2].toInt() and 0xFF) shl 8) or
                                (raw[3].toInt() and 0xFF)
                            val mask = (-1) shl (32 - prefix)
                            val bcast = ipInt or mask.inv()
                            val bStr = "${(bcast ushr 24) and 0xFF}.${(bcast ushr 16) and 0xFF}." +
                                "${(bcast ushr 8) and 0xFF}.${bcast and 0xFF}"
                            extraBroadcasts.add(bStr)
                        }
                    }
                }
            }
        }
        candidateNetworks.add("Systém" to null)

        val allHostStrings = LinkedHashSet<String>()
        allHostStrings.addAll(targetHosts)
        allHostStrings.addAll(extraBroadcasts)
        if (allHostStrings.isEmpty()) allHostStrings.add("255.255.255.255")

        val resolvedTargets = ArrayList<InetAddress>()
        for (h in allHostStrings) {
            val addr = runCatching { InetAddress.getByName(h) }.getOrNull()
            if (addr is Inet4Address && resolvedTargets.none { it.hostAddress == addr.hostAddress }) {
                resolvedTargets.add(addr)
            }
        }
        if (resolvedTargets.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Nelze přeložit cílovou IP adresu pro WoL"))
        }

        val primaryPort = port.coerceIn(1, 65535)
        val ports = if (primaryPort == 7) listOf(7, 9) else listOf(primaryPort, 7)
        var sentPackets = 0
        val usedChannels = LinkedHashSet<String>()

        repeat(3) { burstIdx ->
            for ((label, net) in candidateNetworks) {
                runCatching {
                    DatagramSocket().use { sock ->
                        sock.reuseAddress = true
                        sock.broadcast = true
                        sock.soTimeout = 1200
                        if (net != null) {
                            runCatching { net.bindSocket(sock) }
                        }
                        for (addr in resolvedTargets) {
                            for (p in ports) {
                                runCatching {
                                    val pkt = DatagramPacket(magicBytes, magicBytes.size, addr, p)
                                    sock.send(pkt)
                                    sentPackets++
                                    usedChannels.add(label)
                                }
                            }
                        }
                    }
                }
            }
            if (burstIdx < 2) delay(65L)
        }

        if (sentPackets <= 0) {
            Result.failure(IllegalStateException("UDP WoL paket se nepodařilo odeslat (zkontroluj Wi-Fi, VPN a Místní síť)"))
        } else {
            val via = usedChannels.joinToString("+").ifEmpty { "UDP" }
            Result.success(WolDispatchResult(sentPackets, "Magic Packet ($cleanMac) odeslán přes $via"))
        }
    }
}

@Composable
actual fun rememberWolSender(): WolSender {
    val appCtx = LocalContext.current.applicationContext
    return remember(appCtx) { AndroidWolSender(appCtx) }
}

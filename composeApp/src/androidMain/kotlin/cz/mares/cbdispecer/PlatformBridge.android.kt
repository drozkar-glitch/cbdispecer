package cz.mares.cbdispecer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Proxy
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PREFS_NAME = "pm_cb_dispecer_prefs"
private const val LOCAL_NET_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
private const val PREF_ASKED_LOCAL_NET = "asked_local_net_perm"

private var appCtx: Context? = null
private var currentActivity: Activity? = null
private var foregroundActivity: Activity? = null
private var permissionLauncherFn: ((String) -> Unit)? = null
private var manualRequestPendingSettingsFallback = false
private val permissionRevisionState = mutableIntStateOf(0)
private val appForegroundState = mutableStateOf(true)

fun initAndroidPlatform(context: Context) {
    appCtx = context.applicationContext
}

fun attachAndroidLocalNetworkRequester(activity: Activity, launcher: (String) -> Unit) {
    currentActivity = activity
    permissionLauncherFn = launcher
}

fun detachAndroidLocalNetworkRequester(activity: Activity) {
    if (currentActivity === activity) {
        currentActivity = null
        permissionLauncherFn = null
    }
    if (foregroundActivity === activity) {
        foregroundActivity = null
    }
}

fun setAndroidAppForeground(activity: Activity, inForeground: Boolean) {
    if (inForeground) {
        foregroundActivity = activity
        appForegroundState.value = true
    } else if (foregroundActivity === activity || foregroundActivity == null) {
        foregroundActivity = null
        appForegroundState.value = false
    }
}

fun refreshAndroidLocalNetworkPermissionState() {
    permissionRevisionState.intValue++
}

private fun isLocalNetworkRuntimePermissionOnDevice(ctx: Context): Boolean {
    return runCatching {
        val info = ctx.packageManager.getPermissionInfo(LOCAL_NET_PERMISSION, 0)
        @Suppress("DEPRECATION")
        val base = info.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE
        base == PermissionInfo.PROTECTION_DANGEROUS
    }.getOrDefault(false)
}

fun requestAndroidLocalNetworkOnStartupIfNeeded() {
    val ctx = appCtx ?: return
    if (!isLocalNetworkRuntimePermissionOnDevice(ctx)) return
    if (ctx.checkSelfPermission(LOCAL_NET_PERMISSION) == PackageManager.PERMISSION_GRANTED) return
    manualRequestPendingSettingsFallback = false
    platformSavePref(PREF_ASKED_LOCAL_NET, "1")
    permissionLauncherFn?.invoke(LOCAL_NET_PERMISSION)
}

fun onAndroidLocalNetworkPermissionResult(activity: Activity, granted: Boolean) {
    permissionRevisionState.intValue++
    if (!granted && manualRequestPendingSettingsFallback) {
        manualRequestPendingSettingsFallback = false
        val canAskAgain = activity.shouldShowRequestPermissionRationale(LOCAL_NET_PERMISSION)
        if (!canAskAgain) {
            platformOpenAppSettings()
        }
    } else {
        manualRequestPendingSettingsFallback = false
    }
}

actual fun platformHasLocalNetworkPermission(): Boolean {
    val ctx = appCtx ?: return true
    if (!isLocalNetworkRuntimePermissionOnDevice(ctx)) return true
    return ctx.checkSelfPermission(LOCAL_NET_PERMISSION) == PackageManager.PERMISSION_GRANTED
}

actual fun platformRequestLocalNetworkPermission() {
    val ctx = appCtx ?: return
    if (!isLocalNetworkRuntimePermissionOnDevice(ctx)) {
        platformOpenAppSettings()
        return
    }
    if (ctx.checkSelfPermission(LOCAL_NET_PERMISSION) == PackageManager.PERMISSION_GRANTED) {
        permissionRevisionState.intValue++
        return
    }
    val act = currentActivity
    val launcher = permissionLauncherFn
    if (act != null && launcher != null) {
        manualRequestPendingSettingsFallback = true
        platformSavePref(PREF_ASKED_LOCAL_NET, "1")
        launcher.invoke(LOCAL_NET_PERMISSION)
    } else {
        platformOpenAppSettings()
    }
}

actual fun platformOpenAppSettings() {
    val ctx = currentActivity ?: appCtx ?: return
    runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", ctx.packageName, null)
            if (ctx !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        ctx.startActivity(intent)
    }
}

@Composable
actual fun rememberPlatformPermissionRevision(): Int {
    val rev by permissionRevisionState
    return rev
}

@Composable
actual fun rememberPlatformAppInForeground(): Boolean {
    val fg by appForegroundState
    return fg
}

private val IPV4_LITERAL_RE = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

private fun ipv4ToInt(addr: Inet4Address): Int {
    val b = addr.address
    return ((b[0].toInt() and 0xFF) shl 24) or
        ((b[1].toInt() and 0xFF) shl 16) or
        ((b[2].toInt() and 0xFF) shl 8) or
        (b[3].toInt() and 0xFF)
}

private fun isIpInPrefix(target: Inet4Address, netAddr: Inet4Address, prefixLen: Int): Boolean {
    if (prefixLen <= 0) return false
    if (prefixLen >= 32) return ipv4ToInt(target) == ipv4ToInt(netAddr)
    val mask = -1 shl (32 - prefixLen)
    return (ipv4ToInt(target) and mask) == (ipv4ToInt(netAddr) and mask)
}

private data class SelectedNetworkRoute(
    val network: Network?,
    val allowUnboundFallback: Boolean
)

private fun selectBestNetworkForUrl(parsedUrl: URL): SelectedNetworkRoute {
    val ctx = appCtx ?: return SelectedNetworkRoute(null, false)
    val host = parsedUrl.host ?: return SelectedNetworkRoute(null, false)
    if (!IPV4_LITERAL_RE.matches(host)) return SelectedNetworkRoute(null, false)
    val targetIpv4 = runCatching { InetAddress.getByName(host) as? Inet4Address }.getOrNull()
        ?: return SelectedNetworkRoute(null, false)
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return SelectedNetworkRoute(null, false)

    val active = runCatching { cm.activeNetwork }.getOrNull()
    @Suppress("DEPRECATION")
    val all = runCatching { cm.allNetworks.toList() }.getOrDefault(emptyList())
    val networks = buildList {
        if (active != null) add(active)
        for (n in all) {
            if (n != active) add(n)
        }
    }

    var hasActiveVpn = false
    var matchedSubnetNet: Network? = null
    var firstWifiOrEth: Network? = null

    for (net in networks) {
        val caps = runCatching { cm.getNetworkCapabilities(net) }.getOrNull() ?: continue
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            hasActiveVpn = true
        }
        val isLanTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        if (isLanTransport) {
            if (firstWifiOrEth == null) firstWifiOrEth = net
            if (matchedSubnetNet == null) {
                val lp = runCatching { cm.getLinkProperties(net) }.getOrNull()
                val sameSubnet = lp?.linkAddresses?.any { la ->
                    val la4 = la.address as? Inet4Address
                    la4 != null && isIpInPrefix(targetIpv4, la4, la.prefixLength)
                } == true
                if (sameSubnet) {
                    matchedSubnetNet = net
                }
            }
        }
    }

    if (matchedSubnetNet != null) {
        val differsFromDefault = hasActiveVpn || (active != null && active != matchedSubnetNet)
        return SelectedNetworkRoute(matchedSubnetNet, allowUnboundFallback = differsFromDefault)
    }
    if (hasActiveVpn) {
        return SelectedNetworkRoute(null, allowUnboundFallback = false)
    }
    if (targetIpv4.isSiteLocalAddress && firstWifiOrEth != null) {
        val differsFromDefault = active != null && active != firstWifiOrEth
        return SelectedNetworkRoute(firstWifiOrEth, allowUnboundFallback = differsFromDefault)
    }
    return SelectedNetworkRoute(null, allowUnboundFallback = false)
}

private fun openHttpConnectionOn(parsedUrl: URL, boundNet: Network?): HttpURLConnection {
    if (boundNet != null) {
        val viaBound = runCatching { boundNet.openConnection(parsedUrl, Proxy.NO_PROXY) as HttpURLConnection }.getOrNull()
        if (viaBound != null) return viaBound
    }
    return parsedUrl.openConnection(Proxy.NO_PROXY) as HttpURLConnection
}

private fun <T> executeWithNetworkFallback(
    urlStr: String,
    timeoutMs: Int,
    block: (HttpURLConnection) -> T
): T {
    val parsedUrl = URL(urlStr)
    val route = selectBestNetworkForUrl(parsedUrl)
    if (route.network != null && route.allowUnboundFallback) {
        val firstTry = runCatching {
            val conn = openHttpConnectionOn(parsedUrl, route.network)
            conn.connectTimeout = (timeoutMs / 2).coerceAtLeast(1500)
            conn.readTimeout = timeoutMs.coerceAtLeast(3000)
            try {
                block(conn)
            } finally {
                conn.disconnect()
            }
        }
        if (firstTry.isSuccess) return firstTry.getOrThrow()
    }

    val directNet = if (route.allowUnboundFallback) null else route.network
    val conn = openHttpConnectionOn(parsedUrl, directNet)
    conn.connectTimeout = (timeoutMs * 3 / 5).coerceIn(1800, 2600)
    conn.readTimeout = timeoutMs.coerceAtLeast(3500)
    try {
        return block(conn)
    } finally {
        conn.disconnect()
    }
}

actual suspend fun platformHttpGetText(url: String, timeoutMs: Int): Result<String> =
    withContext(Dispatchers.IO) {
        runCatching {
            executeWithNetworkFallback(url, timeoutMs) { conn ->
                conn.requestMethod = "GET"
                conn.useCaches = false
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("Cache-Control", "no-cache")
                conn.setRequestProperty("Connection", "close")
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                body
            }
        }
    }

actual suspend fun platformHttpGetBytes(url: String, timeoutMs: Int): Result<ByteArray> =
    withContext(Dispatchers.IO) {
        runCatching {
            executeWithNetworkFallback(url, timeoutMs) { conn ->
                conn.requestMethod = "GET"
                conn.useCaches = false
                conn.setRequestProperty("Cache-Control", "no-cache")
                conn.setRequestProperty("Connection", "close")
                val code = conn.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                conn.inputStream.use { it.readBytes() }
            }
        }
    }

actual suspend fun platformHttpPostJson(url: String, jsonBody: String, timeoutMs: Int): Result<String> =
    withContext(Dispatchers.IO) {
        runCatching {
            val payload = jsonBody.toByteArray(Charsets.UTF_8)
            executeWithNetworkFallback(url, timeoutMs) { conn ->
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.useCaches = false
                conn.setFixedLengthStreamingMode(payload.size)
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("Connection", "close")
                conn.outputStream.use { it.write(payload) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                resp
            }
        }
    }

actual fun platformLoadPref(key: String, defaultValue: String): String {
    val ctx = appCtx ?: return defaultValue
    return runCatching {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(key, defaultValue) ?: defaultValue
    }.getOrDefault(defaultValue)
}

actual fun platformSavePref(key: String, value: String) {
    val ctx = appCtx ?: return
    runCatching {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(key, value).apply()
    }
}

actual fun platformDecodeImage(bytes: ByteArray): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
}

actual fun platformCurrentEpochMs(): Long = System.currentTimeMillis()

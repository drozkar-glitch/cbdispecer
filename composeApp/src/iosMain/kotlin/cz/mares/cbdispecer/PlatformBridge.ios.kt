@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package cz.mares.cbdispecer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlin.coroutines.resume
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.posix.memcpy

private fun nsDataToBytes(data: NSData?): ByteArray {
    if (data == null) return ByteArray(0)
    val len = data.length.toInt()
    if (len <= 0) return ByteArray(0)
    val out = ByteArray(len)
    out.usePinned { pinned -> memcpy(pinned.addressOf(0), data.bytes, data.length) }
    return out
}

private fun bytesToNsData(bytes: ByteArray): NSData {
    if (bytes.isEmpty()) return NSData()
    return bytes.usePinned { pinned -> NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong()) }
}

actual suspend fun platformHttpGetBytes(url: String, timeoutMs: Int): Result<ByteArray> =
    suspendCancellableCoroutine { cont ->
        val nsUrl = NSURL.URLWithString(url)
        if (nsUrl == null) {
            cont.resume(Result.failure(IllegalArgumentException("Neplatna URL")))
            return@suspendCancellableCoroutine
        }
        val req = NSMutableURLRequest.requestWithURL(
            nsUrl,
            cachePolicy = NSURLRequestReloadIgnoringLocalCacheData,
            timeoutInterval = (timeoutMs.toDouble() / 1000.0).coerceAtLeast(1.5)
        )
        req.setHTTPMethod("GET")
        val task = NSURLSession.sharedSession.dataTaskWithRequest(req) { data, response, error ->
            if (!cont.isActive) return@dataTaskWithRequest
            if (error != null) {
                cont.resume(Result.failure(IllegalStateException(error.localizedDescription)))
                return@dataTaskWithRequest
            }
            val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 200
            if (code !in 200..299) {
                cont.resume(Result.failure(IllegalStateException("HTTP $code")))
                return@dataTaskWithRequest
            }
            cont.resume(Result.success(nsDataToBytes(data)))
        }
        cont.invokeOnCancellation { task.cancel() }
        task.resume()
    }

actual suspend fun platformHttpGetText(url: String, timeoutMs: Int): Result<String> =
    platformHttpGetBytes(url, timeoutMs).map { it.decodeToString() }

actual suspend fun platformHttpPostJson(url: String, jsonBody: String, timeoutMs: Int): Result<String> =
    suspendCancellableCoroutine { cont ->
        val nsUrl = NSURL.URLWithString(url)
        if (nsUrl == null) {
            cont.resume(Result.failure(IllegalArgumentException("Neplatna URL")))
            return@suspendCancellableCoroutine
        }
        val req = NSMutableURLRequest.requestWithURL(
            nsUrl,
            cachePolicy = NSURLRequestReloadIgnoringLocalCacheData,
            timeoutInterval = (timeoutMs.toDouble() / 1000.0).coerceAtLeast(1.5)
        )
        req.setHTTPMethod("POST")
        req.setValue("application/json; charset=utf-8", forHTTPHeaderField = "Content-Type")
        req.setHTTPBody(bytesToNsData(jsonBody.encodeToByteArray()))
        val task = NSURLSession.sharedSession.dataTaskWithRequest(req) { data, response, error ->
            if (!cont.isActive) return@dataTaskWithRequest
            if (error != null) {
                cont.resume(Result.failure(IllegalStateException(error.localizedDescription)))
                return@dataTaskWithRequest
            }
            val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 200
            if (code !in 200..299) {
                cont.resume(Result.failure(IllegalStateException("HTTP $code")))
                return@dataTaskWithRequest
            }
            cont.resume(Result.success(nsDataToBytes(data).decodeToString()))
        }
        cont.invokeOnCancellation { task.cancel() }
        task.resume()
    }

actual fun platformLoadPref(key: String, defaultValue: String): String =
    NSUserDefaults.standardUserDefaults.stringForKey("pmcb_$key") ?: defaultValue

actual fun platformSavePref(key: String, value: String) {
    NSUserDefaults.standardUserDefaults.setObject(value, forKey = "pmcb_$key")
}

actual fun platformDecodeImage(bytes: ByteArray): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
}

actual fun platformCurrentEpochMs(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual fun platformHasLocalNetworkPermission(): Boolean = true

actual fun platformRequestLocalNetworkPermission() {}

actual fun platformOpenAppSettings() {
    val raw = UIApplicationOpenSettingsURLString
    if (raw.isNullOrEmpty()) return
    val nsUrl = NSURL.URLWithString(raw) ?: return
    UIApplication.sharedApplication.openURL(
        nsUrl,
        options = emptyMap<Any?, Any>(),
        completionHandler = null
    )
}

@Composable
actual fun rememberPlatformPermissionRevision(): Int = 0

@Composable
actual fun rememberPlatformAppInForeground(): Boolean {
    var inForeground by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val bgObs = center.addObserverForName(
            name = UIApplicationDidEnterBackgroundNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue
        ) { _ ->
            inForeground = false
        }
        val fgObs = center.addObserverForName(
            name = UIApplicationWillEnterForegroundNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue
        ) { _ ->
            inForeground = true
        }
        val activeObs = center.addObserverForName(
            name = UIApplicationDidBecomeActiveNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue
        ) { _ ->
            inForeground = true
        }
        onDispose {
            center.removeObserver(bgObs)
            center.removeObserver(fgObs)
            center.removeObserver(activeObs)
        }
    }
    return inForeground
}

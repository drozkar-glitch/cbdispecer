package cz.mares.cbdispecer

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private var appCtx: Context? = null
private const val PREFS_NAME = "pm_cb_dispecer_prefs"

fun initAndroidPlatform(context: Context) {
    appCtx = context.applicationContext
}

actual suspend fun platformHttpGetText(url: String, timeoutMs: Int): Result<String> =
    withContext(Dispatchers.IO) {
        val effTimeout = timeoutMs.coerceAtLeast(6000)
        runCatching {
            val conn = (URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = effTimeout
                readTimeout = effTimeout
                useCaches = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Connection", "close")
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                body
            } finally {
                conn.disconnect()
            }
        }
    }

actual suspend fun platformHttpGetBytes(url: String, timeoutMs: Int): Result<ByteArray> =
    withContext(Dispatchers.IO) {
        val effTimeout = timeoutMs.coerceAtLeast(6000)
        runCatching {
            val conn = (URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = effTimeout
                readTimeout = effTimeout
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Connection", "close")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }
    }

actual suspend fun platformHttpPostJson(url: String, jsonBody: String, timeoutMs: Int): Result<String> =
    withContext(Dispatchers.IO) {
        val effTimeout = timeoutMs.coerceAtLeast(6000)
        runCatching {
            val payload = jsonBody.toByteArray(Charsets.UTF_8)
            val conn = (URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = effTimeout
                readTimeout = effTimeout
                doOutput = true
                useCaches = false
                setFixedLengthStreamingMode(payload.size)
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Connection", "close")
            }
            try {
                conn.outputStream.use { it.write(payload) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                resp
            } finally {
                conn.disconnect()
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

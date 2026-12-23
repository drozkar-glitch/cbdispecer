package cz.mares.cbdispecer

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

expect suspend fun platformHttpGetText(url: String, timeoutMs: Int = 4000): Result<String>
expect suspend fun platformHttpGetBytes(url: String, timeoutMs: Int = 5000): Result<ByteArray>
expect suspend fun platformHttpPostJson(url: String, jsonBody: String, timeoutMs: Int = 4500): Result<String>
expect fun platformLoadPref(key: String, defaultValue: String): String
expect fun platformSavePref(key: String, value: String)
expect fun platformDecodeImage(bytes: ByteArray): ImageBitmap?
expect fun platformCurrentEpochMs(): Long

expect fun platformHasLocalNetworkPermission(): Boolean
expect fun platformRequestLocalNetworkPermission()
expect fun platformOpenAppSettings()

@Composable
expect fun rememberPlatformPermissionRevision(): Int

@Composable
expect fun rememberPlatformAppInForeground(): Boolean

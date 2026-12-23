package cz.mares.cbdispecer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {

    private val localNetPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onAndroidLocalNetworkPermissionResult(this, granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initAndroidPlatform(applicationContext)
        attachAndroidLocalNetworkRequester(this) { perm ->
            localNetPermissionLauncher.launch(perm)
        }
        enableEdgeToEdge()
        setContent {
            App()
        }
        requestAndroidLocalNetworkOnStartupIfNeeded()
    }

    override fun onStart() {
        super.onStart()
        setAndroidAppForeground(this, true)
    }

    override fun onResume() {
        super.onResume()
        setAndroidAppForeground(this, true)
        refreshAndroidLocalNetworkPermissionState()
    }

    override fun onStop() {
        setAndroidAppForeground(this, false)
        super.onStop()
    }

    override fun onDestroy() {
        detachAndroidLocalNetworkRequester(this)
        super.onDestroy()
    }
}

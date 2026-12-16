package com.muzix.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muzix.app.ui.navigation.MuzixApp
import com.muzix.app.ui.theme.MuzixTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /** Deep links waiting to be routed by the navigation graph (cold start and singleTask re-delivery). */
    private val pendingDeepLinks = MutableStateFlow<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The launch intent is only routed on a fresh start; on recreation the NavController
        // restores its own back stack and replaying the link would push a duplicate screen.
        if (savedInstanceState == null) {
            pendingDeepLinks.value = intent?.takeIf { it.data != null }
        }
        setContent {
            val deepLinkIntent by pendingDeepLinks.collectAsStateWithLifecycle()
            MuzixTheme {
                MuzixApp(
                    deepLinkIntent = deepLinkIntent,
                    onDeepLinkHandled = { pendingDeepLinks.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.data != null) pendingDeepLinks.value = intent
    }
}

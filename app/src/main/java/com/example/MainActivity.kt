package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.MathDocxApp

class MainActivity : ComponentActivity() {

    private var pendingDocxUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDocxUri = extractDocxUri(intent)

        setContent {
            MathDocxApp(
                incomingDocxUri = pendingDocxUri,
                onIncomingUriConsumed = { pendingDocxUri = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val uri = extractDocxUri(intent)
        if (uri != null) {
            pendingDocxUri = uri
        }
    }

    private fun extractDocxUri(intent: Intent?): Uri? {
        if (intent?.action == Intent.ACTION_VIEW) {
            return intent.data
        }
        return null
    }
}

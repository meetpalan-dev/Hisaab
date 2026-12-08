package com.palan.hisaab

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.palan.hisaab.data.HisaabSettings
import com.palan.hisaab.ui.nav.HisaabNavHost
import com.palan.hisaab.ui.theme.HisaabTheme

class MainActivity : ComponentActivity() {
    /** A Google Pay statement PDF shared into the app, waiting to be imported (null when none). */
    private var sharedStatement by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readSharedPdf(intent)
        val app = application as HisaabApplication
        setContent {
            HisaabApp(app, sharedStatement, onStatementHandled = { sharedStatement = null })
        }
    }

    // singleTop: sharing a PDF while the app is already open arrives here instead of starting a second copy.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readSharedPdf(intent)
    }

    private fun readSharedPdf(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "application/pdf") return
        sharedStatement = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }
}

@Composable
fun HisaabApp(app: HisaabApplication, sharedStatement: Uri?, onStatementHandled: () -> Unit) {
    val settings by app.settingsRepository.settings.collectAsState(initial = HisaabSettings())
    HisaabTheme(
        useMaterialYou = settings.useMaterialYou,
        themeMode = settings.themeMode,
        accentColor = settings.accentColor
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            HisaabNavHost(
                repository = app.repository,
                settingsRepository = app.settingsRepository,
                sharedStatement = sharedStatement,
                onStatementHandled = onStatementHandled
            )
        }
    }
}

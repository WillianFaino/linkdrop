package com.linkdrop.app.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.data.prefs.UserSettings
import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.ui.components.QuickDownloadSheet
import com.linkdrop.app.ui.theme.LinkDropTheme

class ShareReceiverActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val urls = extractSharedUrls(intent)
        if (urls.isEmpty()) {
            Toast.makeText(this, "Nenhum link válido encontrado no compartilhamento.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val app = application as LinkDropApplication

        setContent {
            val settings by app.preferences.settingsFlow.collectAsState(initial = UserSettings())
            LinkDropTheme(dynamicColor = settings.useDynamicColor) {
                var defaultOptions by remember { mutableStateOf<DownloadOptions?>(null) }

                LaunchedEffect(Unit) {
                    val current = app.preferences.currentSettings()
                    if (current.instantDownloadEnabled) {
                        app.queueManager.enqueueUrls(urls, current.toDefaultOptions())
                        val msg = if (urls.size > 1) {
                            "${urls.size} downloads adicionados à fila"
                        } else {
                            "Download iniciado em segundo plano"
                        }
                        Toast.makeText(this@ShareReceiverActivity, msg, Toast.LENGTH_SHORT).show()
                        finish()
                    } else {
                        defaultOptions = current.toDefaultOptions()
                    }
                }

                defaultOptions?.let { initial ->
                    QuickDownloadSheet(
                        urls = urls,
                        initialOptions = initial,
                        onDismiss = { finish() },
                        onConfirm = { chosen ->
                            app.queueManager.enqueueUrls(urls, chosen)
                            Toast.makeText(
                                this@ShareReceiverActivity,
                                "Adicionado à fila de downloads",
                                Toast.LENGTH_SHORT
                            ).show()
                            finish()
                        }
                    )
                }
            }
        }
    }

    private fun extractSharedUrls(intent: Intent?): List<String> {
        if (intent == null) return emptyList()
        val texts = mutableListOf<String>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)?.let { texts += it }
                intent.getStringExtra(Intent.EXTRA_SUBJECT)?.let { texts += it }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                intent.getStringArrayListExtra(Intent.EXTRA_TEXT)?.let { texts += it }
            }
        }
        return texts.flatMap { UrlParser.extractUrls(it) }.distinct()
    }
}
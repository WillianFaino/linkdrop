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
import com.linkdrop.app.domain.model.QuickShareAction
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
                    when (current.quickShareAction) {
                        QuickShareAction.DOWNLOAD_NOW -> {
                            app.queueManager.enqueueUrls(urls, current.toDefaultOptions(), startImmediately = true)
                            val msg = if (urls.size > 1) "${urls.size} downloads iniciados" else "Download iniciado"
                            Toast.makeText(this@ShareReceiverActivity, msg, Toast.LENGTH_SHORT).show()
                            finish()
                        }
                        QuickShareAction.QUEUE_SILENT -> {
                            app.queueManager.enqueueUrls(urls, current.toDefaultOptions(), startImmediately = false)
                            val msg = if (urls.size > 1) "${urls.size} links guardados na fila" else "Salvo na fila"
                            Toast.makeText(this@ShareReceiverActivity, msg, Toast.LENGTH_SHORT).show()
                            finish()
                        }
                        QuickShareAction.ASK_BOTTOM_SHEET -> {
                            defaultOptions = current.toDefaultOptions()
                        }
                    }
                }

                defaultOptions?.let { initial ->
                    QuickDownloadSheet(
                        urls = urls,
                        initialOptions = initial,
                        previewFetcher = app.linkPreviewFetcher,
                        onDismiss = { finish() },
                        onConfirm = { chosen, previews ->
                            app.queueManager.enqueueUrls(
                                urls = urls,
                                options = chosen,
                                startImmediately = true,
                                previewsByUrl = previews
                            )
                            Toast.makeText(this@ShareReceiverActivity, "Download iniciado", Toast.LENGTH_SHORT).show()
                            finish()
                        },
                        onQueueOnly = { chosen, previews ->
                            app.queueManager.enqueueUrls(
                                urls = urls,
                                options = chosen,
                                startImmediately = false,
                                previewsByUrl = previews
                            )
                            Toast.makeText(this@ShareReceiverActivity, "Adicionado à fila", Toast.LENGTH_SHORT).show()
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
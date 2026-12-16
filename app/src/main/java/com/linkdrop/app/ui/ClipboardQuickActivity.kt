package com.linkdrop.app.ui

import android.content.ClipboardManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.data.prefs.UserSettings
import com.linkdrop.app.domain.ClipboardLinkTracker
import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.QuickShareAction
import com.linkdrop.app.ui.components.QuickDownloadSheet
import com.linkdrop.app.ui.theme.LinkDropTheme
import kotlinx.coroutines.launch

class ClipboardQuickActivity : ComponentActivity() {

    private var hasHandledFocus = false
    private var sheetUrls by mutableStateOf<List<String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as LinkDropApplication

        setContent {
            val settings by app.preferences.settingsFlow.collectAsState(initial = UserSettings())
            LinkDropTheme(dynamicColor = settings.useDynamicColor) {
                sheetUrls?.let { urls ->
                    QuickDownloadSheet(
                        urls = urls,
                        initialOptions = settings.toDefaultOptions(),
                        previewFetcher = app.linkPreviewFetcher,
                        onDismiss = { finish() },
                        onConfirm = { chosen, previews ->
                            urls.firstOrNull()?.let { ClipboardLinkTracker.markHandled(it) }
                            app.queueManager.enqueueUrls(
                                urls = urls,
                                options = chosen,
                                startImmediately = true,
                                previewsByUrl = previews
                            )
                            Toast.makeText(this@ClipboardQuickActivity, "Download iniciado", Toast.LENGTH_SHORT).show()
                            finish()
                        },
                        onQueueOnly = { chosen, previews ->
                            urls.firstOrNull()?.let { ClipboardLinkTracker.markHandled(it) }
                            app.queueManager.enqueueUrls(
                                urls = urls,
                                options = chosen,
                                startImmediately = false,
                                previewsByUrl = previews
                            )
                            Toast.makeText(this@ClipboardQuickActivity, "Adicionado à fila", Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || hasHandledFocus) return
        hasHandledFocus = true

        val clipboard = getSystemService(ClipboardManager::class.java)
        val rawText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        val urls = UrlParser.extractUrls(rawText)

        if (urls.isEmpty()) {
            Toast.makeText(this, "Nenhum link válido na área de transferência", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val app = application as LinkDropApplication
        lifecycleScope.launch {
            val settings = app.preferences.currentSettings()
            when (settings.quickShareAction) {
                QuickShareAction.DOWNLOAD_NOW -> {
                    urls.firstOrNull()?.let { ClipboardLinkTracker.markHandled(it) }
                    app.queueManager.enqueueUrls(urls, settings.toDefaultOptions(), startImmediately = true)
                    Toast.makeText(this@ClipboardQuickActivity, "Download iniciado", Toast.LENGTH_SHORT).show()
                    finish()
                }
                QuickShareAction.QUEUE_SILENT -> {
                    urls.firstOrNull()?.let { ClipboardLinkTracker.markHandled(it) }
                    app.queueManager.enqueueUrls(urls, settings.toDefaultOptions(), startImmediately = false)
                    Toast.makeText(this@ClipboardQuickActivity, "Salvo na fila", Toast.LENGTH_SHORT).show()
                    finish()
                }
                QuickShareAction.ASK_BOTTOM_SHEET -> {
                    sheetUrls = urls
                }
            }
        }
    }
}
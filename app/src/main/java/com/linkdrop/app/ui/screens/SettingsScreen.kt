package com.linkdrop.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.linkdrop.app.BuildConfig
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.data.prefs.UserSettings
import com.linkdrop.app.data.update.ApkUpdaterUtils
import com.linkdrop.app.data.update.ReleaseInfo
import com.linkdrop.app.domain.model.GifPreset
import com.linkdrop.app.domain.model.MediaMode
import com.linkdrop.app.domain.model.QuickShareAction
import com.linkdrop.app.domain.model.VideoQuality
import com.linkdrop.app.overlay.FloatingBubbleService
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    app: LinkDropApplication,
    onOpenCookies: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.preferences.settingsFlow.collectAsState(initial = UserSettings())
    val bubbleRunning by FloatingBubbleService.isRunning.collectAsState()

    var folderText by remember(settings.rootFolderName) { mutableStateOf(settings.rootFolderName) }
    var ytDlpStatus by remember { mutableStateOf("Versão atual: ${app.ytDlpEngine.currentVersion() ?: "embutida"}") }
    var isUpdatingYtDlp by remember { mutableStateOf(false) }

    var apkStatus by remember { mutableStateOf("Versão do app: v${BuildConfig.VERSION_NAME}") }
    var isCheckingApk by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var apkDownloadJob by remember { mutableStateOf<Job?>(null) }
    var apkProgress by remember { mutableFloatStateOf(0f) }
    var apkDownloadLabel by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        app.ytDlpEngine.currentVersion()?.let { ver ->
            ytDlpStatus = "Versão atual: $ver"
        }
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(text = "Configurações", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Contas e Cookies locais", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Conecte Instagram, X, TikTok ou importe cookies.txt para baixar Stories e posts privados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = onOpenCookies, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Cookie, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gerenciar")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Comportamento e Bolinha Rápida", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)

                Text("Ao compartilhar ou usar atalho / bolinha:", style = MaterialTheme.typography.labelLarge)
                QuickShareAction.entries.forEach { action ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { scope.launch { app.preferences.setQuickShareAction(action) } }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = settings.quickShareAction == action, onClick = { scope.launch { app.preferences.setQuickShareAction(action) } })
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(action.label, style = MaterialTheme.typography.bodyMedium)
                            Text(action.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Bolinha flutuante sob demanda", style = MaterialTheme.typography.bodyMedium)
                        Text("Usa apenas sobreposição de tela (sem Acessibilidade, não interfere com bancos).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = bubbleRunning,
                        onCheckedChange = { enable ->
                            if (!enable) FloatingBubbleService.stop(context)
                            else if (Settings.canDrawOverlays(context)) FloatingBubbleService.start(context)
                            else {
                                Toast.makeText(context, "Autorize 'Sobrepor a outros apps' primeiro", Toast.LENGTH_LONG).show()
                                context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                            }
                        }
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Abrir Bottom Sheet ao detectar link copiado", style = MaterialTheme.typography.bodyMedium)
                        Text("Ao abrir o LinkDrop com um link novo copiado, exibe o Bottom Sheet direto.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.autoOpenClipboardSheet, onCheckedChange = { scope.launch { app.preferences.setAutoOpenClipboardSheet(it) } })
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Cores dinâmicas (Material You)", style = MaterialTheme.typography.bodyMedium)
                        Text("Desligado usa a paleta oficial Obsidian Mint.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.useDynamicColor, onCheckedChange = { scope.launch { app.preferences.setUseDynamicColor(it) } })
                }

                Text("Modo padrão", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MediaMode.entries.forEach { mode ->
                        FilterChip(selected = settings.defaultMode == mode, onClick = { scope.launch { app.preferences.setDefaultMode(mode) } }, label = { Text(mode.label) }, colors = chipColors)
                    }
                }

                Text("Qualidade padrão de vídeo", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoQuality.entries.forEach { quality ->
                        FilterChip(selected = settings.defaultVideoQuality == quality, onClick = { scope.launch { app.preferences.setDefaultVideoQuality(quality) } }, label = { Text(quality.label) }, colors = chipColors)
                    }
                }

                Text("Preset padrão de GIF", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GifPreset.entries.forEach { preset ->
                        FilterChip(selected = settings.defaultGifPreset == preset, onClick = { scope.launch { app.preferences.setDefaultGifPreset(preset) } }, label = { Text(preset.label) }, colors = chipColors)
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pastas e Fila", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Baixar fila somente no Wi-Fi", style = MaterialTheme.typography.bodyMedium)
                        Text("Acumula links no 4G/5G e só inicia quando conectar no Wi-Fi.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.wifiOnlyQueue, onCheckedChange = { scope.launch { app.preferences.setWifiOnlyQueue(it) } })
                }

                OutlinedTextField(
                    value = folderText,
                    onValueChange = { folderText = it },
                    label = { Text("Pasta raiz na Galeria") },
                    supportingText = { Text("Cria subpastas: Vídeos, Áudios, GIFs e Imagens") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            app.preferences.setRootFolderName(folderText)
                            Toast.makeText(context, "Pasta atualizada", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Salvar nome da pasta") }

                Text("Downloads simultâneos: ${settings.maxConcurrentDownloads}", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.maxConcurrentDownloads.toFloat(),
                    onValueChange = { value -> scope.launch { app.preferences.setMaxConcurrentDownloads(value.toInt()) } },
                    valueRange = 1f..5f,
                    steps = 3
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Atualizações", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-atualizar yt-dlp ao abrir", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = settings.autoUpdateYtDlp, onCheckedChange = { scope.launch { app.preferences.setAutoUpdateYtDlp(it) } })
                }

                Text(ytDlpStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = {
                        isUpdatingYtDlp = true
                        ytDlpStatus = "Verificando atualização do yt-dlp..."
                        scope.launch {
                            val result = runCatching { app.ytDlpEngine.updateExtractor() }
                            ytDlpStatus = result.getOrElse { "Erro: ${it.message}" }
                            isUpdatingYtDlp = false
                        }
                    },
                    enabled = !isUpdatingYtDlp,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Update, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isUpdatingYtDlp) "Atualizando..." else "Atualizar yt-dlp agora")
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(apkStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(
                    onClick = {
                        isCheckingApk = true
                        apkStatus = "Consultando GitHub Releases..."
                        scope.launch {
                            val res = app.releaseChecker.checkLatestRelease(
                                repoSlug = settings.githubReleasesRepo,
                                currentVersion = BuildConfig.VERSION_NAME
                            )
                            res.onSuccess { info ->
                                if (info.isNewer) {
                                    apkStatus = "Nova versão disponível: ${info.tagName} (APK limpo automaticamente após instalar)"
                                    availableRelease = info
                                } else {
                                    apkStatus = "App atualizado (${info.tagName})"
                                    availableRelease = null
                                }
                            }.onFailure { err ->
                                apkStatus = err.message ?: "Falha ao verificar releases"
                            }
                            isCheckingApk = false
                        }
                    },
                    enabled = !isCheckingApk && apkDownloadJob == null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isCheckingApk) "Verificando..." else "Verificar atualização do APK")
                }

                if (apkDownloadJob != null) {
                    LinearProgressIndicator(
                        progress = { apkProgress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(apkDownloadLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = {
                            apkDownloadJob?.cancel()
                            apkDownloadJob = null
                            apkDownloadLabel = ""
                            apkStatus = "Download cancelado"
                        }) { Text("Cancelar") }
                    }
                } else {
                    availableRelease?.let { rel ->
                        val apkUrl = rel.apkDownloadUrl
                        if (apkUrl != null) {
                            Button(
                                onClick = {
                                    if (!app.apkUpdater.canInstallPackages()) {
                                        Toast.makeText(context, "Autorize 'Instalar apps desconhecidos' e toque novamente", Toast.LENGTH_LONG).show()
                                        context.startActivity(app.apkUpdater.buildUnknownSourcesSettingsIntent())
                                        return@Button
                                    }
                                    apkProgress = 0f
                                    apkDownloadLabel = "Iniciando download..."
                                    apkDownloadJob = scope.launch {
                                        runCatching {
                                            app.apkUpdater.downloadApk(apkUrl, rel.tagName) { down, total ->
                                                apkProgress = ApkUpdaterUtils.calculateProgress(down, total)
                                                val totalLabel = if (total > 0L) " / ${ApkUpdaterUtils.formatMegabytes(total)}" else ""
                                                apkDownloadLabel = "${ApkUpdaterUtils.formatMegabytes(down)}$totalLabel"
                                            }
                                        }.onSuccess { apkFile ->
                                            apkDownloadJob = null
                                            apkStatus = "Download concluído · abrindo instalador..."
                                            context.startActivity(app.apkUpdater.buildInstallIntent(apkFile))
                                        }.onFailure { err ->
                                            apkDownloadJob = null
                                            apkStatus = err.message ?: "Erro ao baixar atualização"
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Baixar e instalar ${rel.tagName}")
                            }
                        }

                        TextButton(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl ?: rel.releaseUrl)))
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Abrir no navegador")
                        }
                    }
                }
            }
        }
    }
}
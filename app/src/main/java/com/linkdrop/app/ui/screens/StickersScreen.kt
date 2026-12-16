package com.linkdrop.app.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.data.db.StickerItemEntity
import com.linkdrop.app.data.db.StickerPackEntity
import com.linkdrop.app.data.prefs.UserSettings
import com.linkdrop.app.stickers.StickerSourceType
import com.linkdrop.app.stickers.StickerValidation
import kotlinx.coroutines.launch

@Composable
fun StickersScreen(
    app: LinkDropApplication,
    onOpenStickerEditor: (uriString: String, sourceType: StickerSourceType, preselectedPackId: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val packs by app.stickerPackRepository.observeAllPacks().collectAsState(initial = emptyList())
    val allStickers by app.stickerPackRepository.observeAllStickers().collectAsState(initial = emptyList())
    val settings by app.preferences.settingsFlow.collectAsState(initial = UserSettings())

    var activePackId by remember { mutableStateOf<String?>(null) }
    var showCreatePackDialog by remember { mutableStateOf(false) }
    var selectedSticker by remember { mutableStateOf<StickerItemEntity?>(null) }
    var pendingDeletePack by remember { mutableStateOf<StickerPackEntity?>(null) }
    var showMoveDialogFor by remember { mutableStateOf<StickerItemEntity?>(null) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri)
            val sourceType = StickerSourceType.fromMimeType(mime, uri.toString())
            onOpenStickerEditor(uri.toString(), sourceType, activePackId)
        }
    }

    val activePack = remember(packs, activePackId) { packs.firstOrNull { it.id == activePackId } }

    if (activePack != null) {
        val packStickers = remember(allStickers, activePack.id) {
            allStickers.filter { it.packId == activePack.id }
        }
        val canExport = StickerValidation.canExportPackToWhatsApp(packStickers.size)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { activePackId = null }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(activePack.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${packStickers.size}/${StickerValidation.MAX_PACK_STICKERS} · ${if (activePack.isAnimated) "Animado" else "Estático"} · por ${activePack.publisher}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { pendingDeletePack = activePack }) {
                    Icon(Icons.Default.Delete, contentDescription = "Excluir pacote", tint = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        mediaPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Adicionar mídia")
                }

                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(app.stickerPackRepository.buildAddToWhatsAppIntent(activePack))
                        }.onFailure {
                            Toast.makeText(context, "WhatsApp não encontrado ou pacote inválido", Toast.LENGTH_LONG).show()
                        }
                    },
                    enabled = canExport,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("WhatsApp")
                }
            }

            if (!canExport) {
                Text(
                    text = "O WhatsApp exige pelo menos 3 figurinhas neste pacote para adicionar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(packStickers, key = { it.id }) { item ->
                    val file = app.stickerPackRepository.stickerFile(item.packId, item.fileName)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clickable { selectedSticker = item },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Box(modifier = Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.Center) {
                            AsyncImage(
                                model = file,
                                contentDescription = "Figurinha",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp)
        ) {
            Text("Figurinhas", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                text = "Organize seus pacotes e envie direto para o WhatsApp (3 a 30 figurinhas).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showCreatePackDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Novo pacote")
                }

                Button(
                    onClick = {
                        mediaPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Importar mídia")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (packs.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Nenhum pacote criado", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Crie um pacote ou abra qualquer vídeo/foto na Galeria e toque em 'Criar Figurinha'.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(packs, key = { it.id }) { pack ->
                        val count = allStickers.count { it.packId == pack.id }
                        val trayFile = app.stickerPackRepository.trayIconFile(pack.id, pack.trayIconFile)
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { activePackId = pack.id },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = trayFile,
                                    contentDescription = pack.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pack.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "$count/30 · ${if (pack.isAnimated) "Animado" else "Estático"} · ${pack.publisher}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (StickerValidation.canExportPackToWhatsApp(count)) {
                                    Button(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(app.stickerPackRepository.buildAddToWhatsAppIntent(pack))
                                            }.onFailure {
                                                Toast.makeText(context, "WhatsApp não encontrado", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("WhatsApp")
                                    }
                                } else {
                                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                                        Text(
                                            text = "${count}/3 mín",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePackDialog) {
        var name by remember { mutableStateOf("") }
        var author by remember { mutableStateOf("Willian") }
        var isAnimated by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showCreatePackDialog = false },
            title = { Text("Novo pacote de figurinhas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nome do pacote") }, singleLine = true)
                    OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Autor") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = isAnimated, onClick = { isAnimated = true }, label = { Text("Animado") })
                        FilterChip(selected = !isAnimated, onClick = { isAnimated = false }, label = { Text("Estático") })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val created = app.stickerPackRepository.createPack(name, author, isAnimated)
                        activePackId = created.id
                        showCreatePackDialog = false
                    }
                }) { Text("Criar") }
            },
            dismissButton = { TextButton(onClick = { showCreatePackDialog = false }) { Text("Cancelar") } }
        )
    }

    selectedSticker?.let { item ->
        val file = app.stickerPackRepository.stickerFile(item.packId, item.fileName)
        AlertDialog(
            onDismissRequest = { selectedSticker = null },
            title = { Text("Figurinha (${item.fileSizeBytes / 1024} KB)") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    AsyncImage(model = file, contentDescription = null, modifier = Modifier.size(180.dp))
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        scope.launch {
                            app.stickerPackRepository.exportStickerToGallery(item, settings.rootFolderName)
                            Toast.makeText(context, "WebP salvo na Galeria!", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Salvar WebP")
                    }
                    TextButton(onClick = {
                        showMoveDialogFor = item
                        selectedSticker = null
                    }) {
                        Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Mover")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    scope.launch {
                        app.stickerPackRepository.deleteSticker(item.id)
                        selectedSticker = null
                    }
                }) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

    showMoveDialogFor?.let { item ->
        val candidates = packs.filter { it.id != item.packId && it.isAnimated == item.isAnimated }
        AlertDialog(
            onDismissRequest = { showMoveDialogFor = null },
            title = { Text("Mover para qual pacote?") },
            text = {
                if (candidates.isEmpty()) {
                    Text("Crie outro pacote ${if (item.isAnimated) "animado" else "estático"} primeiro.")
                } else {
                    Column {
                        candidates.forEach { target ->
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { app.stickerPackRepository.moveSticker(item.id, target.id) }
                                        .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show() }
                                    showMoveDialogFor = null
                                }
                            }) { Text(target.name) }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showMoveDialogFor = null }) { Text("Fechar") } }
        )
    }

    pendingDeletePack?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeletePack = null },
            title = { Text("Excluir pacote '${target.name}'?") },
            text = { Text("Todas as figurinhas deste pacote serão apagadas do aparelho.") },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        app.stickerPackRepository.deletePack(target.id)
                        pendingDeletePack = null
                        activePackId = null
                    }
                }) { Text("Excluir") }
            },
            dismissButton = { TextButton(onClick = { pendingDeletePack = null }) { Text("Cancelar") } }
        )
    }
}
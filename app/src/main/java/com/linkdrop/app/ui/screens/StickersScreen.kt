package com.linkdrop.app.ui.screens

import android.content.Intent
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
import androidx.compose.runtime.LaunchedEffect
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
import com.linkdrop.app.stickers.InstalledWhatsAppTarget
import com.linkdrop.app.stickers.StickerSourceType
import com.linkdrop.app.stickers.StickerValidation
import com.linkdrop.app.stickers.WhatsAppAddOutcome
import com.linkdrop.app.stickers.WhatsAppExportRoute
import com.linkdrop.app.stickers.WhatsAppStickerIntegration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var exportingPackId by remember { mutableStateOf<String?>(null) }
    var whitelistRefreshTick by remember { mutableStateOf(0) }
    var whitelistedPackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingWhatsAppChoice by remember { mutableStateOf<Pair<StickerPackEntity, List<InstalledWhatsAppTarget>>?>(null) }
    var whatsAppErrorMessage by remember { mutableStateOf<String?>(null) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri)
            val sourceType = StickerSourceType.fromMimeType(mime, uri.toString())
            onOpenStickerEditor(uri.toString(), sourceType, activePackId)
        }
    }

    val addToWhatsAppLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        when (val outcome = WhatsAppStickerIntegration.parseActivityResult(result.resultCode, result.data)) {
            WhatsAppAddOutcome.Added -> {
                Toast.makeText(context, "Pacote adicionado ao WhatsApp!", Toast.LENGTH_SHORT).show()
                whitelistRefreshTick++
            }
            WhatsAppAddOutcome.AlreadyAdded -> {
                Toast.makeText(context, "Este pacote já está no WhatsApp.", Toast.LENGTH_SHORT).show()
                whitelistRefreshTick++
            }
            is WhatsAppAddOutcome.ValidationError -> {
                whatsAppErrorMessage = "O WhatsApp recusou o pacote:\n\n${outcome.reason}"
            }
            WhatsAppAddOutcome.Cancelled -> {
                Toast.makeText(context, "Envio cancelado.", Toast.LENGTH_SHORT).show()
            }
            WhatsAppAddOutcome.NotAdded -> {
                Toast.makeText(context, "Pacote não adicionado ao WhatsApp.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(packs, whitelistRefreshTick) {
        whitelistedPackIds = withContext(Dispatchers.IO) {
            packs.filter { pack ->
                WhatsAppStickerIntegration.isPackAddedInAnyWhatsApp(context, pack.id)
            }.map { it.id }.toSet()
        }
    }

    fun launchPackToWhatsAppPackage(pack: StickerPackEntity, targetPackage: String?) {
        val intent = app.stickerPackRepository.buildAddToWhatsAppIntent(pack, targetPackage)
        val launchIntent = if (targetPackage == null) {
            Intent.createChooser(intent, "Adicionar ao WhatsApp")
        } else {
            intent
        }
        runCatching {
            addToWhatsAppLauncher.launch(launchIntent)
        }.onFailure {
            whatsAppErrorMessage = "Não foi possível abrir o WhatsApp neste aparelho."
        }
    }

    fun requestAddPackToWhatsApp(pack: StickerPackEntity) {
        if (exportingPackId != null) return
        exportingPackId = pack.id
        scope.launch {
            try {
                val preparedPack = app.stickerPackRepository.preparePackForWhatsAppExport(pack.id)
                val (targets, hasGeneric) = withContext(Dispatchers.IO) {
                    WhatsAppStickerIntegration.detectInstalledTargets(context, preparedPack.id) to
                        WhatsAppStickerIntegration.hasGenericStickerHandler(context)
                }
                when (val route = WhatsAppStickerIntegration.resolveExportRoute(targets, hasGeneric)) {
                    WhatsAppExportRoute.NotInstalled -> {
                        whatsAppErrorMessage =
                            "WhatsApp não encontrado neste aparelho. Instale o WhatsApp ou WhatsApp Business para adicionar pacotes de figurinhas."
                    }
                    is WhatsAppExportRoute.DirectPackage -> {
                        launchPackToWhatsAppPackage(preparedPack, route.packageName)
                    }
                    is WhatsAppExportRoute.ChooseTarget -> {
                        pendingWhatsAppChoice = preparedPack to route.targets
                    }
                    WhatsAppExportRoute.SystemChooserFallback -> {
                        launchPackToWhatsAppPackage(preparedPack, null)
                    }
                }
            } catch (err: Throwable) {
                whatsAppErrorMessage = err.message ?: "Não foi possível preparar o pacote para o WhatsApp."
            } finally {
                exportingPackId = null
            }
        }
    }

    val activePack = remember(packs, activePackId) { packs.firstOrNull { it.id == activePackId } }

    if (activePack != null) {
        val packStickers = remember(allStickers, activePack.id) {
            allStickers.filter { it.packId == activePack.id }
        }
        val canExport = StickerValidation.canExportPackToWhatsApp(packStickers.size)
        val isAdded = activePack.id in whitelistedPackIds
        val isExportingThis = exportingPackId == activePack.id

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

            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { requestAddPackToWhatsApp(activePack) },
                    enabled = canExport && exportingPackId == null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        when {
                            isExportingThis -> "Preparando pacote..."
                            isAdded -> "Atualizar no WhatsApp"
                            else -> "Adicionar ao WhatsApp"
                        }
                    )
                }

                OutlinedButton(
                    onClick = {
                        mediaPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Adicionar mídia ao pacote")
                }
            }

            if (!canExport) {
                Text(
                    text = "O WhatsApp exige pelo menos 3 figurinhas neste pacote para adicionar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            } else if (isAdded) {
                Text(
                    text = "Pacote já adicionado ao WhatsApp. Toque em 'Atualizar no WhatsApp' se tiver editado as figurinhas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        val canExportPack = StickerValidation.canExportPackToWhatsApp(count)
                        val isPackAdded = pack.id in whitelistedPackIds
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { activePackId = pack.id },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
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
                                    if (!canExportPack) {
                                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                                            Text(
                                                text = "$count/3 mín",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    } else if (isPackAdded) {
                                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                            Text(
                                                text = "No WhatsApp",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                if (canExportPack) {
                                    Button(
                                        onClick = { requestAddPackToWhatsApp(pack) },
                                        enabled = exportingPackId == null,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            when {
                                                exportingPackId == pack.id -> "Preparando pacote..."
                                                isPackAdded -> "Atualizar no WhatsApp"
                                                else -> "Adicionar ao WhatsApp"
                                            }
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

    pendingWhatsAppChoice?.let { (pack, targets) ->
        AlertDialog(
            onDismissRequest = { pendingWhatsAppChoice = null },
            title = { Text("Escolher WhatsApp") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Selecione em qual aplicativo deseja adicionar o pacote \"${pack.name}\":",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    targets.forEach { target ->
                        Button(
                            onClick = {
                                pendingWhatsAppChoice = null
                                launchPackToWhatsAppPackage(pack, target.variant.packageName)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "${target.variant.displayName}${if (target.isPackAdded) " (já adicionado)" else ""}"
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingWhatsAppChoice = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    whatsAppErrorMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { whatsAppErrorMessage = null },
            title = { Text("Não foi possível adicionar ao WhatsApp") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { whatsAppErrorMessage = null }) {
                    Text("Entendi")
                }
            }
        )
    }
}
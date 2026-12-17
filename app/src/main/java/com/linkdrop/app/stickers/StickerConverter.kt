package com.linkdrop.app.stickers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.linkdrop.app.engine.YtDlpEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

class StickerConverter(
    private val context: Context,
    private val ytDlpEngine: YtDlpEngine,
    private val backgroundRemover: BackgroundRemover
) {
    private val workDir: File
        get() = File(context.cacheDir, "sticker_work").apply { if (!exists()) mkdirs() }

    suspend fun generatePreview(
        sourceUri: Uri,
        sourceType: StickerSourceType,
        config: StickerEditConfig,
        onProgress: (String) -> Unit = {}
    ): GeneratedStickerPreview = withContext(Dispatchers.IO) {
        val resolvedType = StickerSourceType.resolve(
            hint = sourceType,
            detectedMimeType = runCatching { context.contentResolver.getType(sourceUri) }.getOrNull(),
            uriString = sourceUri.toString()
        )
        workDir.listFiles()?.forEach { it.deleteRecursively() }
        val ts = System.currentTimeMillis()
        val outWebp = File(workDir, "preview_${ts}.webp")
        val outOpus = File(workDir, "preview_${ts}.opus")
        val needsSound = config.hasSound

        if (!config.isAnimated) {
            onProgress("Processando imagem...")
            val rawBitmap = loadStaticBitmap(sourceUri, resolvedType, config.startMs, maxDimensionPx = null)
            val segmented = if (config.removeBackground) {
                onProgress("Removendo fundo (IA)...")
                backgroundRemover.removeBackground(rawBitmap)
            } else {
                rawBitmap
            }
            val composed = composeStaticStickerBitmap(segmented, config)
            if (segmented !== rawBitmap) rawBitmap.recycle()
            if (composed !== segmented) segmented.recycle()

            onProgress("Compactando WebP...")
            val usedQ = compressStaticWebpUnderLimit(composed, outWebp)
            composed.recycle()

            val basePreview = GeneratedStickerPreview(
                filePath = outWebp.absolutePath,
                fileSizeBytes = outWebp.length(),
                isAnimated = false,
                usedFps = 1,
                usedQuality = usedQ
            )
            if (!needsSound) {
                basePreview
            } else {
                attachStickerSound(
                    basePreview = basePreview,
                    sourceUri = sourceUri,
                    resolvedType = resolvedType,
                    config = config,
                    existingVideoInputFile = null,
                    outOpusFile = outOpus,
                    onProgress = onProgress
                )
            }
        } else {
            ensureFfmpegReady(onProgress)
            onProgress("Preparando arquivo...")
            val inputFile = copyUriToTempFile(sourceUri, resolvedType.defaultTempExtension)
            try {
                val basePreview = encodeAnimatedWebpAdaptive(inputFile, outWebp, config, resolvedType, onProgress)
                if (!needsSound) {
                    basePreview
                } else {
                    attachStickerSound(
                        basePreview = basePreview,
                        sourceUri = sourceUri,
                        resolvedType = resolvedType,
                        config = config,
                        existingVideoInputFile = inputFile.takeIf { resolvedType == StickerSourceType.VIDEO },
                        outOpusFile = outOpus,
                        onProgress = onProgress
                    )
                }
            } finally {
                inputFile.delete()
            }
        }
    }

    suspend fun loadStaticPreviewBitmap(
        sourceUri: Uri,
        sourceType: StickerSourceType,
        frameTimeMs: Long = 0L,
        maxDimensionPx: Int = 1024
    ): Bitmap? = withContext(Dispatchers.IO) {
        val resolvedType = StickerSourceType.resolve(
            hint = sourceType,
            detectedMimeType = runCatching { context.contentResolver.getType(sourceUri) }.getOrNull(),
            uriString = sourceUri.toString()
        )
        runCatching {
            loadStaticBitmap(sourceUri, resolvedType, frameTimeMs, maxDimensionPx)
        }.getOrNull()
    }

    private fun loadStaticBitmap(
        uri: Uri,
        sourceType: StickerSourceType,
        frameTimeMs: Long,
        maxDimensionPx: Int? = null
    ): Bitmap {
        if (sourceType == StickerSourceType.VIDEO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val timeUs = frameTimeMs.coerceAtLeast(0L) * 1000L
                val frame = if (maxDimensionPx != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        maxDimensionPx,
                        maxDimensionPx
                    ) ?: retriever.getScaledFrameAtTime(
                        0L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        maxDimensionPx,
                        maxDimensionPx
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(0L)
                } ?: throw IllegalStateException("Não foi possível extrair frame do vídeo.")
                return ensureSoftwareArgb8888(frame)
            } finally {
                runCatching { retriever.release() }
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
                if (maxDimensionPx != null) {
                    val w = info.size.width
                    val h = info.size.height
                    val largest = max(w, h)
                    if (largest > maxDimensionPx && w > 0 && h > 0) {
                        val scale = maxDimensionPx.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }
            ensureSoftwareArgb8888(decoded)
        } else {
            val sampleSize = if (maxDimensionPx != null) {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimensionPx)
            } else {
                1
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
                inSampleSize = sampleSize
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: throw IllegalStateException("Não foi possível abrir a imagem.")
            ensureSoftwareArgb8888(decoded)
        }
    }

    private fun ensureSoftwareArgb8888(bitmap: Bitmap): Bitmap {
        val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        if (!isHardware && bitmap.config == Bitmap.Config.ARGB_8888 && bitmap.isMutable) {
            return bitmap
        }
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, true)
            ?: throw IllegalStateException("Não foi possível converter bitmap para ARGB_8888.")
        bitmap.recycle()
        return copy
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        if (width <= 0 || height <= 0 || maxDim <= 0) return 1
        var sample = 1
        var largest = max(width, height)
        while (largest / 2 >= maxDim) {
            sample *= 2
            largest /= 2
        }
        return sample
    }

    private fun composeStaticStickerBitmap(src: Bitmap, config: StickerEditConfig): Bitmap {
        val size = StickerValidation.STICKER_SIZE_PX
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        val srcW = src.width.toFloat().coerceAtLeast(1f)
        val srcH = src.height.toFloat().coerceAtLeast(1f)
        val scale = when (config.cropMode) {
            StickerCropMode.FILL_SQUARE -> max(size / srcW, size / srcH)
            StickerCropMode.FIT_TRANSPARENT -> min(size / srcW, size / srcH)
        }
        val drawW = srcW * scale
        val drawH = srcH * scale
        val left = (size - drawW) / 2f
        val top = (size - drawH) / 2f
        val dstRect = RectF(left, top, left + drawW, top + drawH)

        canvas.save()
        when (config.shape) {
            StickerShape.SQUARE -> Unit
            StickerShape.ROUNDED -> {
                val path = Path().apply { addRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 64f, 64f, Path.Direction.CW) }
                canvas.clipPath(path)
            }
            StickerShape.CIRCLE -> {
                val path = Path().apply { addOval(RectF(8f, 8f, size - 8f, size - 8f), Path.Direction.CW) }
                canvas.clipPath(path)
            }
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, null, dstRect, paint)
        canvas.restore()

        if (config.captionText.isNotBlank() && config.captionPosition != StickerTextPosition.NONE) {
            drawCaptionOnCanvas(canvas, config)
        }
        return output
    }

    private fun compressStaticWebpUnderLimit(bitmap: Bitmap, outFile: File): Int {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val qualities = listOf(90, 78, 65, 52, 40, 28, 18)
        var chosenQ = qualities.last()
        for (q in qualities) {
            val baos = ByteArrayOutputStream()
            bitmap.compress(format, q, baos)
            val bytes = baos.toByteArray()
            chosenQ = q
            if (bytes.size <= StickerValidation.MAX_STATIC_BYTES || q == qualities.last()) {
                outFile.writeBytes(bytes)
                break
            }
        }
        return chosenQ
    }

    private suspend fun ensureFfmpegReady(onProgress: (String) -> Unit) {
        onProgress("Inicializando FFmpeg...")
        val ready = withTimeoutOrNull(30_000L) {
            ytDlpEngine.ensureInitialized()
            true
        }
        if (ready != true) {
            throw IllegalStateException("Tempo limite excedido ao inicializar FFmpeg (30s).")
        }
    }

    private fun ffmpegBinFile(): File =
        File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")

    private fun ffmpegEnvOverrides(): Map<String, String> {
        val ffmpegLibDir = File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")
        val pythonLibDir = File(context.noBackupFilesDir, "youtubedl-android/packages/python/usr/lib")
        val aria2cLibDir = File(context.noBackupFilesDir, "youtubedl-android/packages/aria2c/usr/lib")
        return mapOf(
            "LD_LIBRARY_PATH" to "${ffmpegLibDir.absolutePath}:${pythonLibDir.absolutePath}:${aria2cLibDir.absolutePath}",
            "PATH" to "${System.getenv("PATH").orEmpty()}:${context.applicationInfo.nativeLibraryDir}",
            "TMPDIR" to context.cacheDir.absolutePath
        )
    }

    private suspend fun attachStickerSound(
        basePreview: GeneratedStickerPreview,
        sourceUri: Uri,
        resolvedType: StickerSourceType,
        config: StickerEditConfig,
        existingVideoInputFile: File?,
        outOpusFile: File,
        onProgress: (String) -> Unit
    ): GeneratedStickerPreview {
        ensureFfmpegReady(onProgress)
        val (soundBytes, soundDurationMs) = when (config.soundSource) {
            StickerSoundSource.NONE -> return basePreview
            StickerSoundSource.VIDEO -> {
                if (resolvedType != StickerSourceType.VIDEO) {
                    throw IllegalStateException("Som do vídeo só está disponível para arquivos de vídeo.")
                }
                val ownedTemp = if (existingVideoInputFile == null) {
                    onProgress("Preparando áudio do vídeo...")
                    copyUriToTempFile(sourceUri, resolvedType.defaultTempExtension)
                } else {
                    null
                }
                val videoFile = existingVideoInputFile ?: ownedTemp!!
                try {
                    encodeStickerSoundOpus(
                        inputFile = videoFile,
                        outOpusFile = outOpusFile,
                        startMs = config.startMs,
                        rawSpanMs = StickerValidation.clampedRawSpanMs(config),
                        speed = config.speed,
                        onProgress = onProgress
                    )
                } finally {
                    ownedTemp?.delete()
                }
            }
            StickerSoundSource.EXTERNAL_AUDIO -> {
                val extUri = config.externalAudioUri?.let(Uri::parse)
                    ?: throw IllegalStateException("Nenhum áudio externo selecionado.")
                onProgress("Preparando áudio externo...")
                val audioSrc = copyUriToTempFile(extUri, "aud")
                try {
                    val rawSpan = (config.externalAudioEndMs - config.externalAudioStartMs)
                        .coerceAtLeast(StickerValidation.MIN_DURATION_MS)
                    encodeStickerSoundOpus(
                        inputFile = audioSrc,
                        outOpusFile = outOpusFile,
                        startMs = config.externalAudioStartMs,
                        rawSpanMs = rawSpan,
                        speed = 1f,
                        onProgress = onProgress
                    )
                } finally {
                    audioSrc.delete()
                }
            }
        }
        return basePreview.copy(
            soundFilePath = outOpusFile.absolutePath,
            soundFileSizeBytes = soundBytes,
            soundDurationMs = soundDurationMs
        )
    }

    private suspend fun encodeStickerSoundOpus(
        inputFile: File,
        outOpusFile: File,
        startMs: Long,
        rawSpanMs: Long,
        speed: Float,
        onProgress: (String) -> Unit
    ): Pair<Long, Long> {
        val ffmpegBin = ffmpegBinFile()
        val envOverrides = ffmpegEnvOverrides()

        for (bitrate in StickerValidation.SOUND_BITRATE_LADDER_KBPS) {
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Conversão cancelada.")
            }
            if (outOpusFile.exists()) outOpusFile.delete()
            onProgress("Convertendo áudio (${bitrate} kbps)...")

            val cmd = StickerValidation.buildStickerSoundFfmpegCommand(
                ffmpegBinPath = ffmpegBin.absolutePath,
                inputPath = inputFile.absolutePath,
                outputPath = outOpusFile.absolutePath,
                startMs = startMs,
                rawSpanMs = rawSpanMs,
                speed = speed,
                bitrateKbps = bitrate
            )
            val (exitCode, logOutput) = runFfmpegProcess(
                cmd = cmd,
                envOverrides = envOverrides,
                timeoutMs = 30_000L
            )
            if (exitCode != 0 || !outOpusFile.exists() || outOpusFile.length() == 0L) {
                if (
                    logOutput.contains("does not contain any stream", ignoreCase = true) ||
                    logOutput.contains("matches no streams", ignoreCase = true)
                ) {
                    throw IllegalStateException("A mídia selecionada não possui faixa de áudio.")
                }
                throw IllegalStateException("FFmpeg falhou ao converter o áudio: $logOutput")
            }

            if (outOpusFile.length() <= StickerValidation.MAX_SOUND_BYTES) {
                val durationMs = StickerSoundValidator.validateOggOpusFile(outOpusFile)
                return outOpusFile.length() to durationMs
            }
        }
        throw IllegalStateException("O áudio excede o limite de 256 KB do WhatsApp. Tente um trecho menor.")
    }

    private suspend fun encodeAnimatedWebpAdaptive(
        inputFile: File,
        outFile: File,
        config: StickerEditConfig,
        sourceType: StickerSourceType,
        onProgress: (String) -> Unit
    ): GeneratedStickerPreview {
        val ffmpegBin = ffmpegBinFile()
        val envOverrides = ffmpegEnvOverrides()

        val hasShapeMask = config.shape != StickerShape.SQUARE
        val maskFile = if (hasShapeMask) createShapeMaskPng(config.shape) else null
        val hasCaption = config.captionText.isNotBlank() && config.captionPosition != StickerTextPosition.NONE
        val captionFile = if (hasCaption) createCaptionOverlayPng(config) else null

        val ladder = StickerValidation.buildAdaptiveQualityLadder(config.targetFps, config.qualityLevel)
        if (ladder.isEmpty()) {
            throw IllegalStateException("Configuração de qualidade inválida para figurinha animada.")
        }
        var lastResult: GeneratedStickerPreview? = null
        var attemptIdx: Int? = 0

        try {
            while (attemptIdx != null) {
                val idx = attemptIdx
                val (fps, quality) = ladder[idx]
                if (!currentCoroutineContext().isActive) {
                    throw CancellationException("Conversão cancelada.")
                }
                if (outFile.exists()) outFile.delete()
                onProgress("Convertendo (${fps}fps · q${quality})...")

                val cmd = StickerValidation.buildAnimatedFfmpegCommand(
                    ffmpegBinPath = ffmpegBin.absolutePath,
                    inputPath = inputFile.absolutePath,
                    outputPath = outFile.absolutePath,
                    sourceType = sourceType,
                    config = config,
                    fps = fps,
                    quality = quality,
                    maskPath = maskFile?.absolutePath,
                    captionPath = captionFile?.absolutePath
                )

                val (exitCode, logOutput) = runFfmpegProcess(
                    cmd = cmd,
                    envOverrides = envOverrides,
                    timeoutMs = 45_000L
                )
                if (exitCode != 0 || !outFile.exists() || outFile.length() == 0L) {
                    throw IllegalStateException("FFmpeg falhou ao gerar figurinha: $logOutput")
                }

                val sizeBytes = outFile.length()
                lastResult = GeneratedStickerPreview(
                    filePath = outFile.absolutePath,
                    fileSizeBytes = sizeBytes,
                    isAnimated = true,
                    usedFps = fps,
                    usedQuality = quality
                )
                if (sizeBytes <= StickerValidation.MAX_ANIMATED_BYTES) {
                    return lastResult
                }

                val nextIdx = StickerValidation.chooseNextLadderIndex(
                    currentIndex = idx,
                    ladder = ladder,
                    outputBytes = sizeBytes
                )
                if (nextIdx != null) {
                    val sizeKb = (sizeBytes + 1023L) / 1024L
                    onProgress("Otimizando tamanho (${sizeKb} KB > 500 KB)...")
                }
                attemptIdx = nextIdx
            }
            return lastResult ?: throw IllegalStateException("Falha ao gerar figurinha WebP.")
        } finally {
            maskFile?.delete()
            captionFile?.delete()
        }
    }

    private suspend fun runFfmpegProcess(
        cmd: List<String>,
        envOverrides: Map<String, String>,
        timeoutMs: Long = 45_000L
    ): Pair<Int, String> {
        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        pb.environment().putAll(envOverrides)
        val proc = pb.start()
        runCatching { proc.outputStream.close() }

        val recentLines = ArrayDeque<String>(40)
        val readerThread = thread(start = true, isDaemon = true, name = "ffmpeg-log-drain") {
            runCatching {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        synchronized(recentLines) {
                            if (recentLines.size >= 40) {
                                recentLines.removeFirst()
                            }
                            recentLines.addLast(line)
                        }
                    }
                }
            }
        }

        try {
            val startNs = System.nanoTime()
            while (true) {
                if (!currentCoroutineContext().isActive) {
                    throw CancellationException("Conversão cancelada.")
                }
                if (proc.waitFor(200L, TimeUnit.MILLISECONDS)) {
                    readerThread.join(1_000L)
                    val logTail = synchronized(recentLines) {
                        recentLines.joinToString("\n").takeLast(240)
                    }
                    return proc.exitValue() to logTail
                }
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                if (elapsedMs >= timeoutMs) {
                    throw IllegalStateException("Tempo limite excedido ao converter figurinha (${timeoutMs / 1000L}s).")
                }
            }
        } finally {
            if (proc.isAlive) {
                proc.destroyForcibly()
                runCatching { proc.waitFor(1_000L, TimeUnit.MILLISECONDS) }
            }
            runCatching { readerThread.join(500L) }
        }
    }

    private fun createShapeMaskPng(shape: StickerShape): File {
        val size = StickerValidation.STICKER_SIZE_PX
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.argb(0, 0, 0, 0))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        when (shape) {
            StickerShape.ROUNDED -> canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 64f, 64f, paint)
            StickerShape.CIRCLE -> canvas.drawOval(RectF(8f, 8f, size - 8f, size - 8f), paint)
            StickerShape.SQUARE -> canvas.drawRect(Rect(0, 0, size, size), paint)
        }
        val file = File(workDir, "mask_${System.currentTimeMillis()}.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    private fun createCaptionOverlayPng(config: StickerEditConfig): File {
        val size = StickerValidation.STICKER_SIZE_PX
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        drawCaptionOnCanvas(canvas, config)
        val file = File(workDir, "caption_${System.currentTimeMillis()}.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    private fun drawCaptionOnCanvas(canvas: Canvas, config: StickerEditConfig) {
        val size = StickerValidation.STICKER_SIZE_PX
        val maxWidth = size - 48
        val textColor = config.captionTextColorArgb.toInt()
        val strokeColor = if (textColor == Color.BLACK) Color.WHITE else Color.BLACK

        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val strokePaint = TextPaint(fillPaint).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = 11f
            strokeJoin = Paint.Join.ROUND
        }

        val strokeLayout = StaticLayout.Builder.obtain(
            config.captionText, 0, config.captionText.length, strokePaint, maxWidth
        ).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(3).build()

        val fillLayout = StaticLayout.Builder.obtain(
            config.captionText, 0, config.captionText.length, fillPaint, maxWidth
        ).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(3).build()

        val y = when (config.captionPosition) {
            StickerTextPosition.TOP -> 24f
            StickerTextPosition.BOTTOM -> (size - fillLayout.height - 26f).coerceAtLeast(16f)
            StickerTextPosition.NONE -> return
        }

        canvas.save()
        canvas.translate(24f, y)
        strokeLayout.draw(canvas)
        fillLayout.draw(canvas)
        canvas.restore()
    }

    private fun copyUriToTempFile(uri: Uri, fallbackExt: String): File {
        val out = File(workDir, "src_${System.currentTimeMillis()}.$fallbackExt")
        context.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Não foi possível ler o arquivo de origem.")
        return out
    }
}
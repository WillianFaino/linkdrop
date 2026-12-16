package com.linkdrop.app.stickers

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class BackgroundRemover {

    suspend fun removeBackground(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .build()
        val segmenter = SubjectSegmentation.getClient(options)
        val inputImage = InputImage.fromBitmap(source, 0)

        try {
            suspendCancellableCoroutine { cont ->
                segmenter.process(inputImage)
                    .addOnSuccessListener { result ->
                        val fg = result.foregroundBitmap
                        if (fg != null) {
                            cont.resume(fg)
                        } else {
                            cont.resumeWithException(
                                IllegalStateException("Não foi possível isolar o objeto principal na imagem.")
                            )
                        }
                    }
                    .addOnFailureListener { error ->
                        cont.resumeWithException(error)
                    }
            }
        } finally {
            runCatching { segmenter.close() }
        }
    }
}
package com.linkdrop.app.stickers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppStickerIntegrationTest {

    @Test
    fun `resolveExportRoute handles missing, generic, single, and dual WhatsApp targets`() {
        assertEquals(
            WhatsAppExportRoute.NotInstalled,
            WhatsAppStickerIntegration.resolveExportRoute(emptyList(), hasGenericHandler = false)
        )

        assertEquals(
            WhatsAppExportRoute.SystemChooserFallback,
            WhatsAppStickerIntegration.resolveExportRoute(emptyList(), hasGenericHandler = true)
        )

        assertEquals(
            WhatsAppExportRoute.DirectPackage("com.whatsapp", "WhatsApp"),
            WhatsAppStickerIntegration.resolveExportRoute(
                targets = listOf(InstalledWhatsAppTarget(WhatsAppAppVariant.CONSUMER, isPackAdded = false)),
                hasGenericHandler = false
            )
        )

        assertEquals(
            WhatsAppExportRoute.DirectPackage("com.whatsapp.w4b", "WhatsApp Business"),
            WhatsAppStickerIntegration.resolveExportRoute(
                targets = listOf(InstalledWhatsAppTarget(WhatsAppAppVariant.BUSINESS, isPackAdded = true)),
                hasGenericHandler = false
            )
        )

        val both = listOf(
            InstalledWhatsAppTarget(WhatsAppAppVariant.CONSUMER, isPackAdded = true),
            InstalledWhatsAppTarget(WhatsAppAppVariant.BUSINESS, isPackAdded = false)
        )
        assertEquals(
            WhatsAppExportRoute.ChooseTarget(both),
            WhatsAppStickerIntegration.resolveExportRoute(both, hasGenericHandler = true)
        )
    }

    @Test
    fun `parseAddResult prioritizes validation errors and interprets outcome flags`() {
        val resultOk = -1
        val resultCanceled = 0

        assertEquals(
            WhatsAppAddOutcome.ValidationError("invalid tray icon"),
            WhatsAppStickerIntegration.parseAddResult(
                resultCode = resultOk,
                resultOkCode = resultOk,
                validationError = "  invalid tray icon  ",
                addSuccessful = true,
                alreadyAdded = true,
                userCancelled = false
            )
        )

        assertEquals(
            WhatsAppAddOutcome.AlreadyAdded,
            WhatsAppStickerIntegration.parseAddResult(
                resultCode = resultCanceled,
                resultOkCode = resultOk,
                validationError = null,
                addSuccessful = false,
                alreadyAdded = true,
                userCancelled = false
            )
        )

        assertEquals(
            WhatsAppAddOutcome.Added,
            WhatsAppStickerIntegration.parseAddResult(
                resultCode = resultOk,
                resultOkCode = resultOk,
                validationError = null,
                addSuccessful = false,
                alreadyAdded = false,
                userCancelled = false
            )
        )

        assertEquals(
            WhatsAppAddOutcome.Added,
            WhatsAppStickerIntegration.parseAddResult(
                resultCode = resultCanceled,
                resultOkCode = resultOk,
                validationError = null,
                addSuccessful = true,
                alreadyAdded = false,
                userCancelled = false
            )
        )

        assertEquals(
            WhatsAppAddOutcome.Cancelled,
            WhatsAppStickerIntegration.parseAddResult(
                resultCode = resultCanceled,
                resultOkCode = resultOk,
                validationError = null,
                addSuccessful = false,
                alreadyAdded = false,
                userCancelled = true
            )
        )

        assertEquals(
            WhatsAppAddOutcome.NotAdded,
            WhatsAppStickerIntegration.parseAddResult(
                resultCode = resultCanceled,
                resultOkCode = resultOk,
                validationError = null,
                addSuccessful = false,
                alreadyAdded = false,
                userCancelled = false
            )
        )
    }

    @Test
    fun `StickerPackContentProvider exposes official WhatsApp cursor column names`() {
        val metadataCols = StickerPackContentProvider.METADATA_COLUMNS.toList()
        assertTrue(metadataCols.contains("whatsapp_will_not_cache_stickers"))
        assertFalse(metadataCols.contains("avoid_cache"))

        val stickerCols = StickerPackContentProvider.STICKER_COLUMNS.toList()
        assertEquals(
            listOf(
                "sticker_file_name",
                "sticker_emoji",
                "sticker_accessibility_text",
                "sticker_sound_file_name"
            ),
            stickerCols
        )
    }
}

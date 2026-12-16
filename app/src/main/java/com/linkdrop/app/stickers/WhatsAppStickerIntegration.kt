package com.linkdrop.app.stickers

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.linkdrop.app.BuildConfig

enum class WhatsAppAppVariant(val packageName: String, val displayName: String) {
    CONSUMER(WhatsAppStickerIntegration.CONSUMER_WHATSAPP_PACKAGE, "WhatsApp"),
    BUSINESS(WhatsAppStickerIntegration.BUSINESS_WHATSAPP_PACKAGE, "WhatsApp Business")
}

data class InstalledWhatsAppTarget(
    val variant: WhatsAppAppVariant,
    val isPackAdded: Boolean
)

sealed class WhatsAppExportRoute {
    data object NotInstalled : WhatsAppExportRoute()
    data class DirectPackage(val packageName: String, val displayName: String) : WhatsAppExportRoute()
    data class ChooseTarget(val targets: List<InstalledWhatsAppTarget>) : WhatsAppExportRoute()
    data object SystemChooserFallback : WhatsAppExportRoute()
}

sealed class WhatsAppAddOutcome {
    data object Added : WhatsAppAddOutcome()
    data object AlreadyAdded : WhatsAppAddOutcome()
    data object Cancelled : WhatsAppAddOutcome()
    data object NotAdded : WhatsAppAddOutcome()
    data class ValidationError(val reason: String) : WhatsAppAddOutcome()
}

object WhatsAppStickerIntegration {
    const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
    const val EXTRA_STICKER_PACK_ID = "sticker_pack_id"
    const val EXTRA_STICKER_PACK_AUTHORITY = "sticker_pack_authority"
    const val EXTRA_STICKER_PACK_NAME = "sticker_pack_name"
    const val EXTRA_VALIDATION_ERROR = "validation_error"
    const val EXTRA_ADD_SUCCESSFUL = "add_successful"
    const val EXTRA_ALREADY_ADDED = "already_added"

    const val CONSUMER_WHATSAPP_PACKAGE = "com.whatsapp"
    const val BUSINESS_WHATSAPP_PACKAGE = "com.whatsapp.w4b"
    const val WHITELIST_PROVIDER_SUFFIX = ".provider.sticker_whitelist_check"
    const val WHITELIST_QUERY_PATH = "is_whitelisted"
    const val WHITELIST_RESULT_COLUMN = "result"

    fun providerAuthority(applicationId: String = BuildConfig.APPLICATION_ID): String =
        "$applicationId.stickercontentprovider"

    fun resolveExportRoute(
        targets: List<InstalledWhatsAppTarget>,
        hasGenericHandler: Boolean
    ): WhatsAppExportRoute = when {
        targets.isEmpty() -> if (hasGenericHandler) {
            WhatsAppExportRoute.SystemChooserFallback
        } else {
            WhatsAppExportRoute.NotInstalled
        }
        targets.size == 1 -> WhatsAppExportRoute.DirectPackage(
            packageName = targets[0].variant.packageName,
            displayName = targets[0].variant.displayName
        )
        else -> WhatsAppExportRoute.ChooseTarget(targets)
    }

    fun parseAddResult(
        resultCode: Int,
        resultOkCode: Int,
        validationError: String?,
        addSuccessful: Boolean,
        alreadyAdded: Boolean,
        userCancelled: Boolean
    ): WhatsAppAddOutcome = when {
        !validationError.isNullOrBlank() -> WhatsAppAddOutcome.ValidationError(validationError.trim())
        alreadyAdded -> WhatsAppAddOutcome.AlreadyAdded
        resultCode == resultOkCode || addSuccessful -> WhatsAppAddOutcome.Added
        userCancelled -> WhatsAppAddOutcome.Cancelled
        else -> WhatsAppAddOutcome.NotAdded
    }

    fun buildAddPackIntent(
        packId: String,
        packName: String,
        targetPackage: String? = null,
        authority: String = providerAuthority()
    ): Intent = Intent(ACTION_ENABLE_STICKER_PACK).apply {
        putExtra(EXTRA_STICKER_PACK_ID, packId)
        putExtra(EXTRA_STICKER_PACK_AUTHORITY, authority)
        putExtra(EXTRA_STICKER_PACK_NAME, packName)
        if (!targetPackage.isNullOrBlank()) {
            setPackage(targetPackage)
        }
    }

    @Suppress("DEPRECATION")
    fun isPackageInstalled(packageManager: PackageManager, packageName: String): Boolean {
        return try {
            packageManager.getApplicationInfo(packageName, 0).enabled
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    fun isPackWhitelistedInApp(
        context: Context,
        packId: String,
        whatsappPackage: String
    ): Boolean {
        val packageManager = context.packageManager
        if (!isPackageInstalled(packageManager, whatsappPackage)) return false

        val whatsappProviderAuthority = "$whatsappPackage$WHITELIST_PROVIDER_SUFFIX"
        return try {
            val providerInfo = packageManager.resolveContentProvider(
                whatsappProviderAuthority,
                PackageManager.GET_META_DATA
            ) ?: return false

            val queryUri = Uri.Builder()
                .scheme(ContentResolver.SCHEME_CONTENT)
                .authority(providerInfo.authority ?: whatsappProviderAuthority)
                .appendPath(WHITELIST_QUERY_PATH)
                .appendQueryParameter("authority", providerAuthority())
                .appendQueryParameter("identifier", packId)
                .build()

            context.contentResolver.query(queryUri, null, null, null, null)?.use { cursor ->
                val resultIdx = cursor.getColumnIndex(WHITELIST_RESULT_COLUMN)
                if (resultIdx >= 0 && cursor.moveToFirst()) {
                    cursor.getInt(resultIdx) == 1
                } else {
                    false
                }
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun detectInstalledTargets(context: Context, packId: String): List<InstalledWhatsAppTarget> {
        val packageManager = context.packageManager
        return WhatsAppAppVariant.entries.mapNotNull { variant ->
            if (!isPackageInstalled(packageManager, variant.packageName)) {
                null
            } else {
                InstalledWhatsAppTarget(
                    variant = variant,
                    isPackAdded = isPackWhitelistedInApp(context, packId, variant.packageName)
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    fun hasGenericStickerHandler(context: Context): Boolean = runCatching {
        context.packageManager.queryIntentActivities(Intent(ACTION_ENABLE_STICKER_PACK), 0).isNotEmpty()
    }.getOrDefault(false)

    fun isPackAddedInAnyWhatsApp(context: Context, packId: String): Boolean =
        detectInstalledTargets(context, packId).any { it.isPackAdded }

    fun parseActivityResult(resultCode: Int, data: Intent?): WhatsAppAddOutcome {
        val validationError = data?.getStringExtra(EXTRA_VALIDATION_ERROR)
        val addSuccessful = data?.getBooleanExtra(EXTRA_ADD_SUCCESSFUL, false) == true
        val alreadyAdded = data?.getBooleanExtra(EXTRA_ALREADY_ADDED, false) == true
        val userCancelled = data?.getBooleanExtra("user_cancelled", false) == true ||
            data?.getBooleanExtra("CancelReason.USER_CANCELLED", false) == true

        return parseAddResult(
            resultCode = resultCode,
            resultOkCode = Activity.RESULT_OK,
            validationError = validationError,
            addSuccessful = addSuccessful,
            alreadyAdded = alreadyAdded,
            userCancelled = userCancelled
        )
    }
}

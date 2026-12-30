package com.whatsticker.app.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.whatsticker.app.data.provider.StickerContentProvider
import com.whatsticker.app.domain.whatsapp.ACTION_ENABLE_STICKER_PACK
import com.whatsticker.app.domain.whatsapp.EXTRA_STICKER_PACK_AUTHORITY
import com.whatsticker.app.domain.whatsapp.EXTRA_STICKER_PACK_ID
import com.whatsticker.app.domain.whatsapp.EXTRA_STICKER_PACK_NAME
import com.whatsticker.app.domain.whatsapp.TargetProbe
import com.whatsticker.app.domain.whatsapp.WhatsAppTarget
import com.whatsticker.app.domain.whatsapp.WhatsAppTargetGateway

/**
 * [WhatsAppTargetGateway] adapter that probes the device: installation of each target package and
 * resolution of the official activity directed explicitly at that package.
 */
class ContextWhatsAppTargetGateway(private val context: Context) : WhatsAppTargetGateway {

    override fun probeTargets(): List<TargetProbe> = WhatsAppTarget.entries.map { target ->
        val installed = isPackageInstalled(context, target.packageName)
        val resolvedPackageName = resolveOfficialActivityPackage(context, target)
        TargetProbe(target, installed, resolvedPackageName != null, resolvedPackageName)
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES)
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * RF-13: the official action, directed explicitly at [target]'s package, must resolve an
     * activity whose package is the target itself.
     */
    private fun resolveOfficialActivityPackage(context: Context, target: WhatsAppTarget): String? {
        val intent = Intent(ACTION_ENABLE_STICKER_PACK).setPackage(target.packageName)
        val resolveInfo = try {
            context.packageManager.resolveActivity(intent, 0)
        } catch (_: Exception) {
            null
        }
        val activityInfo = resolveInfo?.activityInfo
        return if (activityInfo != null && activityInfo.packageName == target.packageName) {
            activityInfo.packageName
        } else {
            null
        }
    }
}

/**
 * Creates the explicit launch intents for a target and a pack. It never opens an activity nor
 * shows a message.
 */
object WhatsAppStickerUtil {

    /**
     * Creates the explicit intent that asks the target app to add the pack: official action,
     * directed exclusively at [target]'s package, with the pack id, authority and name extras.
     */
    fun createLaunchIntent(target: WhatsAppTarget, packId: String, packName: String): Intent {
        return Intent(ACTION_ENABLE_STICKER_PACK).apply {
            setPackage(target.packageName)
            putExtra(EXTRA_STICKER_PACK_ID, packId)
            putExtra(EXTRA_STICKER_PACK_AUTHORITY, StickerContentProvider.AUTHORITY)
            putExtra(EXTRA_STICKER_PACK_NAME, packName)
        }
    }
}

package no.oslo.sofiesgate5.core.assets

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class ResolvedAsset(
    val requestedName: String,
    val resolvedName: String,
    val drawableResId: Int,
    val customFilePath: String? = null
) {
    val hasRealAsset: Boolean get() = drawableResId != 0 || !customFilePath.isNullOrBlank()
}

class AssetResolver(private val context: Context) {

    private val portraitCharacters = setOf("harry", "ivana", "philip", "waaler")
    private val validSilhouettes = setOf("npc_female", "npc_official", "npc_male", "npc_unknown")
    private val imageExtensions = listOf("webp", "png", "jpg", "jpeg")

    private val customAssetsRoot = File(context.filesDir, "custom_assets").apply { mkdirs() }
    private val customBgDir = File(customAssetsRoot, "backgrounds").apply { mkdirs() }
    private val customSpriteDir = File(customAssetsRoot, "sprites").apply { mkdirs() }

    private val bitmapCache = ConcurrentHashMap<String, ImageBitmap>()

    fun clearBitmapCache() {
        bitmapCache.clear()
    }

    fun loadCustomImageBitmap(filePath: String, maxDimPx: Int = 1440): ImageBitmap? {
        bitmapCache[filePath]?.let { return it }
        val file = File(filePath)
        if (!file.exists()) return null
        val decoded = runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, boundsOpts)
            val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
            var sample = 1
            while (maxSide / sample > maxDimPx) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(filePath, decodeOpts)?.asImageBitmap()
        }.getOrNull()
        if (decoded != null) {
            if (bitmapCache.size > 24) bitmapCache.clear()
            bitmapCache[filePath] = decoded
        }
        return decoded
    }

    private fun sanitizeName(rawName: String?): String {
        if (rawName.isNullOrBlank()) return ""
        return rawName.trim().lowercase().replace(Regex("[^a-z0-9_]"), "")
    }

    private fun findCustomFile(dir: File, cleanName: String): File? {
        if (cleanName.isEmpty()) return null
        for (ext in imageExtensions) {
            val candidate = File(dir, "$cleanName.$ext")
            if (candidate.exists() && candidate.length() > 0L) return candidate
        }
        return null
    }

    @SuppressLint("DiscouragedApi")
    private fun findDrawableId(cleanName: String): Int {
        if (cleanName.isEmpty()) return 0
        return context.resources.getIdentifier(cleanName, "drawable", context.packageName)
    }

    fun resolveBackground(dayBg: String, nightBg: String?, isNight: Boolean): ResolvedAsset {
        val preferredRaw = if (isNight && !nightBg.isNullOrBlank()) nightBg else dayBg
        val preferred = sanitizeName(preferredRaw)
        val dayClean = sanitizeName(dayBg)

        // 1. Check custom uploaded backgrounds first
        findCustomFile(customBgDir, preferred)?.let { file ->
            return ResolvedAsset(preferred, preferred, 0, file.absolutePath)
        }
        // 2. Check compiled drawable-nodpi
        val preferredId = findDrawableId(preferred)
        if (preferredId != 0) {
            return ResolvedAsset(preferred, preferred, preferredId, null)
        }
        // 3. Fallback to day version (custom then compiled)
        if (dayClean != preferred) {
            findCustomFile(customBgDir, dayClean)?.let { file ->
                return ResolvedAsset(preferred, dayClean, 0, file.absolutePath)
            }
            val dayId = findDrawableId(dayClean)
            if (dayId != 0) {
                return ResolvedAsset(preferred, dayClean, dayId, null)
            }
        }
        // 4. Fallback to bg_oslo_street
        findCustomFile(customBgDir, FALLBACK_BG)?.let { file ->
            return ResolvedAsset(preferred, FALLBACK_BG, 0, file.absolutePath)
        }
        val fallbackId = findDrawableId(FALLBACK_BG)
        return ResolvedAsset(
            requestedName = preferred.ifBlank { FALLBACK_BG },
            resolvedName = if (fallbackId != 0) FALLBACK_BG else preferred,
            drawableResId = fallbackId,
            customFilePath = null
        )
    }

    fun resolveCharacterSprite(
        speakerId: String,
        emotion: String? = "normal",
        npcSilhouette: String? = null
    ): ResolvedAsset {
        val id = sanitizeName(speakerId)
        val emo = sanitizeName(emotion).ifBlank { "normal" }

        if (id == "ellen") {
            return resolveDirectSpriteOrSilhouette("npc_female")
        }
        if (id in validSilhouettes) {
            return resolveDirectSpriteOrSilhouette(id)
        }

        // Check if user uploaded a direct custom sprite matching speakerId_emotion or speakerId
        val targetName = "${id}_$emo"
        val normalName = "${id}_normal"

        if (id in portraitCharacters) {
            findCustomFile(customSpriteDir, targetName)?.let { file ->
                return ResolvedAsset(targetName, targetName, 0, file.absolutePath)
            }
            val targetId = findDrawableId(targetName)
            if (targetId != 0) {
                return ResolvedAsset(targetName, targetName, targetId, null)
            }
            findCustomFile(customSpriteDir, normalName)?.let { file ->
                return ResolvedAsset(targetName, normalName, 0, file.absolutePath)
            }
            val normalId = findDrawableId(normalName)
            if (normalId != 0) {
                return ResolvedAsset(targetName, normalName, normalId, null)
            }
            // For Waaler or other portraits without uploaded PNG yet -> clean procedural placeholder
            return ResolvedAsset(
                requestedName = if (id == "waaler") "waaler_normal" else targetName,
                resolvedName = if (id == "waaler") "waaler_normal" else targetName,
                drawableResId = 0,
                customFilePath = null
            )
        }

        // Custom NPC sprite uploaded by user (e.g. "custom_witness_normal.png" or "custom_witness.png")
        findCustomFile(customSpriteDir, targetName)?.let { file ->
            return ResolvedAsset(targetName, targetName, 0, file.absolutePath)
        }
        findCustomFile(customSpriteDir, id)?.let { file ->
            return ResolvedAsset(id, id, 0, file.absolutePath)
        }

        val silhouette = sanitizeName(npcSilhouette).takeIf { it in validSilhouettes } ?: FALLBACK_NPC
        return resolveDirectSpriteOrSilhouette(silhouette)
    }

    fun resolveEyesClosedOverlay(baseSpriteName: String): Int =
        findDrawableId("${sanitizeName(baseSpriteName)}_eyes_closed")

    private fun resolveDirectSpriteOrSilhouette(silhouetteName: String): ResolvedAsset {
        findCustomFile(customSpriteDir, silhouetteName)?.let { file ->
            return ResolvedAsset(silhouetteName, silhouetteName, 0, file.absolutePath)
        }
        val id = findDrawableId(silhouetteName)
        if (id != 0) {
            return ResolvedAsset(silhouetteName, silhouetteName, id, null)
        }
        val fallbackId = findDrawableId(FALLBACK_NPC)
        return ResolvedAsset(
            requestedName = silhouetteName,
            resolvedName = if (fallbackId != 0) FALLBACK_NPC else silhouetteName,
            drawableResId = fallbackId,
            customFilePath = null
        )
    }

    companion object {
        const val FALLBACK_BG = "bg_oslo_street"
        const val FALLBACK_NPC = "npc_unknown"
    }
}

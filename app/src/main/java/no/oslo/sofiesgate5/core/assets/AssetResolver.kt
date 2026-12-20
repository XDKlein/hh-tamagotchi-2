package no.oslo.sofiesgate5.core.assets

import android.annotation.SuppressLint
import android.content.Context

data class ResolvedAsset(
    val requestedName: String,
    val resolvedName: String,
    val drawableResId: Int
) {
    val hasRealAsset: Boolean get() = drawableResId != 0
}

class AssetResolver(private val context: Context) {

    private val knownPortraitCharacters = setOf("harry", "ivana", "philip", "waaler", "anders")
    private val validSilhouettes = setOf("npc_female", "npc_official", "npc_male", "npc_unknown")

    private fun sanitizeName(rawName: String?): String {
        if (rawName.isNullOrBlank()) return ""
        return rawName.trim().lowercase().replace(Regex("[^a-z0-9_]"), "")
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

        val preferredId = findDrawableId(preferred)
        if (preferredId != 0) {
            return ResolvedAsset(preferred, preferred, preferredId)
        }
        if (dayClean != preferred) {
            val dayId = findDrawableId(dayClean)
            if (dayId != 0) {
                return ResolvedAsset(preferred, dayClean, dayId)
            }
        }
        val fallbackId = findDrawableId(FALLBACK_BG)
        return ResolvedAsset(
            requestedName = preferred.ifBlank { FALLBACK_BG },
            resolvedName = if (fallbackId != 0) FALLBACK_BG else preferred,
            drawableResId = fallbackId
        )
    }

    fun resolveCharacterSprite(
        speakerId: String,
        emotion: String? = "normal",
        npcSilhouette: String? = null
    ): ResolvedAsset {
        val id = sanitizeName(speakerId)
        val emo = sanitizeName(emotion).ifBlank { "normal" }

        if (id in validSilhouettes) {
            return resolveDirectSilhouette(id)
        }
        if (id == "ellen") {
            return resolveDirectSilhouette("npc_female")
        }

        // Universal lookup: ANY character (including new DLC characters) can have <id>_<emotion>.png or <id>_normal.png!
        val targetName = "${id}_$emo"
        val targetId = findDrawableId(targetName)
        if (targetId != 0) {
            return ResolvedAsset(targetName, targetName, targetId)
        }
        val normalName = "${id}_normal"
        val normalId = findDrawableId(normalName)
        if (normalId != 0) {
            return ResolvedAsset(targetName, normalName, normalId)
        }

        // Direct single-file sprite name (e.g. anders.png)
        val directId = findDrawableId(id)
        if (directId != 0) {
            return ResolvedAsset(id, id, directId)
        }

        // If it's a named portrait character without uploaded PNG yet -> procedural portrait placeholder
        if (id in knownPortraitCharacters || npcSilhouette.isNullOrBlank()) {
            val placeholderName = if (id == "waaler") "waaler_normal" else targetName
            return ResolvedAsset(
                requestedName = placeholderName,
                resolvedName = placeholderName,
                drawableResId = 0
            )
        }

        val silhouette = sanitizeName(npcSilhouette).takeIf { it in validSilhouettes } ?: FALLBACK_NPC
        return resolveDirectSilhouette(silhouette)
    }

    fun resolveEyesClosedOverlay(baseSpriteName: String): Int =
        findDrawableId("${sanitizeName(baseSpriteName)}_eyes_closed")

    private fun resolveDirectSilhouette(silhouetteName: String): ResolvedAsset {
        val id = findDrawableId(silhouetteName)
        if (id != 0) {
            return ResolvedAsset(silhouetteName, silhouetteName, id)
        }
        val fallbackId = findDrawableId(FALLBACK_NPC)
        return ResolvedAsset(
            requestedName = silhouetteName,
            resolvedName = if (fallbackId != 0) FALLBACK_NPC else silhouetteName,
            drawableResId = fallbackId
        )
    }

    companion object {
        const val FALLBACK_BG = "bg_oslo_street"
        const val FALLBACK_NPC = "npc_unknown"
    }
}

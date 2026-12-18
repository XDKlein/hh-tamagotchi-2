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

    private val portraitCharacters = setOf("harry", "ivana", "philip")
    private val validSilhouettes = setOf("npc_female", "npc_official", "npc_male", "npc_unknown")

    @SuppressLint("DiscouragedApi")
    private fun findDrawableId(rawName: String?): Int {
        if (rawName.isNullOrBlank()) return 0
        val clean = rawName.trim().lowercase().replace(Regex("[^a-z0-9_]"), "")
        if (clean.isEmpty()) return 0
        return context.resources.getIdentifier(clean, "drawable", context.packageName)
    }

    fun resolveBackground(dayBg: String, nightBg: String?, isNight: Boolean): ResolvedAsset {
        val preferred = if (isNight && !nightBg.isNullOrBlank()) nightBg else dayBg
        val preferredId = findDrawableId(preferred)
        if (preferredId != 0) {
            return ResolvedAsset(preferred, preferred, preferredId)
        }
        val dayId = findDrawableId(dayBg)
        if (dayId != 0) {
            return ResolvedAsset(preferred, dayBg, dayId)
        }
        val fallbackId = findDrawableId(FALLBACK_BG)
        return ResolvedAsset(
            requestedName = preferred,
            resolvedName = if (fallbackId != 0) FALLBACK_BG else preferred,
            drawableResId = fallbackId
        )
    }

    fun resolveCharacterSprite(
        speakerId: String,
        emotion: String? = "normal",
        npcSilhouette: String? = null
    ): ResolvedAsset {
        val id = speakerId.trim().lowercase()
        val emo = (emotion ?: "normal").trim().lowercase().ifBlank { "normal" }

        if (id == "ellen") {
            return resolveDirectSilhouette("npc_female")
        }
        if (id in validSilhouettes) {
            return resolveDirectSilhouette(id)
        }
        if (id in portraitCharacters) {
            val targetName = "${id}_$emo"
            val targetId = findDrawableId(targetName)
            if (targetId != 0) {
                return ResolvedAsset(targetName, targetName, targetId)
            }
            val normalName = "${id}_normal"
            val normalId = findDrawableId(normalName)
            return ResolvedAsset(
                requestedName = targetName,
                resolvedName = if (normalId != 0) normalName else targetName,
                drawableResId = normalId
            )
        }

        val silhouette = npcSilhouette?.trim()?.lowercase()?.takeIf { it in validSilhouettes } ?: FALLBACK_NPC
        return resolveDirectSilhouette(silhouette)
    }

    fun resolveEyesClosedOverlay(baseSpriteName: String): Int =
        findDrawableId("${baseSpriteName}_eyes_closed")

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

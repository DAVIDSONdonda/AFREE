package com.afreeauto.bot

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AfreeAccessibilityService : AccessibilityService() {

    companion object {
        const val TARGET_PACKAGE = "com.arround.afree"
        private const val PREFS_NAME = "afree_auto_prefs"
        private const val KEY_LIKED = "known_glyphs_liked"
        private const val KEY_NOT_LIKED = "known_glyphs_not_liked"

        @Volatile
        var instance: AfreeAccessibilityService? = null
    }

    private val handler = Handler(Looper.getMainLooper())
    @Volatile
    var isRunning = false
        private set

    private var clickedCount = 0
    private var skippedCount = 0
    private var scrolledCount = 0
    private var errorCount = 0
    private var loopIndex = 0

    // Ratios basés sur afree.py (1080x1920+) pour s'adapter à toute résolution
    private val likeLeftRatio = 912f / 1080f
    private val likeTopRatio = 966f / 1920f
    private val likeRightRatio = 1044f / 1080f
    private val likeBottomRatio = 1159f / 1920f

    private fun prefs() = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLikedGlyphs(): Set<String> = prefs().getStringSet(KEY_LIKED, emptySet())?.toSet() ?: emptySet()
    fun getNotLikedGlyphs(): Set<String> = prefs().getStringSet(KEY_NOT_LIKED, emptySet())?.toSet() ?: emptySet()

    private fun saveGlyph(key: String, glyph: String) {
        val current = prefs().getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        current.add(glyph)
        prefs().edit().putStringSet(key, current).apply()
        AfreeBotModule.sendGlyphs(getLikedGlyphs(), getNotLikedGlyphs())
    }

    fun resetGlyphs() {
        prefs().edit().remove(KEY_LIKED).remove(KEY_NOT_LIKED).apply()
        AfreeBotModule.sendGlyphs(emptySet(), emptySet())
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AfreeBotModule.sendLog("✅ Service d'accessibilité connecté.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Lecture active effectuée par la boucle contrôlée
    }

    override fun onInterrupt() {
        stopBotLoop()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopBotLoop()
        instance = null
    }

    private fun getScreenMetrics(): DisplayMetrics {
        return resources.displayMetrics
    }

    private fun getLikeCenter(): Pair<Float, Float> {
        val dm = getScreenMetrics()
        val cx = ((likeLeftRatio + likeRightRatio) / 2f) * dm.widthPixels
        val cy = ((likeTopRatio + likeBottomRatio) / 2f) * dm.heightPixels
        return Pair(cx, cy)
    }

    private fun findLikeGlyph(): String? {
        val root = rootInActiveWindow ?: return null
        val dm = getScreenMetrics()
        val targetRect = Rect(
            (likeLeftRatio * dm.widthPixels).toInt(),
            (likeTopRatio * dm.heightPixels).toInt(),
            (likeRightRatio * dm.widthPixels).toInt(),
            (likeBottomRatio * dm.heightPixels).toInt()
        )
        val tol = (dm.widthPixels * 0.04f).toInt().coerceAtLeast(25)

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isClickable) {
                val desc = node.contentDescription?.toString()?.trim() ?: ""
                if (desc.isNotEmpty()) {
                    val b = Rect()
                    node.getBoundsInScreen(b)
                    if (
                        kotlin.math.abs(b.left - targetRect.left) <= tol &&
                        kotlin.math.abs(b.right - targetRect.right) <= tol &&
                        kotlin.math.abs(b.top - targetRect.top) <= (tol * 2) &&
                        kotlin.math.abs(b.bottom - targetRect.bottom) <= (tol * 2)
                    ) {
                        return desc.first().toString()
                    }
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    fun calibrateCurrentGlyph(type: String): String {
        val glyph = findLikeGlyph()
            ?: return "Bouton Like introuvable (ouvrirez com.arround.afree sur une vidéo)."
        val code = "U+%04X".format(glyph[0].code)
        return if (type == "liked") {
            saveGlyph(KEY_LIKED, glyph)
            "✅ Glyphe LIKÉ mémorisé : '$glyph' ($code)"
        } else {
            saveGlyph(KEY_NOT_LIKED, glyph)
            "✅ Glyphe NON LIKÉ mémorisé : '$glyph' ($code)"
        }
    }

    private fun ensureAppForeground() {
        val root = rootInActiveWindow
        if (root?.packageName?.toString() != TARGET_PACKAGE) {
            val launchIntent: Intent? = packageManager.getLaunchIntentForPackage(TARGET_PACKAGE)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launchIntent)
                AfreeBotModule.sendLog("🚀 Lancement de $TARGET_PACKAGE")
            }
        }
    }

    private fun performClick(x: Float, y: Float, onDone: (() -> Unit)? = null) {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 50))
            .build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onDone?.invoke()
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                onDone?.invoke()
            }
        }, handler)
    }

    private fun performSwipe(onDone: (() -> Unit)? = null) {
        val dm = getScreenMetrics()
        val x = dm.widthPixels * 0.5f
        val startY = dm.heightPixels * 0.80f
        val endY = dm.heightPixels * 0.25f
        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 120))
            .build()
        scrolledCount++
        AfreeBotModule.sendStats(clickedCount, skippedCount, scrolledCount, errorCount)
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onDone?.invoke()
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                onDone?.invoke()
            }
        }, handler)
    }

    fun startBotLoop() {
        if (isRunning) return
        isRunning = true
        ensureAppForeground()
        handler.postDelayed({ runIteration() }, 1800)
    }

    fun stopBotLoop() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
    }

    private fun runIteration() {
        if (!isRunning) return
        loopIndex++

        val root = rootInActiveWindow
        if (root?.packageName?.toString() != TARGET_PACKAGE) {
            AfreeBotModule.sendLog("[$loopIndex] $TARGET_PACKAGE non actif → relance")
            errorCount++
            AfreeBotModule.sendStats(clickedCount, skippedCount, scrolledCount, errorCount)
            ensureAppForeground()
            handler.postDelayed({ runIteration() }, 2000)
            return
        }

        val glyph = findLikeGlyph()
        val liked = getLikedGlyphs()
        val notLiked = getNotLikedGlyphs()

        if (glyph != null && liked.contains(glyph)) {
            skippedCount++
            AfreeBotModule.sendLog("⏭️ [$loopIndex] Déjà liké (U+%04X) → swipe".format(glyph[0].code))
            AfreeBotModule.sendStats(clickedCount, skippedCount, scrolledCount, errorCount)
            performSwipe {
                handler.postDelayed({ runIteration() }, 450)
            }
        } else if (glyph != null && notLiked.contains(glyph)) {
            val (cx, cy) = getLikeCenter()
            clickedCount++
            AfreeBotModule.sendLog("❤️ [$loopIndex] Non liké (U+%04X) → clic Like".format(glyph[0].code))
            AfreeBotModule.sendStats(clickedCount, skippedCount, scrolledCount, errorCount)
            performClick(cx, cy) {
                handler.postDelayed({
                    performSwipe {
                        handler.postDelayed({ runIteration() }, 450)
                    }
                }, 350)
            }
        } else {
            errorCount++
            val gLabel = glyph?.let { "U+%04X".format(it[0].code) } ?: "None"
            AfreeBotModule.sendLog("❓ [$loopIndex] Glyphe inconnu ($gLabel) → swipe")
            AfreeBotModule.sendStats(clickedCount, skippedCount, scrolledCount, errorCount)
            performSwipe {
                handler.postDelayed({ runIteration() }, 600)
            }
        }
    }
}

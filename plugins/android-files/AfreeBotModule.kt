package com.afreeauto.bot

import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.modules.core.DeviceEventManagerModule

class AfreeBotModule(private val reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext) {

    init {
        eventEmitter = { name, params ->
            if (reactContext.hasActiveReactInstance()) {
                reactContext
                    .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
                    .emit(name, params)
            }
        }
    }

    companion object {
        private var eventEmitter: ((String, Any?) -> Unit)? = null

        fun sendLog(message: String) {
            val map = Arguments.createMap().apply { putString("message", message) }
            eventEmitter?.invoke("onAfreeLog", map)
        }

        fun sendStats(clicked: Int, skipped: Int, scrolled: Int, errors: Int) {
            val map = Arguments.createMap().apply {
                putInt("clicked", clicked)
                putInt("skipped", skipped)
                putInt("scrolled", scrolled)
                putInt("errors", errors)
            }
            eventEmitter?.invoke("onAfreeStats", map)
        }

        fun sendGlyphs(liked: Set<String>, notLiked: Set<String>) {
            val likedArr = Arguments.createArray().apply { liked.forEach { pushString(it) } }
            val notLikedArr = Arguments.createArray().apply { notLiked.forEach { pushString(it) } }
            val map = Arguments.createMap().apply {
                putArray("liked", likedArr)
                putArray("notLiked", notLikedArr)
            }
            eventEmitter?.invoke("onAfreeGlyphs", map)
        }
    }

    override fun getName(): String = "AfreeBotModule"

    @ReactMethod
    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        reactContext.startActivity(intent)
    }

    @ReactMethod
    fun isAccessibilityServiceEnabled(promise: Promise) {
        val expected = "${reactContext.packageName}/${AfreeAccessibilityService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(
            reactContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) {
                promise.resolve(true)
                return
            }
        }
        promise.resolve(AfreeAccessibilityService.instance != null)
    }

    @ReactMethod
    fun isBotRunning(promise: Promise) {
        promise.resolve(AfreeAccessibilityService.instance?.isRunning ?: false)
    }

    @ReactMethod
    fun startBot(promise: Promise) {
        val service = AfreeAccessibilityService.instance
        if (service == null) {
            promise.reject("SERVICE_DISABLED", "Activez d'abord le service d'accessibilité.")
            return
        }
        service.startBotLoop()
        promise.resolve(true)
    }

    @ReactMethod
    fun stopBot(promise: Promise) {
        AfreeAccessibilityService.instance?.stopBotLoop()
        promise.resolve(true)
    }

    @ReactMethod
    fun calibrateCurrentGlyph(type: String, promise: Promise) {
        val service = AfreeAccessibilityService.instance
        if (service == null) {
            promise.reject("SERVICE_DISABLED", "Service d'accessibilité inactif.")
            return
        }
        val msg = service.calibrateCurrentGlyph(type)
        promise.resolve(msg)
    }

    @ReactMethod
    fun getKnownGlyphs(promise: Promise) {
        val service = AfreeAccessibilityService.instance
        val liked = service?.getLikedGlyphs() ?: emptySet()
        val notLiked = service?.getNotLikedGlyphs() ?: emptySet()
        val map = Arguments.createMap().apply {
            putArray("liked", Arguments.createArray().apply { liked.forEach { pushString(it) } })
            putArray("notLiked", Arguments.createArray().apply { notLiked.forEach { pushString(it) } })
        }
        promise.resolve(map)
    }

    @ReactMethod
    fun resetGlyphs(promise: Promise) {
        AfreeAccessibilityService.instance?.resetGlyphs()
        promise.resolve(true)
    }

    @ReactMethod
    fun addListener(eventName: String) {}

    @ReactMethod
    fun removeListeners(count: Int) {}
}

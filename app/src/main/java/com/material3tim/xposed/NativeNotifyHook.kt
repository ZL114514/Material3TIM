package com.material3tim.xposed

import android.app.Notification
import android.app.NotificationManager
import android.util.Log

/**
 * 模块刚成功发出聊天通知后的 20 秒内，抑制 TIM 原生聊天 channel（避免同一条消息两条通知）。
 * 模块通知失败/未初始化时 [TimBridge.shouldSuppressNativeChatNotify] 返回 false，保留原生兜底。
 */
internal object NativeNotifyHook {

    private const val TAG = "Material3Tim"
    private val SUPPRESS_CHANNELS = setOf("CHANNEL_ID_SHOW_BADGE", "CHANNEL_ID_HIDE_BADGE")
    private val loggedChannels = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun install(module: MainModule, classLoader: ClassLoader) {
        val clazz = runCatching {
            Class.forName("android.app.NotificationManager", false, classLoader)
        }.getOrNull() ?: return
        val methods = clazz.declaredMethods.filter { method ->
            method.name == "notify" &&
                method.parameterTypes.lastOrNull() == Notification::class.java
        }
        if (methods.isEmpty()) return
        var hooked = 0
        methods.forEach { method ->
            runCatching {
                module.hook(method).intercept { chain ->
                    val notification = chain.args.lastOrNull() as? Notification
                    val channel = notification?.channelId
                    if (notification != null && channel != null && channel in SUPPRESS_CHANNELS) {
                        runCatching { TimBridge.onNativeChatNotification(notification) }
                    }
                    val suppress = channel != null &&
                        channel in SUPPRESS_CHANNELS &&
                        TimBridge.shouldSuppressNativeChatNotify()
                    if (suppress) {
                        if (loggedChannels.add(channel)) {
                            Log.i(TAG, "notify: suppress native chat channel=$channel")
                        }
                        null
                    } else {
                        chain.proceed()
                    }
                }
                hooked++
            }.onFailure {
                Log.w(TAG, "notify: hook native ${method.name}/${method.parameterCount} failed: ${it.message}")
            }
        }
        Log.i(TAG, "notify: native chat suppression hooked=$hooked")
    }
}

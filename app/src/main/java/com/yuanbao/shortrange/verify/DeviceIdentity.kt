package com.yuanbao.shortrange.verify

import android.content.Context
import android.provider.Settings
import java.security.MessageDigest

/** 设备指纹：诊断页展示给用户，配置期由系统侧写进 unlock.deviceHash。空则跳过绑定（ADR-0013）。 */
object DeviceIdentity {
    fun hash(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
        }.getOrDefault("")
        val raw = "$androidId|${context.packageName}|short-range-v1"
        return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02X".format(it) }.take(32)
    }
}

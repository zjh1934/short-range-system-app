package com.yuanbao.shortrange.tts

import android.content.Context
import android.os.SystemClock
import android.speech.tts.TextToSpeech

/** 系统 TTS：引擎异步初始化，缓存 pendingUtterance，QUEUE_FLUSH 打断旧队列，utteranceId 跟踪播完。 */
class SystemSpeaker(context: Context) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    @Volatile private var ready = false
    private var pending: Pair<String, String>? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            pending?.let { speakNow(it.first, it.second) }
            pending = null
        }
    }

    fun speak(text: String, utteranceId: String = "system-${SystemClock.elapsedRealtime()}") {
        if (text.isBlank()) return
        if (ready) speakNow(text, utteranceId) else pending = text to utteranceId
    }

    /** 系统播报的语义入口：文案层负责「叮——」与角色口吻，本类只保证 QUEUE_FLUSH 打断旧队列。 */
    fun announce(text: String) = speak(text)

    private fun speakNow(text: String, id: String) {
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun shutdown() { tts.stop(); tts.shutdown() }
}

package com.example.aichat.data.audio

internal interface PcmEncoder {
    fun encode(samples: ShortArray, count: Int)

    fun finish()

    fun release()
}

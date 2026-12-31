package com.example.aichat.data.audio

class AacAudioRecorder : AudioRecorder by PcmAudioRecorder({ file ->
    MediaCodecPcmEncoder.aac(file)
})

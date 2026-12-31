package com.example.aichat.ui.audio

import com.example.aichat.data.audio.AudioInput
import com.example.aichat.data.models.AudioGenerationCapabilities
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioRequestBuilderTest {

    @Test
    fun speechRequestIncludesAdvertisedParametersAndPlayableDefaultFormat() {
        val request = buildAudioSpeechRequest(
            speechModel(),
            "  Hello  ",
            mapOf("voice" to "nova", "speed" to "1.1", "instructions" to "Warm"),
        )

        assertEquals("speech-model", request.model)
        assertEquals("Hello", request.input)
        assertEquals(JsonPrimitive("nova"), request.parameters["voice"])
        assertEquals(JsonPrimitive(1.1), request.parameters["speed"])
        assertEquals(JsonPrimitive("Warm"), request.parameters["instructions"])
        assertEquals(JsonPrimitive("mp3"), request.parameters["response_format"])
    }

    @Test
    fun speechRequestKeepsAnAdvertisedPcmChoice() {
        val request = buildAudioSpeechRequest(
            speechModel(),
            "Hello",
            mapOf("response_format" to "pcm"),
        )

        assertEquals(JsonPrimitive("pcm"), request.parameters["response_format"])
    }

    @Test(expected = AudioRequestValidationException::class)
    fun speechRequestRejectsOutOfRangeSpeed() {
        buildAudioSpeechRequest(speechModel(), "Hello", mapOf("speed" to "1.3"))
    }

    @Test(expected = AudioRequestValidationException::class)
    fun speechRequestRejectsAnUnadvertisedVoice() {
        buildAudioSpeechRequest(speechModel(), "Hello", mapOf("voice" to "unknown-voice"))
    }

    @Test
    fun audioRequestsIncludeProviderRoutingAndZeroDataRetention() {
        val expected = buildJsonObject {
            put("zdr", true)
            put("only", JsonArray(listOf(JsonPrimitive("provider-tag"))))
        }
        val speech = buildAudioSpeechRequest(
            speechModel(),
            "Hello",
            rawValues = emptyMap(),
            providerTag = "provider-tag",
            zeroDataRetention = true,
        )
        val transcription = buildAudioTranscriptionRequest(
            transcriptionModel(),
            AudioInput(byteArrayOf(1), "audio/mpeg", "mp3"),
            rawValues = emptyMap(),
            providerTag = "provider-tag",
            zeroDataRetention = true,
        )

        assertEquals(expected, speech.provider)
        assertEquals(expected, transcription.provider)
        assertNull(buildAudioSpeechRequest(speechModel(), "Hello", emptyMap()).provider)
    }

    @Test
    fun transcriptionRequestKeepsSupportedArraysAndOptionalPrompt() {
        val request = buildAudioTranscriptionRequest(
            transcriptionModel(),
            AudioInput(byteArrayOf(1), "audio/wav", "wav", "sample.wav"),
            "  Medical context  ",
            mapOf(
                "response_format" to "verbose_json",
                "timestamp_granularities" to "word, segment",
                "keyterms" to "AIChat, OpenRouter",
                "diarize" to "true",
            ),
        )

        assertEquals("Medical context", request.prompt)
        assertFalse("response_format" in request.parameters)
        assertFalse("timestamp_granularities" in request.parameters)
        assertFalse("diarize" in request.parameters)
        assertEquals(
            JsonArray(listOf(JsonPrimitive("AIChat"), JsonPrimitive("OpenRouter"))),
            request.parameters["keyterms"],
        )
    }

    @Test
    fun transcriptionVerboseOnlyParametersAreNeverSent() {
        val values = mapOf(
            "response_format" to "json",
            "timestamp_granularities" to "word",
            "diarize" to "true",
            "keyterms" to "AIChat",
        )
        val request = buildAudioTranscriptionRequest(
            transcriptionModel(),
            AudioInput(byteArrayOf(1), "audio/mpeg", "mp3"),
            prompt = "",
            rawValues = values,
        )

        assertFalse("response_format" in request.parameters)
        assertFalse("timestamp_granularities" in request.parameters)
        assertFalse("diarize" in request.parameters)
        assertEquals(JsonArray(listOf(JsonPrimitive("AIChat"))), request.parameters["keyterms"])
        assertEquals(
            mapOf("keyterms" to "AIChat"),
            filterCompatibleAudioParameters(transcriptionModel(), values),
        )
    }

    @Test
    fun transcriptionRequestReportsArrayLimitErrors() {
        val tooMany = assertThrows(AudioRequestValidationException::class.java) {
            buildAudioTranscriptionRequest(
                transcriptionModel(),
                AudioInput(byteArrayOf(1), "audio/mpeg", "mp3"),
                prompt = "",
                rawValues = mapOf("keyterms" to "one, two, three, four, five"),
            )
        }
        val empty = assertThrows(AudioRequestValidationException::class.java) {
            buildAudioTranscriptionRequest(
                transcriptionModel(),
                AudioInput(byteArrayOf(1), "audio/mpeg", "mp3"),
                prompt = "",
                rawValues = mapOf("keyterms" to ", ,"),
            )
        }

        assertEquals(AudioGenerationError.TooManyItems("keyterms", 4), tooMany.error)
        assertEquals(AudioGenerationError.EmptyArray("keyterms"), empty.error)
    }

    @Test
    fun compatibleValuesDropInvalidAndUnknownParameters() {
        val filtered = filterCompatibleAudioParameters(
            speechModel(),
            mapOf("speed" to "fast", "voice" to "nova", "unknown" to "value"),
        )

        assertEquals(mapOf("voice" to "nova"), filtered)
        assertTrue(isValidAudioParameterValue("speed", ParameterDescriptor(type = "range", min = 0.7, max = 1.2), "1.0"))
        assertFalse(isValidAudioParameterValue("speed", ParameterDescriptor(type = "range", min = 0.7, max = 1.2), "1.3"))
    }

    private fun speechModel() = audioModel(
        id = "speech-model",
        input = "text",
        output = "speech",
        endpoint = "/api/v1/audio/speech",
        parameters = mapOf(
            "voice" to ParameterDescriptor(
                type = "unknown",
                values = listOf(JsonPrimitive("alloy"), JsonPrimitive("nova")),
            ),
            "instructions" to ParameterDescriptor(type = "unknown"),
            "speed" to ParameterDescriptor(type = "range", min = 0.7, max = 1.2),
            "response_format" to ParameterDescriptor(
                type = "enum",
                values = listOf(JsonPrimitive("pcm"), JsonPrimitive("mp3"), JsonPrimitive("wav")),
            ),
            "stream_format" to ParameterDescriptor(type = "enum"),
        ),
    )

    private fun transcriptionModel() = audioModel(
        id = "transcription-model",
        input = "audio",
        output = "transcription",
        endpoint = "/api/v1/audio/transcriptions",
        parameters = mapOf(
            "response_format" to ParameterDescriptor(
                type = "enum",
                values = listOf(JsonPrimitive("json"), JsonPrimitive("verbose_json")),
            ),
            "timestamp_granularities" to ParameterDescriptor(
                type = "array",
                items = ParameterDescriptor(
                    type = "enum",
                    values = listOf(JsonPrimitive("word"), JsonPrimitive("segment")),
                ),
            ),
            "keyterms" to ParameterDescriptor(
                type = "array",
                items = ParameterDescriptor(type = "string"),
                maxItems = 4,
            ),
            "diarize" to ParameterDescriptor(type = "boolean"),
        ),
    )

    private fun audioModel(
        id: String,
        input: String,
        output: String,
        endpoint: String,
        parameters: Map<String, ParameterDescriptor>,
    ) = OpenRouterModel(
        id = id,
        architecture = ModelArchitecture(
            inputModalities = listOf(input),
            outputModalities = listOf(output),
        ),
        endpoints = listOf(endpoint),
        audioGeneration = AudioGenerationCapabilities(
            inputModalities = listOf(ModalityDescriptor(type = input)),
            outputModalities = listOf(
                ModalityDescriptor(type = output, supportedParameters = parameters),
            ),
        ),
    )
}

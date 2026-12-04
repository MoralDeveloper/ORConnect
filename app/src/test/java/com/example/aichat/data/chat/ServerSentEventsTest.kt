package com.example.aichat.data.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerSentEventsTest {

    @Test
    fun aDataLineGivesItsPayloadWithOneLeadingSpaceRemoved() {
        assertEquals("{\"a\":1}", dataPayloadOf("data: {\"a\":1}"))
        assertEquals("{\"a\":1}", dataPayloadOf("data:{\"a\":1}"))
    }

    @Test
    fun onlyOneLeadingSpaceIsRemovedFromThePayload() {
        assertEquals(" padded", dataPayloadOf("data:  padded"))
    }

    @Test
    fun commentsBlankLinesAndOtherFieldsAreIgnored() {
        assertNull(dataPayloadOf(": OPENROUTER PROCESSING"))
        assertNull(dataPayloadOf(""))
        assertNull(dataPayloadOf("event: message"))
    }

    @Test
    fun theDoneMarkerEndsTheStream() {
        assertEquals(StreamEvent.Done, parseStreamEvent("[DONE]"))
    }

    @Test
    fun aDeltaContentFragmentIsText() {
        val payload = """{"choices":[{"delta":{"content":"Hel"}}]}"""

        assertEquals(StreamEvent.Text("Hel"), parseStreamEvent(payload))
    }

    @Test
    fun anEmptyContentFragmentIsStillTextAndKeepsItsSpaces() {
        val payload = """{"choices":[{"delta":{"content":" "}}]}"""

        assertEquals(StreamEvent.Text(" "), parseStreamEvent(payload))
    }

    @Test
    fun aChunkWithNullOrMissingContentHasNoText() {
        assertEquals(StreamEvent.Empty, parseStreamEvent("""{"choices":[{"delta":{"content":null}}]}"""))
        assertEquals(StreamEvent.Empty, parseStreamEvent("""{"choices":[{"delta":{}}]}"""))
        assertEquals(StreamEvent.Empty, parseStreamEvent("""{"choices":[]}"""))
    }

    @Test
    fun theFinalUsageChunkHasNoText() {
        val payload = """{"choices":[],"usage":{"prompt_tokens":10,"completion_tokens":4}}"""

        assertEquals(StreamEvent.Empty, parseStreamEvent(payload))
    }

    @Test
    fun anErrorObjectFailsTheStreamWithItsMessage() {
        val payload = """{"error":{"code":429,"message":"Rate limit exceeded"}}"""

        assertEquals(StreamEvent.Failed("Rate limit exceeded"), parseStreamEvent(payload))
    }

    @Test
    fun anErrorWithoutAMessageFailsWithAGenericMessage() {
        assertEquals(StreamEvent.Failed(UnknownErrorMessage), parseStreamEvent("""{"error":{"code":500}}"""))
        assertEquals(StreamEvent.Failed("Something broke"), parseStreamEvent("""{"error":"Something broke"}"""))
    }

    @Test
    fun aNullErrorFieldIsNotAFailure() {
        assertEquals(StreamEvent.Empty, parseStreamEvent("""{"error":null,"choices":[{"delta":{}}]}"""))
    }

    @Test
    fun aPayloadThatIsNotAJsonObjectIsAMalformedFailure() {
        assertEquals(StreamEvent.Failed(MalformedStreamMessage), parseStreamEvent("{not json"))
        assertEquals(StreamEvent.Failed(MalformedStreamMessage), parseStreamEvent("[1,2]"))
    }

    @Test
    fun aToolCallFragmentGivesItsIndexIdNameAndArguments() {
        val payload = """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","type":"function","function":{"name":"plot_functions","arguments":"{\"x_m"}}]}}]}"""

        assertEquals(
            StreamEvent.ToolCalls(
                listOf(ToolCallDelta(index = 0, id = "call_1", name = "plot_functions", arguments = "{\"x_m")),
                text = null,
            ),
            parseStreamEvent(payload),
        )
    }

    @Test
    fun aLaterToolCallFragmentHasOnlyArguments() {
        val payload = """{"choices":[{"delta":{"tool_calls":[{"index":1,"function":{"arguments":"in\":-2"}}]}}]}"""

        assertEquals(
            StreamEvent.ToolCalls(listOf(ToolCallDelta(index = 1, id = null, name = null, arguments = "in\":-2")), text = null),
            parseStreamEvent(payload),
        )
    }

    @Test
    fun aToolCallFragmentWithoutAnIndexTakesItsPositionInTheArray() {
        val payload = """{"choices":[{"delta":{"tool_calls":[{"function":{"arguments":"{}"}},{"index":5,"function":{"arguments":"{}"}}]}}]}"""

        val event = parseStreamEvent(payload) as StreamEvent.ToolCalls

        assertEquals(listOf(0, 5), event.calls.map { it.index })
    }

    @Test
    fun textInTheSameChunkAsAToolCallIsKept() {
        val payload = """{"choices":[{"delta":{"content":"Here:","tool_calls":[{"index":0,"function":{"arguments":"{}"}}]}}]}"""

        val event = parseStreamEvent(payload) as StreamEvent.ToolCalls

        assertEquals("Here:", event.text)
    }

    @Test
    fun anEmptyToolCallsArrayIsNotAToolCall() {
        assertEquals(StreamEvent.Empty, parseStreamEvent("""{"choices":[{"delta":{"tool_calls":[]}}]}"""))
    }

    @Test
    fun errorMessageInAnErrorBodyIsRead() {
        assertEquals("No auth credentials", errorMessageInJson("""{"error":{"code":401,"message":"No auth credentials"}}"""))
        assertNull(errorMessageInJson("Service Unavailable"))
        assertNull(errorMessageInJson("""{"choices":[]}"""))
    }

    @Test
    fun citationAnnotationsGiveTheirUrlsWithoutText() {
        val payload = """{"choices":[{"delta":{"content":"","role":"assistant","annotations":[""" +
            """{"type":"url_citation","url_citation":{"url":"https://a.example/news","title":"A"}},""" +
            """{"type":"url_citation","url_citation":{"url":"https://b.example/","title":"B"}}]}}]}"""

        assertEquals(
            StreamEvent.Sources(listOf("https://a.example/news", "https://b.example/"), text = null),
            parseStreamEvent(payload),
        )
    }

    @Test
    fun citationAnnotationsKeepTheTextInTheSameChunk() {
        val payload = """{"choices":[{"delta":{"content":"Hi","annotations":""" +
            """[{"type":"url_citation","url_citation":{"url":"https://a.example/"}}]}}]}"""

        assertEquals(StreamEvent.Sources(listOf("https://a.example/"), text = "Hi"), parseStreamEvent(payload))
    }

    @Test
    fun otherAnnotationsAreNotSources() {
        val payload = """{"choices":[{"delta":{"content":"Hi","annotations":[{"type":"file"}]}}]}"""

        assertEquals(StreamEvent.Text("Hi"), parseStreamEvent(payload))
    }
}

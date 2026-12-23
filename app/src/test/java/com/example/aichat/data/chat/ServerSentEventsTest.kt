package com.example.aichat.data.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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
        assertNull(dataPayloadOf("event: response.output_text.delta"))
    }

    @Test
    fun theDoneMarkerEndsTheStream() {
        assertEquals(StreamEvent.Done, parseStreamEvent("[DONE]"))
    }

    @Test
    fun aTextDeltaIsText() {
        val payload = """{"type":"response.output_text.delta","delta":"Hel"}"""

        assertEquals(StreamEvent.Text("Hel"), parseStreamEvent(payload))
    }

    @Test
    fun aTextDeltaKeepsItsSpaces() {
        val payload = """{"type":"response.output_text.delta","delta":" "}"""

        assertEquals(StreamEvent.Text(" "), parseStreamEvent(payload))
    }

    @Test
    fun aReasoningDeltaIsReasoningText() {
        val payload = """{"type":"response.reasoning_text.delta","delta":"Think"}"""

        assertEquals(StreamEvent.ReasoningText("Think"), parseStreamEvent(payload))
    }

    @Test
    fun anEmptyReasoningDeltaIsEmpty() {
        val payload = """{"type":"response.reasoning_text.delta","delta":""}"""

        assertEquals(StreamEvent.Empty, parseStreamEvent(payload))
    }

    @Test
    fun theEndOfTheReasoningTextEndsTheReasoning() {
        val payload = """{"type":"response.reasoning_text.done","text":"Think."}"""

        assertEquals(StreamEvent.ReasoningEnd, parseStreamEvent(payload))
    }

    @Test
    fun aWholeResponsesReasoningGivesItsTextThenItsEnd() {
        val body = """{"status":"completed","output":[""" +
            """{"type":"reasoning","id":"rs_tmp_1","content":[{"type":"reasoning_text","text":"Think."}],"summary":[]},""" +
            """{"type":"message","role":"assistant","content":[{"type":"output_text","text":"Hi","annotations":[]}]}]}"""

        assertEquals(
            listOf(
                StreamEvent.ReasoningText("Think."),
                StreamEvent.ReasoningEnd,
                StreamEvent.Text("Hi"),
                StreamEvent.Done,
            ),
            responseEvents(body),
        )
    }

    @Test
    fun eventsWithoutReplyTextHaveNoText() {
        assertEquals(StreamEvent.Empty, parseStreamEvent("""{"type":"response.created","response":{"status":"in_progress"}}"""))
        assertEquals(
            StreamEvent.Empty,
            parseStreamEvent("""{"type":"response.output_item.added","item":{"type":"message","role":"assistant"}}"""),
        )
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
        assertEquals(StreamEvent.Empty, parseStreamEvent("""{"error":null,"type":"response.created"}"""))
    }

    @Test
    fun anErrorEventFailsTheStreamWithItsMessage() {
        val payload = """{"type":"error","message":"Model overloaded","sequence_number":3}"""

        assertEquals(StreamEvent.Failed("Model overloaded"), parseStreamEvent(payload))
    }

    @Test
    fun aFailedResponseFailsTheStreamWithTheMessageOfItsError() {
        val payload = """{"type":"response.failed","response":{"status":"failed","error":{"message":"Provider failed"}}}"""

        assertEquals(StreamEvent.Failed("Provider failed"), parseStreamEvent(payload))
    }

    @Test
    fun aPayloadThatIsNotAJsonObjectIsAMalformedFailure() {
        assertEquals(StreamEvent.Failed(MalformedStreamMessage), parseStreamEvent("{not json"))
        assertEquals(StreamEvent.Failed(MalformedStreamMessage), parseStreamEvent("[1,2]"))
    }

    @Test
    fun aFinishedFunctionCallItemIsAToolCallWithItsIdNameAndArguments() {
        val payload = """{"type":"response.output_item.done","output_index":0,"item":{"type":"function_call",""" +
            """"id":"fc_1","call_id":"call_1","name":"plot_functions","arguments":"{\"x_min\":-2}"}}"""

        assertEquals(
            StreamEvent.ToolCalls(
                listOf(ToolCall("call_1", "function", ToolFunction("plot_functions", "{\"x_min\":-2}"), "fc_1")),
            ),
            parseStreamEvent(payload),
        )
    }

    @Test
    fun aFinishedItemThatIsNotAFunctionCallIsNotAToolCall() {
        val message = """{"type":"response.output_item.done","item":{"type":"message","role":"assistant"}}"""
        val search = """{"type":"response.output_item.done","item":{"type":"web_search_call","status":"completed"}}"""

        assertEquals(StreamEvent.Empty, parseStreamEvent(message))
        assertEquals(StreamEvent.Empty, parseStreamEvent(search))
    }

    @Test
    fun aFinishedShellItemGivesItsCommandsInOrderAndTheItemItself() {
        val item = """{"type":"openrouter:shell","status":"completed",""" +
            """"action":{"commands":["which git","timeout 60 git clone --depth 1 https://a.example/r"],""" +
            """"timeout_ms":null,"max_output_length":null},"call_id":"toolu_1","output":[]}"""
        val payload = """{"type":"response.output_item.done","output_index":1,"item":$item}"""

        assertEquals(
            StreamEvent.Shell(
                listOf("which git", "timeout 60 git clone --depth 1 https://a.example/r"),
                Json.parseToJsonElement(item) as JsonObject,
            ),
            parseStreamEvent(payload),
        )
    }

    @Test
    fun aShellItemWithoutCommandsIsNotShown() {
        val payload = """{"type":"response.output_item.done","item":{"type":"openrouter:shell","action":{"commands":[]}}}"""

        assertEquals(StreamEvent.Empty, parseStreamEvent(payload))
        assertEquals(
            StreamEvent.Empty,
            parseStreamEvent("""{"type":"response.output_item.done","item":{"type":"openrouter:shell"}}"""),
        )
    }

    @Test
    fun aFinishedWebFetchItemGivesTheUrlItFetchedAndTheItemItself() {
        val item = """{"id":"wf_1","type":"openrouter:web_fetch","status":"completed",""" +
            """"url":"https://a.example/page","title":"Page","content":"Text","http_status":200}"""
        val payload = """{"type":"response.output_item.done","output_index":1,"item":$item}"""

        assertEquals(
            StreamEvent.Fetch("https://a.example/page", Json.parseToJsonElement(item) as JsonObject),
            parseStreamEvent(payload),
        )
    }

    @Test
    fun aFinishedWebSearchItemGivesItsQueryItsSourceUrlsAndTheItemItself() {
        val item = """{"id":"ws_1","type":"openrouter:web_search","status":"completed",""" +
            """"action":{"type":"search","query":"android news","sources":[""" +
            """{"type":"url","url":"https://a.example/1"},{"type":"url","url":"https://a.example/2"}]}}"""
        val payload = """{"type":"response.output_item.done","output_index":0,"item":$item}"""

        assertEquals(
            StreamEvent.Search(
                "android news",
                listOf("https://a.example/1", "https://a.example/2"),
                Json.parseToJsonElement(item) as JsonObject,
            ),
            parseStreamEvent(payload),
        )
    }

    @Test
    fun aWebSearchSourceWithoutAUrlIsLeftOutOfTheSourceUrls() {
        val item = """{"id":"ws_1","type":"openrouter:web_search","status":"completed",""" +
            """"action":{"type":"search","query":"android news","sources":[""" +
            """{"type":"url"},{"type":"url","url":"https://a.example/1"}]}}"""
        val payload = """{"type":"response.output_item.done","output_index":0,"item":$item}"""

        assertEquals(
            StreamEvent.Search("android news", listOf("https://a.example/1"), Json.parseToJsonElement(item) as JsonObject),
            parseStreamEvent(payload),
        )
    }

    @Test
    fun aFinishedWebSearchWithoutSourcesHasNoSourceUrls() {
        val item = """{"id":"ws_1","type":"openrouter:web_search","status":"completed",""" +
            """"action":{"type":"search","query":"android news"}}"""
        val payload = """{"type":"response.output_item.done","output_index":0,"item":$item}"""

        assertEquals(
            StreamEvent.Search("android news", emptyList(), Json.parseToJsonElement(item) as JsonObject),
            parseStreamEvent(payload),
        )
    }

    @Test
    fun aWebSearchWithoutAQueryIsKeptForReplayOnly() {
        val item = """{"id":"ws_1","type":"openrouter:web_search","status":"completed","action":{"type":"search"}}"""
        val payload = """{"type":"response.output_item.done","output_index":0,"item":$item}"""

        assertEquals(StreamEvent.ServerItem(Json.parseToJsonElement(item) as JsonObject), parseStreamEvent(payload))
    }

    @Test
    fun aWebSearchThatDidNotCompleteIsKeptForReplayOnly() {
        val item = """{"id":"ws_1","type":"openrouter:web_search","status":"failed",""" +
            """"action":{"type":"search","query":"android news"}}"""
        val payload = """{"type":"response.output_item.done","output_index":0,"item":$item}"""

        assertEquals(StreamEvent.ServerItem(Json.parseToJsonElement(item) as JsonObject), parseStreamEvent(payload))
    }

    @Test
    fun aFinishedDateTimeItemIsKeptForReplay() {
        val item = """{"id":"dt_1","type":"openrouter:datetime","status":"completed","output":"2026-12-21"}"""
        val payload = """{"type":"response.output_item.done","output_index":0,"item":$item}"""

        assertEquals(StreamEvent.ServerItem(Json.parseToJsonElement(item) as JsonObject), parseStreamEvent(payload))
    }

    @Test
    fun aServerToolReasoningItemIsKeptForReplayWithItsLookup() {
        val item = """{"id":"rs_server_tool_1","type":"reasoning","status":"completed","summary":[],""" +
            """"encrypted_content":"openrouter-server-tool.e30"}"""
        val payload = """{"type":"response.output_item.done","output_index":1,"item":$item}"""

        assertEquals(StreamEvent.ServerItem(Json.parseToJsonElement(item) as JsonObject), parseStreamEvent(payload))
    }

    @Test
    fun aReasoningItemThatIsNotAServerToolIsNotKept() {
        val payload = """{"type":"response.output_item.done","output_index":0,"item":""" +
            """{"id":"rs_tmp_1","type":"reasoning","status":"completed","summary":[]}}"""

        assertEquals(StreamEvent.Empty, parseStreamEvent(payload))
    }

    @Test
    fun aWebFetchItemWithoutAUrlIsNotShown() {
        assertEquals(
            StreamEvent.Empty,
            parseStreamEvent("""{"type":"response.output_item.done","item":{"type":"openrouter:web_fetch"}}"""),
        )
        assertEquals(
            StreamEvent.Empty,
            parseStreamEvent("""{"type":"response.output_item.done","item":{"type":"openrouter:web_fetch","url":" "}}"""),
        )
    }

    @Test
    fun aStartedDateTimeItemGivesADateTimeEvent() {
        val payload = """{"type":"response.output_item.added","output_index":0,""" +
            """"item":{"id":"st_tmp_1","type":"openrouter:datetime","status":"in_progress"},"sequence_number":2}"""

        assertEquals(StreamEvent.DateTime, parseStreamEvent(payload))
    }

    @Test
    fun aStartedItemThatIsNotADateTimeLookupGivesNoEvent() {
        val message = """{"type":"response.output_item.added","item":{"type":"message","role":"assistant"}}"""

        assertEquals(StreamEvent.Empty, parseStreamEvent(message))
    }

    @Test
    fun aFinishedImageItemGivesItsDataUrl() {
        val payload = """{"type":"response.output_item.done","output_index":3,"item":{"id":"ig_1",""" +
            """"type":"image_generation_call","status":"completed","result":"data:image/jpeg;base64,QUJD"}}"""

        assertEquals(StreamEvent.Image("data:image/jpeg;base64,QUJD"), parseStreamEvent(payload))
    }

    @Test
    fun aBareBase64ImageResultIsGivenAPngDataUrl() {
        val payload = """{"type":"response.output_item.done","item":{"type":"image_generation_call","result":"QUJD"}}"""

        assertEquals(StreamEvent.Image("data:image/png;base64,QUJD"), parseStreamEvent(payload))
    }

    @Test
    fun anImageItemWithoutResultOrAStartedImageGivesNoEvent() {
        val noResult = """{"type":"response.output_item.done","item":{"type":"image_generation_call","result":null}}"""
        val started = """{"type":"response.output_item.added","item":{"type":"image_generation_call","result":null}}"""

        assertEquals(StreamEvent.Empty, parseStreamEvent(noResult))
        assertEquals(StreamEvent.Empty, parseStreamEvent(started))
    }

    @Test
    fun aCompletedResponseIsTheEndOfTheStream() {
        assertEquals(StreamEvent.Done, parseStreamEvent("""{"type":"response.completed","response":{"status":"completed"}}"""))
        assertEquals(StreamEvent.Done, parseStreamEvent("""{"type":"response.incomplete","response":{"status":"incomplete"}}"""))
    }

    @Test
    fun aCitationAnnotationGivesNoEventOfItsOwn() {
        val payload = """{"type":"response.output_text.annotation.added","annotation":""" +
            """{"type":"url_citation","url":"https://a.example/news","title":"A"}}"""

        assertEquals(StreamEvent.Empty, parseStreamEvent(payload))
    }

    @Test
    fun errorMessageInAnErrorBodyIsRead() {
        assertEquals("No auth credentials", errorMessageInJson("""{"error":{"code":401,"message":"No auth credentials"}}"""))
        assertNull(errorMessageInJson("Service Unavailable"))
        assertNull(errorMessageInJson("""{"choices":[]}"""))
    }
}

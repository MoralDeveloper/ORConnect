package com.example.aichat.ui.reply

import com.example.aichat.data.settings.WebSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebSearchStatusTest {

    @Test
    fun theActionJsonIsTheSearchActionWithItsSourcesAsUrls() {
        val status = WebSearchStatus(
            query = "Android news December 2026",
            results = 2,
            sources = listOf("https://a.example/1", "https://a.example/2"),
        )

        assertEquals(
            """
            {
              "action": {
                "type": "search",
                "query": "Android news December 2026",
                "sources": [
                  {
                    "type": "url",
                    "url": "https://a.example/1"
                  },
                  {
                    "type": "url",
                    "url": "https://a.example/2"
                  }
                ]
              }
            }
            """.trimIndent(),
            status.actionJson(),
        )
    }

    @Test
    fun aSearchWithNoSourcesHasAnEmptySourceList() {
        val status = WebSearchStatus("android news", results = 0)

        assertEquals(
            """
            {
              "action": {
                "type": "search",
                "query": "android news",
                "sources": []
              }
            }
            """.trimIndent(),
            status.actionJson(),
        )
    }

    @Test
    fun aStatusReadsBackWithItsSourcesAndEngine() {
        val status = WebSearchStatus(
            "android news",
            1,
            listOf("https://a.example/1"),
            engine = WebSearchEngine.Parallel,
        )

        assertEquals(status, parseWebSearchStatus(status.toJson()))
    }

    @Test
    fun aBlockWithoutSourcesReadsWithNoSources() {
        assertEquals(
            WebSearchStatus("android news", 3, emptyList()),
            parseWebSearchStatus("""{"query":"android news","results":3}"""),
        )
    }

    @Test
    fun aBlockWithNoQueryOrNoResultsIsNotAStatus() {
        assertNull(parseWebSearchStatus("""{"query":" ","results":2}"""))
        assertNull(parseWebSearchStatus("""{"query":"news","results":0,"sources":[]}"""))
        assertNull(parseWebSearchStatus("not json"))
    }
}

package com.example.aichat.data.models

import com.example.aichat.data.OpenRouterAttribution
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class HttpModelsTransportTest {

    private val server = MockWebServer()

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    @Test
    fun catalogRequestsSendTheAppAttributionHeaders() {
        server.enqueue(MockResponse.Builder().body("{}").build())

        runBlocking { HttpModelsTransport.get(server.url("/api/v1/models").toString(), bearerToken = null) }

        val request = server.takeRequest()
        assertEquals(OpenRouterAttribution.Referer, request.headers["HTTP-Referer"])
        assertEquals(OpenRouterAttribution.Title, request.headers["X-OpenRouter-Title"])
        assertNull(request.headers["Authorization"])
    }

    @Test
    fun authorizedCatalogRequestsSendTheBearerTokenAndTheAppAttributionHeaders() {
        server.enqueue(MockResponse.Builder().body("{}").build())

        runBlocking { HttpModelsTransport.get(server.url("/api/v1/models/user").toString(), bearerToken = "sk-test") }

        val request = server.takeRequest()
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        assertEquals(OpenRouterAttribution.Referer, request.headers["HTTP-Referer"])
        assertEquals(OpenRouterAttribution.Title, request.headers["X-OpenRouter-Title"])
    }
}

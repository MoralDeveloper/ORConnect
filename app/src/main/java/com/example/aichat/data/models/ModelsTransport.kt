package com.example.aichat.data.models

import com.example.aichat.data.OpenRouterAttribution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Sends GET requests for the model catalog and returns the response body. */
interface ModelsTransport {
    /** Throws [IOException] for network failures and for responses that are not 2xx ([HttpStatusException]). */
    suspend fun get(url: String, bearerToken: String?): String
}

/** A non-2xx response from the catalog endpoint. */
class HttpStatusException(val statusCode: Int) : IOException("HTTP $statusCode")

/** [ModelsTransport] over the platform [HttpURLConnection], blocking on [Dispatchers.IO]. */
object HttpModelsTransport : ModelsTransport {
    private const val ConnectTimeoutMillis = 15_000
    private const val ReadTimeoutMillis = 30_000

    override suspend fun get(url: String, bearerToken: String?): String = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = ConnectTimeoutMillis
            connection.readTimeout = ReadTimeoutMillis
            connection.setRequestProperty("Accept", "application/json")
            OpenRouterAttribution.headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (bearerToken != null) {
                connection.setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) throw HttpStatusException(statusCode)
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

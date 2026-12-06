package com.kbul.spicycrab.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisEndpointTest {

    @Test
    fun httpsAnywhereHttpOnlyLocal() {
        assertTrue(AnalysisEndpoint.isAllowed("https://api.example.com/v1"))
        assertTrue(AnalysisEndpoint.isAllowed("http://192.168.1.20:11434/v1"))
        assertTrue(AnalysisEndpoint.isAllowed("http://10.0.0.5:1234/v1"))
        assertTrue(AnalysisEndpoint.isAllowed("http://172.20.1.1/v1"))
        assertTrue(AnalysisEndpoint.isAllowed("http://localhost:11434/v1"))
        assertTrue(AnalysisEndpoint.isAllowed("http://gpu-box.local:1234/v1"))
        assertFalse(AnalysisEndpoint.isAllowed("http://api.example.com/v1"))
        assertFalse(AnalysisEndpoint.isAllowed("http://172.32.0.1/v1"))
        assertFalse(AnalysisEndpoint.isAllowed("http://8.8.8.8/v1"))
        assertFalse(AnalysisEndpoint.isAllowed("ftp://192.168.1.2"))
        assertFalse(AnalysisEndpoint.isAllowed("not a url"))
    }

    @Test
    fun appendsChatCompletionsOnce() {
        assertEquals("http://h:1/v1/chat/completions", AnalysisEndpoint.chatCompletionsUrl("http://h:1/v1/"))
        assertEquals("http://h:1/v1/chat/completions", AnalysisEndpoint.chatCompletionsUrl("http://h:1/v1/chat/completions"))
    }

    @Test
    fun customEndpointGetsNoOpenRouterExtras() = runBlocking {
        var url = ""
        var body = ""
        var headers = io.ktor.http.Headers.Empty
        val client = OpenRouterClient(
            MockEngine { req ->
                url = req.url.toString()
                body = (req.body as TextContent).text
                headers = req.headers
                respond(
                    """{"choices":[{"message":{"content":"{\"item_name\":\"x\",\"estimated_grams\":1,\"calories\":1,\"protein_g\":0,\"carbs_g\":0,\"fat_g\":0}"}}]}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        )
        client.analyzeFood(null, "llava", null, "apple", endpoint = "http://192.168.1.20:11434/v1").getOrThrow()
        assertEquals("http://192.168.1.20:11434/v1/chat/completions", url)
        assertNull(headers[HttpHeaders.Authorization])
        assertNull(headers["HTTP-Referer"])
        assertFalse(body.contains("response_format"))
        assertTrue(body.contains("\"temperature\""))
    }

    @Test
    fun publicHttpEndpointIsRefusedBeforeAnyRequest() = runBlocking {
        var called = false
        val client = OpenRouterClient(MockEngine { called = true; respond("") })
        val result = client.analyzeFood("k", "m", null, "apple", endpoint = "http://api.example.com/v1")
        assertTrue(result.isFailure)
        assertFalse(called)
    }
}

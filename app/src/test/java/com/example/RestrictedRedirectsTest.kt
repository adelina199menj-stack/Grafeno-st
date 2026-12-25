package com.example

import com.example.core.network.HttpFetchResult
import com.example.core.network.RestrictedFetchResponse
import com.example.core.network.ScraperException
import com.example.core.network.fetchWithRestrictedRedirects
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class RestrictedRedirectsTest {
    @Test
    fun `unregistered initial host is rejected without opening a connection`() = runTest {
        var fetchAttempted = false
        val error = runCatching {
            fetchWithRestrictedRedirects(
                initialUrl = "https://provider.example/start",
                allowedHosts = setOf("registered.example"),
                validateUrl = { it },
            ) {
                fetchAttempted = true
                error("Network must not be used for a rejected initial host")
            }
        }.exceptionOrNull()

        assertTrue(error is ScraperException.Network)
        assertTrue(!fetchAttempted)
    }

    @Test
    fun `unauthorized redirect target is rejected before its server is contacted`() = runTest {
        val providerServer = MockWebServer()
        val otherServer = MockWebServer()
        providerServer.start()
        otherServer.start()
        try {
            val initialUrl = providerServer.url("/start").toString()
            val initialHost = URI(initialUrl).host
            val otherUrl = otherServer.url("/blocked").toString()
            val otherHost = URI(otherUrl).host
            val unauthorizedHost = if (otherHost == initialHost) {
                if (otherHost == "localhost") "127.0.0.1" else "localhost"
            } else {
                otherHost
            }
            val unauthorizedUrl = URI(otherUrl).let { uri ->
                URI(uri.scheme, uri.userInfo, unauthorizedHost, uri.port, uri.path, uri.query, uri.fragment).toString()
            }
            providerServer.enqueue(
                MockResponse().setResponseCode(302).addHeader("Location", unauthorizedUrl),
            )
            val client = OkHttpClient.Builder().followRedirects(false).build()
            val requestedUrls = mutableListOf<String>()

            val error = runCatching {
                fetchWithRestrictedRedirects(
                    initialUrl = initialUrl,
                    allowedHosts = setOf(initialHost),
                    validateUrl = { it },
                ) { url ->
                    requestedUrls += url
                    fetchOne(client, url)
                }
            }.exceptionOrNull()
            assertTrue(error is ScraperException.Network)
            assertTrue(error?.message.orEmpty().contains("allowlist"))
            assertEquals(1, requestedUrls.size)
            assertEquals(0, otherServer.requestCount)
        } finally {
            providerServer.shutdown()
            otherServer.shutdown()
        }
    }

    @Test
    fun `allowed same-host redirects complete and redirect count is bounded`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val initialUrl = server.url("/start").toString()
            val host = URI(initialUrl).host
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/final"))
            server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

            val result = fetchWithRestrictedRedirects(
                initialUrl = initialUrl,
                allowedHosts = setOf(host),
                validateUrl = { it },
            ) { url -> fetchOne(OkHttpClient.Builder().followRedirects(false).build(), url) }

            assertEquals("ok", result.body)
            assertEquals("/start", server.takeRequest().path)
            assertEquals("/final", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `redirect limit stops a same-host redirect loop`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val initialUrl = server.url("/one").toString()
            val host = URI(initialUrl).host
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/two"))
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/three"))
            val client = OkHttpClient.Builder().followRedirects(false).build()

            val error = runCatching {
                fetchWithRestrictedRedirects(
                    initialUrl = initialUrl,
                    allowedHosts = setOf(host),
                    validateUrl = { it },
                    maxRedirects = 1,
                ) { url -> fetchOne(client, url) }
            }.exceptionOrNull()
            assertTrue(error is ScraperException.Network)

            assertEquals(2, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    private fun fetchOne(client: OkHttpClient, url: String): RestrictedFetchResponse {
        val response = client.newCall(Request.Builder().url(url).build()).execute()
        return response.use {
            val body = it.body?.string().orEmpty()
            RestrictedFetchResponse(
                statusCode = it.code,
                location = it.header("Location"),
                result = if (it.isSuccessful) {
                    HttpFetchResult(
                        url = url,
                        finalUrl = it.request.url.toString(),
                        statusCode = it.code,
                        contentType = it.header("Content-Type").orEmpty(),
                        body = body,
                    )
                } else {
                    null
                },
            )
        }
    }
}

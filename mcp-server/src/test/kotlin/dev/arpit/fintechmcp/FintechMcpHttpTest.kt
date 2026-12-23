package dev.arpit.fintechmcp

import io.ktor.client.HttpClient
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.modelcontextprotocol.kotlin.sdk.ExperimentalMcpApi
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.ClientOptions
import io.modelcontextprotocol.kotlin.sdk.client.StreamableHttpClientTransport
import io.modelcontextprotocol.kotlin.sdk.client.VersionNegotiationMode
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import io.ktor.client.engine.cio.CIO as ClientCIO

/** Over real HTTP on a free port: one endpoint must serve both protocol generations. */
@OptIn(ExperimentalMcpApi::class)
class FintechMcpHttpTest {

    @Test
    fun `older client connects with the initialize handshake`() =
        assertEmiWorks(VersionNegotiationMode.Legacy, expectedVersion = "2025-11-25")

    @Test
    fun `new client connects on the 2026-07-28 protocol`() =
        assertEmiWorks(VersionNegotiationMode.Pin("2026-07-28"), expectedVersion = "2026-07-28")

    @Test
    fun `auto client picks the new protocol`() =
        assertEmiWorks(VersionNegotiationMode.Auto, expectedVersion = "2026-07-28")

    @Test
    fun `request without the bearer token is rejected`() = withServer { http, url ->
        val response = http.post(url) {
            contentType(ContentType.Application.Json)
            setBody("{}")
        }
        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    private fun assertEmiWorks(mode: VersionNegotiationMode, expectedVersion: String) = withServer { http, url ->
        val client = Client(
            Implementation(name = "http-test-client", version = "1.0"),
            ClientOptions(versionNegotiation = mode),
        )
        client.connect(
            StreamableHttpClientTransport(http, url, requestBuilder = {
                header(HttpHeaders.Authorization, "Bearer $TOKEN")
            }),
        )
        try {
            assertEquals(expectedVersion, client.protocolVersion)
            assertEquals(4, client.listTools().tools.size)
            val result = client.callTool(
                "calculate_emi",
                mapOf("principal" to 2_500_000, "annualRatePercent" to 8.5, "tenureMonths" to 240),
            )
            val json = Json.parseToJsonElement((result.content.first() as TextContent).text).jsonObject
            assertEquals("21695.58", json.getValue("monthlyEmi").jsonPrimitive.content)
        } finally {
            client.close()
        }
    }

    private fun withServer(block: suspend (HttpClient, String) -> Unit): Unit = runBlocking(Dispatchers.IO) {
        val server = embeddedServer(CIO, host = "127.0.0.1", port = 0) { fintechMcp(TOKEN) }.start(wait = false)
        val http = HttpClient(ClientCIO) { install(SSE) }
        try {
            val port = server.engine.resolvedConnectors().first().port
            block(http, "http://127.0.0.1:$port/mcp")
        } finally {
            http.close()
            server.stop(100, 500)
        }
    }

    private companion object {
        const val TOKEN = "test-token"
    }
}

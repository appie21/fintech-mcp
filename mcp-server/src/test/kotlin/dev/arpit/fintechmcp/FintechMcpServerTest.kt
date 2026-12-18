package dev.arpit.fintechmcp

import io.modelcontextprotocol.kotlin.sdk.ExperimentalMcpApi
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.ClientOptions
import io.modelcontextprotocol.kotlin.sdk.testing.ChannelTransport
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** End-to-end over an in-memory transport: real client, real server, real JSON-RPC. */
@OptIn(ExperimentalMcpApi::class)
class FintechMcpServerTest {

    private lateinit var client: Client

    @BeforeTest
    fun connect() = runBlocking {
        val (clientTransport, serverTransport) = ChannelTransport.createLinkedPair()
        buildServer().createSession(serverTransport)
        client = Client(Implementation(name = "test-client", version = "1.0"), ClientOptions())
        client.connect(clientTransport)
    }

    @AfterTest
    fun close() = runBlocking { client.close() }

    @Test
    fun `exposes all four read-only tools`() = runBlocking {
        val tools = client.listTools().tools
        assertEquals(
            setOf("calculate_emi", "validate_ifsc", "validate_upi_id", "validate_iban"),
            tools.map { it.name }.toSet(),
        )
        assertTrue(tools.all { it.annotations?.readOnlyHint == true })
    }

    @Test
    fun `calculate_emi returns structured json`() = runBlocking {
        val result = client.callTool(
            "calculate_emi",
            mapOf("principal" to 2_500_000, "annualRatePercent" to 8.5, "tenureMonths" to 240),
        )
        val json = Json.parseToJsonElement((result.content.first() as TextContent).text).jsonObject
        assertEquals("21695.58", json.getValue("monthlyEmi").jsonPrimitive.content)
    }

    @Test
    fun `validate_iban flags bad check digits`() = runBlocking {
        val result = client.callTool("validate_iban", mapOf("iban" to "AE080331234567890123456"))
        val json = Json.parseToJsonElement((result.content.first() as TextContent).text).jsonObject
        assertEquals(false, json.getValue("valid").jsonPrimitive.boolean)
    }

    @Test
    fun `missing argument is reported as a tool error, not a crash`() = runBlocking {
        val result = client.callTool("calculate_emi", mapOf("principal" to 1000))
        assertEquals(true, result.isError)
    }
}

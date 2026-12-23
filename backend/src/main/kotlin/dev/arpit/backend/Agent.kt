package dev.arpit.backend

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.ClientOptions
import io.modelcontextprotocol.kotlin.sdk.client.StreamableHttpClientTransport
import io.modelcontextprotocol.kotlin.sdk.client.VersionNegotiationMode
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequestParams
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

@Serializable
data class ToolCall(val name: String, val input: String, val output: String, val isError: Boolean = false)

@Serializable
data class ChatAnswer(val answer: String, val mode: String, val toolCalls: List<ToolCall>, val steps: Int)

private const val SYSTEM_PROMPT =
    "You are a banking assistant. For any EMI calculation or IBAN, IFSC or UPI validation, always use the tools " +
        "instead of computing or guessing. Answer briefly. Amounts in INR use Indian digit grouping."

private const val MAX_STEPS = 5

/**
 * Path A: the agent loop runs here.
 *   1. connect to the MCP server as a client and list its tools
 *   2. send the question + tool definitions to Claude
 *   3. while Claude asks for tools: run them on the MCP server, send results back
 *   4. return Claude's final text
 */
class Agent(
    private val http: HttpClient,
    private val claude: ClaudeApi,
    private val mcpUrl: String,
    private val mcpToken: String?,
) {
    suspend fun answer(question: String): ChatAnswer {
        // Auto: try the 2026-07-28 protocol first, fall back to the `initialize` handshake.
        val mcp = Client(
            Implementation(name = "fintech-backend", version = "0.2.0"),
            ClientOptions(versionNegotiation = VersionNegotiationMode.Auto),
        )
        mcp.connect(
            StreamableHttpClientTransport(http, mcpUrl, requestBuilder = {
                mcpToken?.let { header("Authorization", "Bearer $it") }
            }),
        )
        try {
            val tools = mcp.listTools().tools.map { t ->
                buildJsonObject {
                    put("name", t.name)
                    put("description", t.description.orEmpty())
                    putJsonObject("input_schema") {
                        put("type", "object")
                        put("properties", t.inputSchema.properties ?: JsonObject(emptyMap()))
                        t.inputSchema.required?.let { req -> putJsonArray("required") { req.forEach { add(JsonPrimitive(it)) } } }
                    }
                }
            }

            val messages = mutableListOf(userText(question))
            val calls = mutableListOf<ToolCall>()

            repeat(MAX_STEPS) { step ->
                val response = claude.messages(
                    buildJsonObject {
                        put("model", claude.model)
                        put("max_tokens", 1024)
                        put("system", SYSTEM_PROMPT)
                        put("tools", JsonArray(tools))
                        put("messages", JsonArray(messages))
                    },
                )
                messages += assistantOf(response)

                if (response.stopReason != "tool_use") {
                    return ChatAnswer(response.text(), "agent", calls, step + 1)
                }

                val results = response.blocks.filter { it.type == "tool_use" }.map { use ->
                    val id = use.getValue("id").jsonPrimitive.content
                    val name = use.getValue("name").jsonPrimitive.content
                    val input = use["input"]?.jsonObject ?: JsonObject(emptyMap())
                    val result = mcp.callTool(CallToolRequest(CallToolRequestParams(name = name, arguments = input)))
                    val text = result.content.filterIsInstance<TextContent>().joinToString("\n") { it.text }
                    val isError = result.isError == true
                    calls += ToolCall(name, input.toString(), text, isError)
                    toolResult(id, text, isError)
                }
                messages += userBlocks(results)
            }
            return ChatAnswer("I couldn't finish within $MAX_STEPS steps. Please rephrase.", "agent", calls, MAX_STEPS)
        } finally {
            mcp.close()
        }
    }
}

/**
 * Path B: no loop and no MCP client here. Claude's MCP connector reaches the public server itself.
 */
class ConnectorChat(
    private val claude: ClaudeApi,
    private val publicMcpUrl: String,
    private val mcpToken: String?,
) {
    suspend fun answer(question: String): ChatAnswer {
        val response = claude.messages(
            beta = "mcp-client-2025-11-20",
            body = buildJsonObject {
                put("model", claude.model)
                put("max_tokens", 1024)
                put("system", SYSTEM_PROMPT)
                putJsonArray("mcp_servers") {
                    add(
                        buildJsonObject {
                            put("type", "url")
                            put("name", "fintech")
                            put("url", publicMcpUrl)
                            mcpToken?.let { put("authorization_token", it) }
                        },
                    )
                }
                putJsonArray("tools") {
                    add(buildJsonObject { put("type", "mcp_toolset"); put("mcp_server_name", "fintech") })
                }
                putJsonArray("messages") { add(userText(question)) }
            },
        )
        val blocks = response.blocks
        val results = blocks.filter { it.type == "mcp_tool_result" }.associateBy { it["tool_use_id"]?.jsonPrimitive?.content }
        val calls = blocks.filter { it.type == "mcp_tool_use" }.map { use ->
            val r = results[use["id"]?.jsonPrimitive?.content]
            ToolCall(
                name = use["name"]?.jsonPrimitive?.content.orEmpty(),
                input = use["input"].toString(),
                output = r?.get("content")?.toString().orEmpty(),
                isError = r?.get("is_error")?.jsonPrimitive?.content == "true",
            )
        }
        return ChatAnswer(response.text(), "connector", calls, 1)
    }
}

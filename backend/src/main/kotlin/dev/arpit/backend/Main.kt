package dev.arpit.backend

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import io.ktor.client.engine.cio.CIO as ClientCIO

@Serializable
data class ChatRequest(val text: String, val mode: String = "agent")

@Serializable
data class ErrorBody(val error: String)

/**
 * Env:
 *   ANTHROPIC_API_KEY   required
 *   CLAUDE_MODEL        default claude-sonnet-5-5
 *   MCP_URL             default http://127.0.0.1:3001/mcp   (path A)
 *   MCP_PUBLIC_URL      public https URL of the same server   (path B, connector)
 *   MCP_TOKEN           bearer token the MCP server expects
 *   PORT                default 8080
 */
fun main() {
    val apiKey = System.getenv("ANTHROPIC_API_KEY")?.takeIf { it.isNotBlank() }
        ?: error("ANTHROPIC_API_KEY is not set")
    val model = System.getenv("CLAUDE_MODEL") ?: "claude-sonnet-5-5"
    val mcpUrl = System.getenv("MCP_URL") ?: "http://127.0.0.1:3001/mcp"
    val publicUrl = System.getenv("MCP_PUBLIC_URL")?.takeIf { it.isNotBlank() }
    val token = System.getenv("MCP_TOKEN")?.takeIf { it.isNotBlank() }
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080

    val http = HttpClient(ClientCIO) {
        install(HttpTimeout) { requestTimeoutMillis = 120_000 }
    }
    val claude = ClaudeApi(http, apiKey, model)
    val agent = Agent(http, claude, mcpUrl, token)
    val connector = publicUrl?.let { ConnectorChat(claude, it, token) }

    println("backend: http://0.0.0.0:$port  model=$model  mcp=$mcpUrl  connector=${publicUrl ?: "off"}")

    embeddedServer(CIO, host = "0.0.0.0", port = port) {
        install(ContentNegotiation) { json() }
        install(StatusPages) {
            exception<ClaudeException> { call, e -> call.respond(HttpStatusCode.BadGateway, ErrorBody(e.message ?: "Claude error")) }
            exception<Throwable> { call, e -> call.respond(HttpStatusCode.InternalServerError, ErrorBody("${e::class.simpleName}: ${e.message}")) }
        }
        routing {
            get("/health") { call.respond(mapOf("ok" to "true", "connector" to (publicUrl != null).toString())) }
            post("/chat") {
                val req = call.receive<ChatRequest>()
                val answer = when (req.mode) {
                    "connector" -> connector?.answer(req.text)
                        ?: return@post call.respond(HttpStatusCode.BadRequest, ErrorBody("Connector mode needs MCP_PUBLIC_URL"))
                    else -> agent.answer(req.text)
                }
                call.respond(answer)
            }
        }
    }.start(wait = true)
}

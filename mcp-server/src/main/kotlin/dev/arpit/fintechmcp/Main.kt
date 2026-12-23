package dev.arpit.fintechmcp

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respond
import io.modelcontextprotocol.kotlin.sdk.server.StdioServerTransport
import io.modelcontextprotocol.kotlin.sdk.server.mcpStatelessStreamableHttp
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.io.asSink
import kotlinx.io.asSource
import kotlinx.io.buffered

/**
 * One jar, two transports:
 *   java -jar fintech-mcp.jar                 -> stdio (Claude Desktop, Claude Code, Cursor, VS Code)
 *   java -jar fintech-mcp.jar --http 3001     -> Streamable HTTP at http://127.0.0.1:3001/mcp
 * In HTTP mode, set MCP_TOKEN to require "Authorization: Bearer <token>" on every request.
 */
fun main(args: Array<String>) {
    val httpPort = args.indexOf("--http").takeIf { it >= 0 }?.let { args.getOrNull(it + 1)?.toIntOrNull() ?: 3001 }
    if (httpPort == null) runStdio() else runHttp(httpPort, System.getenv("MCP_TOKEN")?.takeIf { it.isNotBlank() })
}

private fun runStdio(): Unit = runBlocking {
    val transport = StdioServerTransport(
        input = System.`in`.asSource().buffered(),
        output = System.out.asSink().buffered(),
    )
    val session = buildServer().createSession(transport)
    val done = Job()
    session.onClose { done.complete() }
    done.join()
}

private fun runHttp(port: Int, token: String?) {
    System.err.println("fintech-mcp: HTTP on http://127.0.0.1:$port/mcp (auth: ${if (token != null) "bearer token" else "none, localhost only"})")
    embeddedServer(CIO, host = "127.0.0.1", port = port) { fintechMcp(token) }.start(wait = true)
}

/** The HTTP app on its own, so tests can run it on a free port. */
internal fun Application.fintechMcp(token: String?) {
    if (token != null) {
        intercept(ApplicationCallPipeline.Plugins) {
            if (call.request.headers[HttpHeaders.Authorization] != "Bearer $token") {
                call.respond(HttpStatusCode.Unauthorized)
                finish()
            }
        }
    }
    // Stateless: one endpoint serves both the 2026-07-28 protocol and older clients that still
    // send `initialize`. No sessions are kept, so any instance can answer any request.
    // Behind a tunnel the Host header is the public hostname, so the localhost-only
    // DNS-rebinding check is replaced by the bearer token.
    mcpStatelessStreamableHttp(enableDnsRebindingProtection = token == null) { buildServer() }
}

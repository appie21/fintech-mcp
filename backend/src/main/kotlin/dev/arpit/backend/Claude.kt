package dev.arpit.backend

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Minimal Claude Messages API client over plain HTTPS. The key never leaves the server. */
class ClaudeApi(
    private val http: HttpClient,
    private val apiKey: String,
    val model: String,
) {
    suspend fun messages(body: JsonObject, beta: String? = null): JsonObject {
        val response = http.post("https://api.anthropic.com/v1/messages") {
            header("x-api-key", apiKey)
            header("anthropic-version", "2023-06-01")
            beta?.let { header("anthropic-beta", it) }
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) throw ClaudeException(response.status.value, text)
        return Json.parseToJsonElement(text).jsonObject
    }
}

class ClaudeException(val status: Int, val body: String) : RuntimeException("Claude API $status: $body")

// ---- small helpers over the Messages API wire format ----

fun userText(text: String) = buildJsonObject {
    put("role", "user")
    put("content", text)
}

fun userBlocks(blocks: List<JsonObject>) = buildJsonObject {
    put("role", "user")
    put("content", JsonArray(blocks))
}

fun assistantOf(response: JsonObject) = buildJsonObject {
    put("role", "assistant")
    put("content", response.getValue("content"))
}

fun toolResult(toolUseId: String, text: String, isError: Boolean) = buildJsonObject {
    put("type", "tool_result")
    put("tool_use_id", toolUseId)
    put("content", text)
    put("is_error", isError)
}

val JsonObject.stopReason: String? get() = this["stop_reason"]?.jsonPrimitive?.content

val JsonObject.blocks: List<JsonObject> get() = this["content"]?.jsonArray?.map { it.jsonObject }.orEmpty()

fun JsonObject.text(): String =
    blocks.filter { it.type == "text" }.joinToString("\n") { it.getValue("text").jsonPrimitive.content }.trim()

val JsonObject.type: String? get() = this["type"]?.jsonPrimitive?.content

fun jsonArrayOf(items: List<JsonElement>) = buildJsonArray { items.forEach { add(it) } }

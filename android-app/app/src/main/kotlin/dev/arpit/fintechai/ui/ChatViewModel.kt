package dev.arpit.fintechai.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.arpit.fintechai.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable data class ChatRequest(val text: String, val mode: String)
@Serializable data class ToolCall(val name: String, val input: String, val output: String, val isError: Boolean = false)
@Serializable data class ChatAnswer(val answer: String, val mode: String, val toolCalls: List<ToolCall>, val steps: Int)

sealed interface Msg {
    data class User(val text: String) : Msg
    data class Bot(val text: String, val toolCalls: List<ToolCall> = emptyList(), val mode: String = "") : Msg
    data class Failure(val text: String) : Msg
}

data class ChatState(
    val messages: List<Msg> = emptyList(),
    val loading: Boolean = false,
    val connectorMode: Boolean = false,
)

/** The app knows nothing about MCP or Claude: it calls one backend endpoint. */
class ChatViewModel(
    private val api: ChatApi = HttpChatApi(BuildConfig.BACKEND_URL),
) : ViewModel() {
    private val _state = MutableStateFlow(ChatState())
    val state = _state.asStateFlow()

    fun toggleMode() = _state.update { it.copy(connectorMode = !it.connectorMode) }

    fun send(text: String) {
        if (text.isBlank() || _state.value.loading) return
        val mode = if (_state.value.connectorMode) "connector" else "agent"
        _state.update { it.copy(messages = it.messages + Msg.User(text), loading = true) }
        viewModelScope.launch {
            val reply = runCatching { api.chat(ChatRequest(text, mode)) }.fold(
                onSuccess = { Msg.Bot(it.answer, it.toolCalls, it.mode) },
                onFailure = { Msg.Failure("Couldn't reach the assistant: ${it.message}") },
            )
            _state.update { it.copy(messages = it.messages + reply, loading = false) }
        }
    }
}

interface ChatApi {
    suspend fun chat(request: ChatRequest): ChatAnswer
}

class HttpChatApi(private val baseUrl: String) : ChatApi {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun chat(request: ChatRequest): ChatAnswer = withContext(Dispatchers.IO) {
        val conn = URL("$baseUrl/chat").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 120_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(json.encodeToString(ChatRequest.serializer(), request).toByteArray()) }
            val ok = conn.responseCode in 200..299
            val body = (if (ok) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (!ok) error("HTTP ${conn.responseCode} $body")
            json.decodeFromString(ChatAnswer.serializer(), body)
        } finally {
            conn.disconnect()
        }
    }
}

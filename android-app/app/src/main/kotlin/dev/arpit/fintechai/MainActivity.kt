package dev.arpit.fintechai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.arpit.fintechai.ui.ChatViewModel
import dev.arpit.fintechai.ui.Msg
import dev.arpit.fintechmcp.domain.EmiCalculator

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF0B4F8A), secondary = Color(0xFFC1121F))) {
                Surface(Modifier.fillMaxSize()) { ChatScreen() }
            }
        }
    }
}

private val samples = listOf(
    "EMI on a 25 lakh home loan at 8.5% for 20 years?",
    "Is AE07 0331 2345 6789 0123 456 a valid IBAN?",
    "Check UPI arpit.b@okhdfcbank and IFSC HDFC1001234",
)

@Composable
fun ChatScreen(vm: ChatViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Fintech AI", style = MaterialTheme.typography.headlineSmall)
                Text(
                    if (state.connectorMode) "Claude API connector → public MCP" else "Backend agent → MCP tools",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text("Connector", fontSize = 13.sp)
            Spacer(Modifier.width(6.dp))
            Switch(checked = state.connectorMode, onCheckedChange = { vm.toggleMode() })
        }

        // Offline: the shared domain module running inside the app, no network.
        val offline = remember { EmiCalculator.calculate(2_500_000.0, 8.5, 240).getOrNull()?.monthlyEmi }
        Text(
            "Offline check (shared :domain): ₹25L @ 8.5% × 240m = ₹$offline / month",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(vertical = 6.dp),
        )

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.messages.isEmpty()) {
                items(samples) { s ->
                    Card(onClick = { vm.send(s) }, modifier = Modifier.fillMaxWidth()) {
                        Text(s, Modifier.padding(12.dp))
                    }
                }
            }
            items(state.messages) { MessageBubble(it) }
            if (state.loading) item { CircularProgressIndicator(Modifier.padding(8.dp)) }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                modifier = Modifier.weight(1f), placeholder = { Text("Ask about EMI, IBAN, IFSC, UPI") },
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { vm.send(input); input = "" }, enabled = !state.loading) { Text("Send") }
        }
    }
}

@Composable
private fun MessageBubble(msg: Msg) {
    val (text, mine, bg) = when (msg) {
        is Msg.User -> Triple(msg.text, true, MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
        is Msg.Bot -> Triple(msg.text, false, Color(0xFFF2F4F7))
        is Msg.Failure -> Triple(msg.text, false, Color(0xFFFDECEC))
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier.widthIn(max = 320.dp).background(bg, RoundedCornerShape(12.dp)).padding(10.dp),
        ) {
            Text(text)
            if (msg is Msg.Bot && msg.toolCalls.isNotEmpty()) {
                msg.toolCalls.forEach { c ->
                    Text(
                        "⚙ ${c.name}(${c.input}) → ${c.output}",
                        fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                        color = if (c.isError) MaterialTheme.colorScheme.secondary else Color(0xFF555C6B),
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Text("via ${msg.mode}", fontSize = 11.sp, color = Color(0xFF555C6B))
            }
        }
    }
}

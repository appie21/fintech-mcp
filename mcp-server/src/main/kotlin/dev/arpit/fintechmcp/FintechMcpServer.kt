package dev.arpit.fintechmcp

import dev.arpit.fintechmcp.domain.EmiCalculator
import dev.arpit.fintechmcp.domain.Validation
import dev.arpit.fintechmcp.domain.Validators
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ReadResourceResult
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.TextResourceContents
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Thin adapter: MCP wire format in, pure domain calls, JSON text out. */
fun buildServer(): Server {
    val server = Server(
        Implementation(name = "fintech-toolkit", version = "0.1.0"),
        ServerOptions(
            capabilities = ServerCapabilities(
                tools = ServerCapabilities.Tools(listChanged = false),
                resources = ServerCapabilities.Resources(listChanged = false, subscribe = false),
            ),
        ),
    )
    server.registerEmiTool()
    server.registerValidator("validate_ifsc", "Validate the format of an Indian IFSC code.", "code", Validators::ifsc)
    server.registerValidator("validate_upi_id", "Validate the format of a UPI VPA (handle@psp).", "vpa", Validators::upiId)
    server.registerValidator("validate_iban", "Validate an IBAN (length + ISO 13616 mod-97 check digits).", "iban", Validators::iban)
    server.registerGlossary()
    return server
}

private val readOnly = ToolAnnotations(readOnlyHint = true, openWorldHint = false, idempotentHint = true)

private fun Server.registerEmiTool() = addTool(
    name = "calculate_emi",
    description = "Monthly EMI, total interest and total payable for a reducing-balance loan.",
    inputSchema = ToolSchema(
        properties = buildJsonObject {
            putJsonObject("principal") { put("type", "number"); put("description", "Loan amount, e.g. 2500000") }
            putJsonObject("annualRatePercent") { put("type", "number"); put("description", "Annual interest rate in %, e.g. 8.5") }
            putJsonObject("tenureMonths") { put("type", "integer"); put("description", "Tenure in months, e.g. 240") }
        },
        required = listOf("principal", "annualRatePercent", "tenureMonths"),
    ),
    toolAnnotations = readOnly,
) { request ->
    val principal = request.number("principal")
    val rate = request.number("annualRatePercent")
    val tenure = request.args?.get("tenureMonths")?.jsonPrimitive?.intOrNull
    if (principal == null || rate == null || tenure == null) {
        return@addTool toolError("principal, annualRatePercent and tenureMonths are required numbers")
    }
    EmiCalculator.calculate(principal, rate, tenure).fold(
        onSuccess = { b ->
            ok(
                buildJsonObject {
                    put("monthlyEmi", b.monthlyEmi.toPlainString())
                    put("totalInterest", b.totalInterest.toPlainString())
                    put("totalPayable", b.totalPayable.toPlainString())
                },
            )
        },
        onFailure = { toolError(it.message ?: "invalid input") },
    )
}

private fun Server.registerValidator(name: String, description: String, param: String, validate: (String) -> Validation) =
    addTool(
        name = name,
        description = description,
        inputSchema = ToolSchema(
            properties = buildJsonObject { putJsonObject(param) { put("type", "string") } },
            required = listOf(param),
        ),
        toolAnnotations = readOnly,
    ) { request ->
        val value = request.args?.get(param)?.jsonPrimitive?.content
            ?: return@addTool toolError("'$param' is required")
        val v = validate(value)
        ok(
            buildJsonObject {
                put("valid", v.valid)
                put("normalized", v.normalized)
                v.reason?.let { put("reason", it) }
            },
        )
    }

private fun Server.registerGlossary() = addResource(
    uri = "fintech://glossary",
    name = "Payments glossary",
    description = "Short definitions of IFSC, UPI, IBAN and EMI for grounding answers.",
    mimeType = "text/markdown",
) { request ->
    ReadResourceResult(contents = listOf(TextResourceContents(text = GLOSSARY, uri = request.uri, mimeType = "text/markdown")))
}

private val CallToolRequest.args: JsonObject? get() = arguments
private fun CallToolRequest.number(key: String): Double? = args?.get(key)?.jsonPrimitive?.doubleOrNull
private fun ok(json: JsonObject) = CallToolResult(content = listOf(TextContent(json.toString())))
private fun toolError(message: String) = CallToolResult(content = listOf(TextContent(message)), isError = true)

private val GLOSSARY = """
    # Payments glossary
    - **IFSC** — 11-char Indian branch code: 4-letter bank, `0`, 6-char branch.
    - **UPI VPA** — virtual payment address `handle@psp`, resolved by the PSP via NPCI.
    - **IBAN** — ISO 13616 account number; validated with mod-97 check digits. Used across UAE/GCC/EU.
    - **EMI** — equated monthly instalment on a reducing-balance loan: `P·r·(1+r)^n / ((1+r)^n − 1)`.
""".trimIndent()

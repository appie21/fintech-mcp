package dev.arpit.fintechai.appfunctions

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import dev.arpit.fintechmcp.domain.EmiCalculator
import dev.arpit.fintechmcp.domain.Validators

/** Monthly instalment and totals, as decimal strings with two places. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class EmiResult(
    /** Monthly EMI. */
    val monthlyEmi: String,
    /** Total interest over the tenure. */
    val totalInterest: String,
    /** Principal plus interest. */
    val totalPayable: String,
)

/** Result of an IBAN check. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class IbanCheck(
    /** True when length and mod-97 check digits are correct. */
    val valid: Boolean,
    /** The IBAN, upper case, grouped in fours when valid. */
    val normalized: String,
    /** Why it is invalid, if it is. */
    val reason: String?,
)

/**
 * The on-device equivalent of the MCP server: same domain code, exposed to agents such as Gemini
 * through AppFunctions instead of over the network. KSP generates FintechAppFunctionService.
 */
@RequiresApi(36)
@AppFunctionServiceEntryPoint(
    serviceName = "FintechAppFunctionService",
    appFunctionXmlFileName = "fintech_app_function_service",
)
abstract class BaseFintechAppFunctionService : AppFunctionService() {

    /**
     * Calculates the monthly EMI, total interest and total payable for a reducing-balance loan.
     *
     * @param principal Loan amount in rupees, e.g. 2500000.
     * @param annualRatePercent Annual interest rate in percent, e.g. 8.5.
     * @param tenureMonths Loan tenure in months, e.g. 240.
     * @return The EMI and totals.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun calculateEmi(principal: Double, annualRatePercent: Double, tenureMonths: Int): EmiResult {
        val b = EmiCalculator.calculate(principal, annualRatePercent, tenureMonths)
            .getOrElse { throw AppFunctionInvalidArgumentException(it.message ?: "Invalid loan inputs") }
        return EmiResult(b.monthlyEmi.toPlainString(), b.totalInterest.toPlainString(), b.totalPayable.toPlainString())
    }

    /**
     * Validates an IBAN: country length and ISO 13616 mod-97 check digits.
     *
     * @param iban The IBAN, with or without spaces.
     * @return Whether it is valid, the normalized form, and a reason if not.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun validateIban(iban: String): IbanCheck {
        val v = Validators.iban(iban)
        return IbanCheck(v.valid, v.normalized, v.reason)
    }
}

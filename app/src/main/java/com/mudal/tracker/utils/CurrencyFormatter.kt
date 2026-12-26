package com.mudal.tracker.utils

import com.mudal.parser.core.bank.BankParserFactory
import com.mudal.tracker.data.preferences.NumberFormatStyle
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Utility object for formatting currency values with multi-currency support
 */
object CurrencyFormatter {

    private val INDIAN_LOCALE = Locale.Builder().setLanguage("en").setRegion("IN").build()
    private val SRI_LANKAN_LOCALE = Locale.Builder().setLanguage("en").setRegion("LK").build()

    /** Western/international digit grouping (1,000,000). */
    private val INTERNATIONAL_LOCALE = Locale.US

    /** Currencies that use Indian lakh/crore grouping under [NumberFormatStyle.AUTO]. */
    private val INDIAN_NOTATION_CURRENCIES = setOf("INR", "NPR", "PKR")

    /**
     * The user's chosen number-format style. A stateless object can't read DataStore,
     * so this @Volatile field is pushed from [com.mudal.tracker.MudalApplication]
     * which collects the preference Flow at startup. Defaults to AUTO (currency-driven).
     */
    @Volatile
    var numberFormatStyle: NumberFormatStyle = NumberFormatStyle.AUTO

    /**
     * The locale that drives digit grouping for [currencyCode], honouring the
     * user's [numberFormatStyle]. AUTO keeps each currency's native grouping
     * (Indian for INR/NPR/PKR, international elsewhere).
     */
    private fun groupingLocale(currencyCode: String?): Locale = when (numberFormatStyle) {
        NumberFormatStyle.INDIAN -> INDIAN_LOCALE
        NumberFormatStyle.INTERNATIONAL -> INTERNATIONAL_LOCALE
        NumberFormatStyle.AUTO ->
            if (currencyCode != null && currencyCode in INDIAN_NOTATION_CURRENCIES) {
                INDIAN_LOCALE
            } else {
                CURRENCY_LOCALES[currencyCode] ?: INTERNATIONAL_LOCALE
            }
    }

    /** Whether to abbreviate large values with Indian L/Cr (vs western K/M). */
    private fun useIndianAbbreviation(currencyCode: String): Boolean = when (numberFormatStyle) {
        NumberFormatStyle.INDIAN -> true
        NumberFormatStyle.INTERNATIONAL -> false
        NumberFormatStyle.AUTO -> currencyCode in INDIAN_NOTATION_CURRENCIES
    }

    /**
     * Currencies whose ISO 4217 minor unit is 3 (three decimal places),
     * e.g. Jordanian Dinar, Kuwaiti Dinar. Used so amounts aren't truncated
     * to 2 decimals on the symbol/fallback display paths.
     */
    private val THREE_DECIMAL_CURRENCIES = setOf("JOD", "KWD", "BHD", "OMR")

    /**
     * Currency symbol mapping for display
     */
    private val CURRENCY_SYMBOLS = mapOf(
        "LKR" to "Rs.",
        "USD" to "$",
        "EUR" to "€"
    )

    /**
     * Locale mapping for different currencies
     */
    private val CURRENCY_LOCALES = mapOf(
        "LKR" to SRI_LANKAN_LOCALE,
        "USD" to Locale.US,
        "EUR" to Locale.GERMANY
    )

    /**
     * Currencies whose ISO code is valid (so `Currency.getInstance()` succeeds and
     * the try/catch fallback below never triggers), but whose *locale-derived*
     * symbol collides with another currency's — e.g. `en-LK` can format LKR with a
     * plain "Rs", identical to PKR's symbol, making mixed rupee amounts (as in
     * [formatByCurrency]) indistinguishable. These bypass `NumberFormat`'s
     * currency-instance symbol entirely and always render the explicit
     * [CURRENCY_SYMBOLS] value instead.
     */
    private val EXPLICIT_SYMBOL_CURRENCIES = setOf("LKR")

    /**
     * Formats a BigDecimal amount as currency with the specified currency code
     */
    fun formatCurrency(amount: BigDecimal, currencyCode: String = "LKR"): String {
        if (currencyCode in EXPLICIT_SYMBOL_CURRENCIES) {
            return "${CURRENCY_SYMBOLS[currencyCode]}${formatAmount(amount, currencyCode)}"
        }
        return try {
            val locale = groupingLocale(currencyCode)
            val formatter = NumberFormat.getCurrencyInstance(locale)

            // Set the currency if supported
            try {
                formatter.currency = Currency.getInstance(currencyCode)
            } catch (e: Exception) {
                // If currency not supported, use symbol mapping
                val symbol = CURRENCY_SYMBOLS[currencyCode] ?: currencyCode
                return "$symbol${formatAmount(amount, currencyCode)}"
            }

            // Prefer our own symbol over the platform's so a formatted amount
            // matches the picker / getCurrencySymbol (e.g. LKR renders as "Rs",
            // SGD as "S$" instead of a bare "$"), while keeping the platform's
            // locale-driven grouping and decimals.
            (formatter as? java.text.DecimalFormat)?.let { df ->
                CURRENCY_SYMBOLS[currencyCode]?.let { customSymbol ->
                    val dfs = df.decimalFormatSymbols
                    dfs.currencySymbol = customSymbol
                    df.decimalFormatSymbols = dfs
                }
            }

            // Show consistent decimals when fractional part is non-zero (e.g. .50 instead of .5)
            val maxDecimals = if (currencyCode in THREE_DECIMAL_CURRENCIES) 3 else 2
            val hasFraction = amount.stripTrailingZeros().scale() > 0
            formatter.minimumFractionDigits = if (hasFraction) maxDecimals else 0
            formatter.maximumFractionDigits = maxDecimals
            formatter.format(amount)
        } catch (e: Exception) {
            // Fallback to symbol + amount
            val symbol = CURRENCY_SYMBOLS[currencyCode] ?: currencyCode
            "$symbol${formatAmount(amount, currencyCode)}"
        }
    }

    /**
     * Formats a Double amount as currency with the specified currency code
     */
    fun formatCurrency(amount: Double, currencyCode: String = "LKR"): String {
        return formatCurrency(amount.toBigDecimal(), currencyCode)
    }

    /**
     * Defaults the currency to LKR, which silently mislabels every non-LKR
     * amount. Always pass the amount's own
     * currency. For a total over a possibly-mixed list, bucket with
     * [com.mudal.tracker.utils.sumByCurrency] and render with
     * [formatByCurrency] instead of summing into one figure.
     */
    @Deprecated(
        message = "Money must carry its currency — pass formatCurrency(amount, currencyCode). " +
            "For totals over mixed currencies, use sumByCurrency(...) + formatByCurrency(...).",
        replaceWith = ReplaceWith("formatCurrency(amount, currencyCode)"),
        level = DeprecationLevel.ERROR
    )
    fun formatCurrency(amount: BigDecimal): String {
        return formatCurrency(amount, "LKR")
    }

    /**
     * Defaults the currency to LKR — see the [BigDecimal] overload above. Always
     * pass the amount's own currency.
     */
    @Deprecated(
        message = "Money must carry its currency — pass formatCurrency(amount, currencyCode).",
        replaceWith = ReplaceWith("formatCurrency(amount, currencyCode)"),
        level = DeprecationLevel.ERROR
    )
    fun formatCurrency(amount: Double): String {
        return formatCurrency(amount.toBigDecimal(), "LKR")
    }

    /**
     * Formats a set of per-currency totals. We never sum across currencies (that
     * would be meaningless), so a single-currency total renders as one figure
     * (e.g. "$600") while a mixed set renders each currency's total joined by
     * " · " (e.g. "$600 · Rs. 500"). Zero/empty totals fall back to a single zero
     * in the input's own currency when known, else [fallbackCurrency].
     *
     * [signPrefix] (e.g. "-" or "+") expresses the sign for the whole figure, so
     * the magnitude is rendered absolute — a net-negative sub-total (refunds >
     * charges in one currency) renders "-€200", never "--€200".
     */
    fun formatByCurrency(
        totalsByCurrency: Map<String, Money>,
        signPrefix: String = "",
        fallbackCurrency: String = "LKR"
    ): String {
        val nonZero = totalsByCurrency.values.filter { it.amount.signum() != 0 }
        if (nonZero.isEmpty()) {
            // Keep the symbol right for an all-cancelling single-currency set
            // (e.g. a $300 charge + $300 refund) instead of defaulting to ₹0.
            val currency = totalsByCurrency.keys.firstOrNull() ?: fallbackCurrency
            return Money.zero(currency).format(signPrefix)
        }
        return nonZero
            .sortedByDescending { it.amount.abs() }
            .joinToString(" · ") { Money(it.amount.abs(), it.currency).format(signPrefix) }
    }

    /**
     * Formats just the numeric amount without currency symbol
     */
    private fun formatAmount(amount: BigDecimal, currencyCode: String? = null): String {
        val formatter = NumberFormat.getNumberInstance(groupingLocale(currencyCode))
        val maxDecimals = if (currencyCode != null && currencyCode in THREE_DECIMAL_CURRENCIES) 3 else 2
        val hasFraction = amount.stripTrailingZeros().scale() > 0
        formatter.minimumFractionDigits = if (hasFraction) maxDecimals else 0
        formatter.maximumFractionDigits = maxDecimals
        return formatter.format(amount)
    }

    /**
     * Gets the currency symbol for a given currency code
     */
    fun getCurrencySymbol(currencyCode: String): String {
        return CURRENCY_SYMBOLS[currencyCode] ?: currencyCode
    }

    /**
     * Returns all supported currency codes
     */
    fun getSupportedCurrencies(): List<String> = CURRENCY_SYMBOLS.keys.toList()

    /**
     * Formats large currency values in abbreviated form for chart axes.
     * Uses Indian notation (L/Cr) or Western notation (K/M) per the user's
     * [numberFormatStyle] (AUTO = L/Cr for INR/NPR/PKR, K/M otherwise).
     */
    fun formatAbbreviated(value: Double, currencyCode: String): String {
        val symbol = getCurrencySymbol(currencyCode)
        val absValue = kotlin.math.abs(value)
        val useIndianNotation = useIndianAbbreviation(currencyCode)
        return when {
            useIndianNotation && absValue >= 1_00_00_000 ->
                "${symbol}${String.format("%.1f", absValue / 1_00_00_000)}Cr"
            useIndianNotation && absValue >= 1_00_000 ->
                "${symbol}${String.format("%.1f", absValue / 1_00_000)}L"
            absValue >= 10_000_000 ->
                "${symbol}${String.format("%.1f", absValue / 1_000_000)}M"
            absValue >= 1_000 ->
                "${symbol}${String.format("%.1f", absValue / 1_000)}K"
            absValue > 0 -> "${symbol}${absValue.toInt()}"
            else -> "${symbol}0"
        }
    }

    /**
     * Resolves the effective currency for an account. Manual accounts store the
     * currency the user chose — trust it. SMS-tracked accounts fall back to the bank
     * parser's currency (their stored value may be the INR default even for a non-INR
     * bank). Shared by Account Detail, onboarding, and Settings so the rule stays
     * consistent everywhere.
     */
    fun resolveAccountCurrency(
        sourceType: String?,
        storedCurrency: String,
        bankName: String?
    ): String {
        return if (sourceType == "MANUAL") {
            storedCurrency
        } else {
            getBankBaseCurrency(bankName)
        }
    }

    /**
     * Gets the base currency for a bank using the BankParserFactory
     * Returns INR as default for unknown banks
     */
    fun getBankBaseCurrency(bankName: String?): String {
        if (bankName == null) return "LKR"

        // Try to find a parser that can handle this bank name
        val parser = BankParserFactory.getParserByName(bankName)
        return parser?.getCurrency() ?: "LKR"
    }
}
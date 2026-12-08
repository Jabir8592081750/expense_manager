package com.moneytrack.app.sms

import java.util.Locale

data class ParsedSms(
    val amount: Double,
    val currency: String,
    val isCredit: Boolean,
    val merchant: String,
    val method: String,
    val account: String,
)

/**
 * Heuristic parser for bank transaction SMS (tuned for UAE banks such as Emirates NBD,
 * ADCB, FAB, Mashreq, DIB, RAKBANK, ENBD/Liv, plus common Indian/GCC formats).
 * Returns null for OTPs, promotions and anything without a clear amount + debit/credit verb.
 */
object SmsParser {
    private const val CUR = "AED|Dhs?\\.?|DH|USD|EUR|GBP|INR|Rs\\.?|SAR|QAR|OMR|KWD|BHD|PKR|PHP|EGP"
    private const val NUM = "[0-9][0-9,]*(?:\\.[0-9]{1,2})?"
    private val curFirst = Regex("(?i)\\b($CUR)\\s?:?\\s?($NUM)")
    private val numFirst = Regex("(?i)($NUM)\\s?($CUR)(?![A-Za-z])")
    private val skip = Regex(
        "(?i)\\b(otp|one[- ]time|verification code|passcode|do not share|never share|declined|unsuccessful|failed|insufficient|" +
            "will be debited|due date|minimum (amount )?due|statement|offer|win |cashback offer|apply now|pre-approved)\\b",
    )
    private val debitWords = Regex(
        "(?i)\\b(debited|debit(ed)? card .* used|spent|purchase|purchased|paid|payment of|used for|used at|was used|withdrawn|withdrawal|" +
            "deducted|charged|sent|transferred|transfer of|pos|txn of|transaction of|trx of)\\b",
    )
    private val creditWords = Regex("(?i)\\b(credited|received|deposited|deposit of|refund|refunded|salary|reversal|reversed|cash ?back of)\\b")
    private val balanceBefore = Regex("(?i)(avl|avail|available|bal|balance|limit|outstanding|due)[^0-9]{0,15}$")
    private val merchantRx = Regex(
        "(?i)\\b(?:at|to|from|towards|@|in favou?r of)\\s+([A-Za-z0-9&'.*/\\- ]{2,40}?)" +
            "(?=\\s*(?:,|\\.\\s|\\.$|;|\\bon\\b|\\bavl|\\bavailable|\\bref|\\bdated|\\busing|\\bwith|\\bvia|\\bfor\\b|\\bbal|\\bthe\\b|\\bhas\\b|\\bhave\\b|\\bwas\\b|\\bis\\b|\\bis\\b|$))",
    )
    private val accountRx = Regex("(?i)(?:ending(?: with)?|xx+|\\*{2,}|a/c no\\.?|card no\\.?)\\s?:?\\s?(\\d{3,4})")
    private val badMerchant = Regex("(?i)^(your|a/c|ac|acc|account|card|the|you|us|bank|customer|mobile|beneficiary)\\b")

    fun parse(body: String): ParsedSms? {
        val text = body.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (text.length < 15 || skip.containsMatchIn(text)) return null

        val debit = debitWords.find(text)
        val credit = creditWords.find(text)
        if (debit == null && credit == null) return null
        val isCredit = when {
            debit == null -> true
            credit == null -> false
            else -> credit.range.first < debit.range.first
        }

        val amountMatch = findAmount(text) ?: return null
        val (amount, currency) = amountMatch
        if (amount <= 0.0) return null

        val merchant = merchantRx.findAll(text)
            .map { it.groupValues[1].trim().trimEnd('.', '-', '*') }
            .firstOrNull { it.length >= 2 && !badMerchant.containsMatchIn(it) && !it.matches(Regex("[0-9 ,.]+")) }
            ?.let { cleanMerchant(it) } ?: ""

        val lower = text.lowercase(Locale.ROOT)
        val method = when {
            "apple pay" in lower || "samsung pay" in lower || "google pay" in lower || "wallet" in lower -> "Wallet"
            "atm" in lower || "cash withdrawal" in lower -> "Cash"
            "transfer" in lower || "iban" in lower || "remittance" in lower || "beneficiary" in lower -> "Bank transfer"
            "card" in lower || "pos" in lower || "purchase" in lower -> "Card"
            isCredit -> "Bank transfer"
            else -> "Card"
        }
        val account = accountRx.find(text)?.groupValues?.get(1) ?: ""
        return ParsedSms(amount, currency, isCredit, merchant, method, account)
    }

    private fun findAmount(text: String): Pair<Double, String>? {
        data class Hit(val pos: Int, val amount: Double, val cur: String)
        val hits = mutableListOf<Hit>()
        curFirst.findAll(text).forEach { m -> toNum(m.groupValues[2])?.let { hits += Hit(m.range.first, it, m.groupValues[1]) } }
        numFirst.findAll(text).forEach { m -> toNum(m.groupValues[1])?.let { hits += Hit(m.range.first, it, m.groupValues[2]) } }
        return hits.sortedBy { it.pos }
            .firstOrNull { h -> !balanceBefore.containsMatchIn(text.substring(maxOf(0, h.pos - 25), h.pos)) }
            ?.let { it.amount to normalizeCurrency(it.cur) }
    }

    private fun toNum(s: String): Double? = s.replace(",", "").toDoubleOrNull()

    private fun normalizeCurrency(c: String): String {
        val u = c.uppercase(Locale.ROOT).trimEnd('.')
        return when {
            u.startsWith("DH") -> "AED"
            u.startsWith("RS") -> "INR"
            else -> u
        }
    }

    private fun cleanMerchant(m: String): String =
        m.split(' ').filter { it.isNotBlank() }.joinToString(" ") { w ->
            if (w.length <= 3 && w.all { it.isUpperCase() }) w
            else w.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
        }.take(40)
}

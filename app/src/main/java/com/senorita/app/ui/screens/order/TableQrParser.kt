package com.senorita.app.ui.screens.order

sealed interface TableQrParseResult {
    data class Valid(val tableNumber: String) : TableQrParseResult
    data class Invalid(val reason: String) : TableQrParseResult
}

object TableQrParser {
    private val DIRECT_TABLE_CODE_REGEX = Regex("^[A-Z]{1,4}-?\\d{1,3}$")
    private val PREFIXED_TABLE_CODE_REGEX = Regex("^(?:[A-Z]{1,4}-?)?\\d{1,3}$")
    private val PREFIXED_SENORITA_REGEX = Regex(
        pattern = "^SENORITA\\s*[:|/]\\s*(?:(?:TABLE|MEJA)\\s*[:|/]\\s*)?([A-Za-z0-9-]{1,12})$",
        option = RegexOption.IGNORE_CASE
    )
    private val LABELLED_TABLE_REGEX = Regex(
        pattern = "^(?:MEJA|TABLE)\\s*[:#\\-\\s]\\s*([A-Za-z0-9-]{1,10})$",
        option = RegexOption.IGNORE_CASE
    )

    fun formatStaticPayload(tableNumber: String): String {
        return "SENORITA:TABLE:${tableNumber.trim().uppercase()}"
    }

    fun parse(rawValue: String?): TableQrParseResult {
        val cleaned = rawValue?.trim().orEmpty()
        if (cleaned.isEmpty()) {
            return TableQrParseResult.Invalid("Kode QR kosong.")
        }

        val lower = cleaned.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("wifi:")) {
            return TableQrParseResult.Invalid("QR bukan kode meja SENORITA.")
        }

        // 1. Official SENORITA static QR format: SENORITA:TABLE:A-01 (or SENORITA:MEJA:A-01, SENORITA|A-01)
        PREFIXED_SENORITA_REGEX.matchEntire(cleaned)?.let { match ->
            val candidate = match.groupValues[1].trim().uppercase()
            return if (candidate.length <= 10 && PREFIXED_TABLE_CODE_REGEX.matches(candidate)) {
                TableQrParseResult.Valid(candidate)
            } else {
                TableQrParseResult.Invalid("Format nomor meja pada QR tidak valid.")
            }
        }

        // 2. Direct labelled table text: "Meja A-01", "TABLE B-01", "Meja 08"
        LABELLED_TABLE_REGEX.matchEntire(cleaned)?.let { match ->
            val candidate = match.groupValues[1].trim().uppercase()
            if (candidate.length <= 10 && PREFIXED_TABLE_CODE_REGEX.matches(candidate)) {
                return TableQrParseResult.Valid(candidate)
            }
        }

        // 3. Direct short table code: "A-01", "B-01", "A12", "VIP-1"
        val upper = cleaned.uppercase()
        if (upper.length <= 10 && DIRECT_TABLE_CODE_REGEX.matches(upper)) {
            return TableQrParseResult.Valid(upper)
        }

        return TableQrParseResult.Invalid("QR bukan kode meja SENORITA.")
    }
}

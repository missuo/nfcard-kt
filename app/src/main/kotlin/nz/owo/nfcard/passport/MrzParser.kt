package nz.owo.nfcard.passport

/**
 * Parses MRZ (Machine Readable Zone) text from passport.
 * TD3 format (passport): 2 lines of 44 characters each.
 *
 * Line 1: P<ISSSURNAME<<GIVEN<NAMES<<<<<<<<<<<<<<<<<<
 * Line 2: DOCNUMBER<CNTYYMMDDSGENDERYYMMDDPERSONAL<<CK
 */
data class MrzResult(
    val documentNumber: String,
    val dateOfBirth: String,   // YYMMDD
    val dateOfExpiry: String,  // YYMMDD
)

object MrzParser {

    private val TD3_LINE2 = Regex("[A-Z0-9<]{44}")
    private val TD3_LINE2_RELAXED = Regex("[A-Z0-9<O]{30,44}")

    /**
     * Try to extract MRZ data from OCR text.
     * Returns null if no valid MRZ found.
     */
    fun parse(ocrText: String): MrzResult? {
        val cleaned = ocrText.uppercase()
            .replace("«", "<")
            .replace(" ", "")

        val lines = cleaned.lines()
            .map { it.trim() }
            .filter { it.length >= 30 }

        // Find the second line of TD3 MRZ (starts with document number, not "P<")
        for (line in lines) {
            val padded = line.padEnd(44, '<')
            if (padded.length >= 44 && !padded.startsWith("P<") && !padded.startsWith("P0")) {
                val result = parseTD3Line2(padded)
                if (result != null) return result
            }
        }

        return null
    }

    private fun parseTD3Line2(line: String): MrzResult? {
        try {
            // Positions in TD3 line 2:
            // 0-8: Document number (9 chars)
            // 9: Check digit
            // 10-12: Nationality
            // 13-18: Date of birth YYMMDD
            // 19: Check digit
            // 20: Gender
            // 21-26: Date of expiry YYMMDD
            // 27-41: Personal number + check digit
            // 42-43: Overall check digits

            val docNumber = line.substring(0, 9).replace("<", "").trim()
            if (docNumber.isEmpty()) return null

            val dob = line.substring(13, 19)
            if (!isValidDate(dob)) return null

            val expiry = line.substring(21, 27)
            if (!isValidDate(expiry)) return null

            return MrzResult(
                documentNumber = docNumber,
                dateOfBirth = dob,
                dateOfExpiry = expiry,
            )
        } catch (e: Exception) {
            return null
        }
    }

    private fun isValidDate(yymmdd: String): Boolean {
        if (yymmdd.length != 6) return false
        if (!yymmdd.all { it.isDigit() }) return false
        val mm = yymmdd.substring(2, 4).toIntOrNull() ?: return false
        val dd = yymmdd.substring(4, 6).toIntOrNull() ?: return false
        return mm in 1..12 && dd in 1..31
    }
}

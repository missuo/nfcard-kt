package nz.owo.nfcard.passport

/**
 * Parses MRZ (Machine Readable Zone) text from passport.
 * TD3 format (passport): 2 lines of 44 characters each.
 *
 * Line 1: P<ISSSURNAME<<GIVEN<NAMES<<<<<<<<<<<<<<<<<<
 * Line 2: DOCNUMBER#CNTDOB#GENDEREXP#PERSONAL######CK
 *          0-------89 1013-189 2021-269 27------4142-43
 */
data class MrzResult(
    val documentNumber: String,
    val dateOfBirth: String,   // YYMMDD
    val dateOfExpiry: String,  // YYMMDD
)

object MrzParser {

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
            val docNumberRaw = line.substring(0, 9)
            val docCheckDigit = line[9]
            val dob = line.substring(13, 19)
            val dobCheckDigit = line[19]
            val expiry = line.substring(21, 27)
            val expiryCheckDigit = line[27]

            val docNumber = docNumberRaw.replace("<", "").trim()
            if (docNumber.isEmpty()) return null
            if (!isValidDate(dob)) return null
            if (!isValidDate(expiry)) return null

            // Verify check digits (ICAO 9303 Part 3)
            if (!verifyCheckDigit(docNumberRaw, docCheckDigit)) return null
            if (!verifyCheckDigit(dob, dobCheckDigit)) return null
            if (!verifyCheckDigit(expiry, expiryCheckDigit)) return null

            return MrzResult(
                documentNumber = docNumber,
                dateOfBirth = dob,
                dateOfExpiry = expiry,
            )
        } catch (e: Exception) {
            return null
        }
    }

    /**
     * ICAO 9303 check digit calculation.
     * Each character is assigned a value, multiplied by weights 7, 3, 1 cyclically,
     * summed, and the result mod 10 must equal the check digit.
     */
    private fun verifyCheckDigit(data: String, check: Char): Boolean {
        if (!check.isDigit()) return false
        val weights = intArrayOf(7, 3, 1)
        var sum = 0
        for (i in data.indices) {
            val value = charValue(data[i])
            if (value < 0) return false
            sum += value * weights[i % 3]
        }
        return (sum % 10) == (check - '0')
    }

    private fun charValue(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'A'..'Z' -> c - 'A' + 10
        '<' -> 0
        else -> -1
    }

    private fun isValidDate(yymmdd: String): Boolean {
        if (yymmdd.length != 6) return false
        if (!yymmdd.all { it.isDigit() }) return false
        val mm = yymmdd.substring(2, 4).toIntOrNull() ?: return false
        val dd = yymmdd.substring(4, 6).toIntOrNull() ?: return false
        return mm in 1..12 && dd in 1..31
    }
}

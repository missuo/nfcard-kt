package nz.owo.nfcard.passport

/**
 * The name to show for a passport.
 *
 * Passports only separate the surname from the given names. Middle names and patronymics
 * are part of the given names, and nothing marks where they start.
 */
data class PassportName(
    val surname: String,
    val givenNames: String,
    /** The name was cut to fit the machine-readable zone, and the chip has no longer version. */
    val mayBeTruncated: Boolean = false,
    /** The name comes from the optional full name in DG11, not from the machine-readable zone. */
    val isFromFullName: Boolean = false,
) {
    /** Too long to sit beside the photo without breaking words or taking many lines. */
    val isLong: Boolean
        get() = surname.length + givenNames.length > 30 ||
            surname.split(' ').any { it.length > 11 } ||
            givenNames.split(' ').any { it.length > 15 }

    override fun toString(): String =
        listOf(surname, givenNames).filter { it.isNotEmpty() }.joinToString(", ")

    companion object {
        private const val PASSPORT_NAME_LENGTH = 39
        private const val ID_CARD_NAME_LENGTH = 30
        private const val SEPARATOR_LENGTH = 2

        fun of(documentType: String, surname: String, givenNames: String, fullName: String): PassportName {
            if (surname.isEmpty() && givenNames.isEmpty()) {
                return PassportName(fullName, "", isFromFullName = fullName.isNotEmpty())
            }

            // A name that fills its field up to the last character may have been cut
            val capacity = if (documentType.startsWith("P")) PASSPORT_NAME_LENGTH else ID_CARD_NAME_LENGTH
            val used = surname.length + if (givenNames.isEmpty()) 0 else SEPARATOR_LENGTH + givenNames.length
            if (used < capacity) return PassportName(surname, givenNames)

            // DG11 can also hold the name in another script, which is no help if it is shorter
            if (fullName.length <= "$surname $givenNames".trim().length) {
                return PassportName(surname, givenNames, mayBeTruncated = true)
            }
            return if (fullName.startsWith("$surname ", ignoreCase = true)) {
                PassportName(
                    surname = fullName.take(surname.length),
                    givenNames = fullName.drop(surname.length).trim(' ', ','),
                    isFromFullName = true,
                )
            } else {
                PassportName(fullName, "", isFromFullName = true)
            }
        }
    }
}

val PassportData.name: PassportName
    get() = PassportName.of(documentType, surname, givenNames, fullName)

package nz.owo.nfcard.passport

import org.jmrtd.lds.icao.MRZInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PassportNameTest {

    /** Parses the 39-character name field of a passport, as the reader does. */
    private fun read(nameField: String, fullName: String = ""): PassportName {
        val line1 = "P<UTO$nameField".padEnd(44, '<').take(44)
        val mrz = MRZInfo(line1 + "L898902C36UTO7408122F1204159ZE184226B<<<<<10")
        return PassportName.of(
            documentType = mrz.documentCode.trim(),
            surname = mrz.primaryIdentifier.trim(),
            givenNames = mrz.secondaryIdentifierComponents.joinToString(" ").trim(),
            fullName = fullName,
        )
    }

    @Test
    fun middleNamesStayWithTheGivenNames() {
        assertEquals(PassportName("SMITH", "JOHN MICHAEL"), read("SMITH<<JOHN<MICHAEL"))
        assertEquals(PassportName("IVANOV", "IVAN IVANOVICH"), read("IVANOV<<IVAN<IVANOVICH"))
        assertEquals("GARCIA LOPEZ, MARIA DEL CARMEN", read("GARCIA<LOPEZ<<MARIA<DEL<CARMEN").toString())
    }

    @Test
    fun singleNameHasNoComma() {
        assertEquals("SUKARNO", read("SUKARNO").toString())
    }

    @Test
    fun longNamesAreMarkedOnlyWhenTheFieldIsFull() {
        val full = read("PAPANDROPOULOUSLONGNAME<<JONATHONTREVORALEX")
        assertEquals("JONATHONTREVOR", full.givenNames)
        assertTrue(full.mayBeTruncated)
        assertTrue(full.isLong)

        val oneShort = read("PAPANDROPOULOUSLONGNAME<<JONATHONTREVO")
        assertFalse(oneShort.mayBeTruncated)
        assertTrue(oneShort.isLong)
    }

    @Test
    fun fullNameReplacesATruncatedOne() {
        val field = "PAPANDROPOULOUSLONGNAME<<JONATHONTREVORALEX"
        assertEquals(
            PassportName("Papandropoulouslongname", "Jonathontrevoralex", isFromFullName = true),
            read(field, "Papandropoulouslongname Jonathontrevoralex"),
        )
        // Given names first: show it as it is
        assertEquals(
            "Jonathontrevoralex Papandropoulouslongname",
            read(field, "Jonathontrevoralex Papandropoulouslongname").toString(),
        )
        // A shorter name in another script does not help
        assertTrue(read(field, "Παπανδρόπουλος").mayBeTruncated)
    }

    @Test
    fun fullNameIsIgnoredWhenNothingWasCut() {
        assertEquals(PassportName("ZHANG", "SAN"), read("ZHANG<<SAN", "张三"))
    }
}

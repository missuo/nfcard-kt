package nz.owo.nfcard.history

import nz.owo.nfcard.passport.CertificateCheck
import nz.owo.nfcard.passport.CertificateIssue
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator

class HistoryCryptoAndStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testCipher(): HistoryCipher {
        val keyGen = KeyGenerator.getInstance("AES").apply { init(256) }
        return AesGcmCipher(keyGen.generateKey())
    }

    @Test
    fun aesGcmRoundTripsAndUsesFreshIv() {
        val cipher = testCipher()
        val plaintext = "SENSITIVE_PASSPORT_E12345678_ZHANG_SAN".toByteArray(Charsets.UTF_8)

        val c1 = cipher.encrypt(plaintext)
        val c2 = cipher.encrypt(plaintext)

        assertFalse(c1.contentEquals(c2))
        assertArrayEquals(plaintext, cipher.decrypt(c1))
        assertArrayEquals(plaintext, cipher.decrypt(c2))
    }

    @Test
    fun aesGcmRejectsTamperedOrTruncatedPayloads() {
        val cipher = testCipher()
        val ciphertext = cipher.encrypt("hello secret world".toByteArray())

        // Flip a bit in the encrypted body
        val tamperedBody = ciphertext.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0x01).toByte() }
        assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(tamperedBody) }

        // Flip a bit in the IV
        val tamperedIv = ciphertext.copyOf().also { it[3] = (it[3].toInt() xor 0x80).toByte() }
        assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(tamperedIv) }

        // Wrong version header
        val badVersion = ciphertext.copyOf().also { it[0] = 99 }
        assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(badVersion) }

        // Truncated payload
        assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(ByteArray(10)) }
    }

    @Test
    fun codecRoundTripsIndexAndAllDetailTypes() {
        val entries = listOf(
            HistoryEntry(
                id = "card-1",
                timestamp = 1700000001000L,
                kind = HistoryKind.CARD,
                title = "Shenzhen Tong",
                subtitle = "328012345",
                badge = "54.20 CNY",
            ),
            HistoryEntry(
                id = "passport-1",
                timestamp = 1700000002000L,
                kind = HistoryKind.PASSPORT,
                title = "ZHANG, SAN",
                subtitle = "E12345678",
                badge = "CHN",
                certStatus = CertificateStatus.AFFECTED,
            ),
            HistoryEntry(
                id = "passport-2",
                timestamp = 1700000003000L,
                kind = HistoryKind.PASSPORT,
                title = "DOE, JANE",
                subtitle = "P98765432",
                badge = "NZL",
                certStatus = CertificateStatus.OK,
            ),
        )
        assertEquals(entries, HistoryCodec.decodeIndex(HistoryCodec.encodeIndex(entries)))

        val cardDetail = HistoryDetail.CardDetail(
            applications = listOf(
                CardApplicationSnapshot(
                    name = "Shenzhen Tong",
                    primaryBalances = listOf(
                        CardBalance("Balance", "54.20", "CNY", accessDenied = false),
                        CardBalance("E-Cash", "Access denied", "", accessDenied = true),
                    ),
                    metadata = listOf(
                        CardField("Serial", "328012345"),
                        CardField("Validity", "2020.01.01 - 2030.01.01"),
                    ),
                    logs = listOf("2026.12.28 08:30 -3.00 [000123456789]"),
                )
            ),
            plainText = "Shenzhen Tong\nBalance: 54.20 CNY",
        )
        assertEquals(cardDetail, HistoryCodec.decodeDetail(HistoryCodec.encodeDetail(cardDetail)))

        val passportDetail = HistoryDetail.PassportDetail(
            PassportRecord(
                documentType = "PO",
                documentNumber = "E12345678",
                surname = "ZHANG",
                givenNames = "SAN",
                nationality = "CHN",
                gender = "M",
                dateOfBirth = "1995-05-12",
                dateOfExpiry = "2032-05-11",
                issuingState = "CHN",
                personalNumber = "11010119950512001X",
                photoBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4),
                signatureBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 5, 6),
                fullName = "ZHANG SAN",
                placeOfBirth = "BEIJING",
                permanentAddress = "1 CHANGAN AVE",
                telephone = "+8613800138000",
                profession = "ENGINEER",
                issuingAuthority = "NIA CHINA",
                dateOfIssue = "2022-05-12",
                endorsements = "NONE",
                optionalDetails = "EXTRA",
                personsToNotify = "LI SI",
                certificateCheck = CertificateCheck(
                    serialNumber = "35DC5A6EC7F04FBC",
                    subject = "CN=DS001,C=CN",
                    issues = setOf(CertificateIssue.REVOKED, CertificateIssue.CLOSE_PRIMES),
                ),
            )
        )
        assertEquals(passportDetail, HistoryCodec.decodeDetail(HistoryCodec.encodeDetail(passportDetail)))

        val legacy = HistoryDetail.LegacyText("Legacy card plain text")
        assertEquals(legacy, HistoryCodec.decodeDetail(HistoryCodec.encodeDetail(legacy)))
    }

    @Test
    fun encryptedStoreProtectsAllDataOnDiskAndSupportsPassportAndCardLifecycle() {
        val dir = tempFolder.newFolder("enc_history")
        val cipher = testCipher()
        val store = EncryptedHistoryStore(dir, cipher, maxEntries = 3)

        val secretMarker = "UNIQUE_SECRET_PASSPORT_NUMBER_E99887766"
        val secretSurname = "SUPERSECRETNAME"
        val fakePhoto = "RAW_JPEG_MARKER_BYTE_PATTERN_12345".toByteArray()

        val passportEntry = HistoryEntry(
            id = "p-1",
            timestamp = 1000L,
            kind = HistoryKind.PASSPORT,
            title = "$secretSurname, ALICE",
            subtitle = secretMarker,
            badge = "CHN",
            certStatus = CertificateStatus.OK,
        )
        val passportDetail = HistoryDetail.PassportDetail(
            PassportRecord(
                documentType = "PO",
                documentNumber = secretMarker,
                surname = secretSurname,
                givenNames = "ALICE",
                nationality = "CHN",
                gender = "F",
                dateOfBirth = "1998-03-14",
                dateOfExpiry = "2033-03-13",
                issuingState = "CHN",
                photoBytes = fakePhoto,
                certificateCheck = CertificateCheck("AABBCC", "CN=CleanDS,C=CN", emptySet()),
            )
        )
        store.saveEntry(passportEntry, passportDetail)

        val cardEntry = HistoryEntry(
            id = "c-1",
            timestamp = 2000L,
            kind = HistoryKind.CARD,
            title = "Beijing Municipal Card",
            subtitle = "1000751012345678",
            badge = "42.50 CNY",
        )
        val cardDetail = HistoryDetail.CardDetail(
            applications = listOf(
                CardApplicationSnapshot(
                    name = "Beijing Municipal Card",
                    primaryBalances = listOf(CardBalance("Balance", "42.50", "CNY")),
                    metadata = listOf(CardField("Serial", "1000751012345678")),
                    logs = emptyList(),
                )
            ),
            plainText = "Beijing Municipal Card\nSerial: 1000751012345678",
        )
        store.saveEntry(cardEntry, cardDetail)

        // Verify NO plaintext leaks in any file on disk
        val allFiles = dir.walkTopDown().filter { it.isFile }.toList()
        assertTrue("Expected encrypted files on disk", allFiles.size >= 3)
        for (file in allFiles) {
            val raw = file.readBytes()
            val asString = String(raw, Charsets.ISO_8859_1)
            assertFalse("Plaintext doc number leaked in ${file.name}", secretMarker in asString)
            assertFalse("Plaintext surname leaked in ${file.name}", secretSurname in asString)
            assertFalse("Plaintext card serial leaked in ${file.name}", "1000751012345678" in asString)
            assertFalse("Plaintext photo leaked in ${file.name}", "RAW_JPEG_MARKER" in asString)
        }

        // Verify newest-first order and decrypted detail round-trip
        val loaded = store.load()
        assertEquals(listOf("c-1", "p-1"), loaded.map { it.id })
        assertEquals(cardDetail, store.loadDetail(loaded[0]))
        assertEquals(passportDetail, store.loadDetail(loaded[1]))

        // Save 2 more entries to exceed maxEntries = 3 -> p-1 should be evicted along with its blob
        store.saveEntry(
            HistoryEntry("c-2", 3000L, HistoryKind.CARD, "Suica", "0101", "1200 JPY"),
            HistoryDetail.LegacyText("Suica"),
        )
        store.saveEntry(
            HistoryEntry("c-3", 4000L, HistoryKind.CARD, "Octopus", "0202", "80.00 HKD"),
            HistoryDetail.LegacyText("Octopus"),
        )
        assertEquals(listOf("c-3", "c-2", "c-1"), store.load().map { it.id })
        assertFalse(File(File(dir, "blobs"), "p-1.enc").exists())

        // Single delete removes entry and blob
        val afterDelete = store.delete("c-2")
        assertEquals(listOf("c-3", "c-1"), afterDelete.map { it.id })
        assertFalse(File(File(dir, "blobs"), "c-2.enc").exists())

        // Clear removes everything
        store.clear()
        assertTrue(store.load().isEmpty())
        assertEquals(0, dir.walkTopDown().filter { it.isFile }.count())
    }

    @Test
    fun legacyMigrationEncryptsPlaintextAndDifferentKeyCannotDecrypt() {
        val dir = tempFolder.newFolder("legacy_enc")
        val cipher1 = testCipher()
        val cipher2 = testCipher()

        val store1 = EncryptedHistoryStore(dir, cipher1)
        store1.importLegacyEntries(
            listOf(
                HistoryEntry("leg-1", 100L, HistoryKind.CARD, "Shanghai Card", "111", "10.00 CNY", plainText = "OLD_TEXT_1"),
                HistoryEntry("leg-2", 200L, HistoryKind.CARD, "Lingnan Pass", "222", "20.00 CNY", plainText = "OLD_TEXT_2"),
            )
        )

        val migrated = store1.load()
        assertEquals(listOf("leg-2", "leg-1"), migrated.map { it.id })
        assertEquals(HistoryDetail.LegacyText("OLD_TEXT_2"), store1.loadDetail(migrated[0]))
        assertNotEquals(migrated[0].id, migrated[1].id)

        // Store opened with a different AES key cannot decrypt and fails safely
        val storeWrongKey = EncryptedHistoryStore(dir, cipher2)
        assertTrue(storeWrongKey.load().isEmpty())
        assertNull(storeWrongKey.loadDetail(migrated[0].copy(plainText = "")))
    }
}

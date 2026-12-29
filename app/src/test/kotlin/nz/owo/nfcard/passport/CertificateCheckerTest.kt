package nz.owo.nfcard.passport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.jmrtd.lds.SODFile
import java.math.BigInteger
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

class CertificateCheckerTest {

    // fermat.pem and gcd.pem are the public certificates from github.com/hannob/passportcerts
    private fun load(name: String): List<X509Certificate> =
        javaClass.getResourceAsStream("/$name")!!.use { stream ->
            CertificateFactory.getInstance("X.509").generateCertificates(stream)
                .map { it as X509Certificate }
        }

    @Test
    fun detectsAllClosePrimeCertificates() {
        val certificates = load("fermat.pem")
        assertEquals(20, certificates.size)
        certificates.forEach {
            assertEquals(
                setOf(CertificateIssue.REVOKED, CertificateIssue.CLOSE_PRIMES),
                CertificateChecker.check(it).issues,
            )
        }
    }

    @Test
    fun detectsAllSharedPrimeCertificates() {
        val certificates = load("gcd.pem")
        assertEquals(38, certificates.size)
        certificates.forEach {
            assertEquals(
                setOf(CertificateIssue.REVOKED, CertificateIssue.SHARED_PRIME),
                CertificateChecker.check(it).issues,
            )
        }
    }

    @Test
    fun acceptsUnaffectedCertificates() {
        (load("clean-rsa.pem") + load("clean-ec.pem")).forEach {
            assertFalse(CertificateChecker.check(it).isAffected)
        }
    }

    @Test
    fun reportsAffectedCertificateAmongSeveral() {
        val result = CertificateChecker.check(load("clean-rsa.pem") + load("fermat.pem").first())
        assertTrue(result!!.isAffected)
        assertEquals("35DC5A6EC7F04FBC", result.serialNumber)
        assertNull(CertificateChecker.check(emptyList()))
    }

    @Test
    fun findsCertificateInsideSecurityObject() {
        val hashes = mapOf(1 to ByteArray(32), 2 to ByteArray(32))
        val encoded = SODFile(
            "SHA-256", "SHA256withRSA", hashes, ByteArray(256), load("gcd.pem").first(),
        ).encoded
        val parsed = SODFile(encoded.inputStream())
        assertTrue(CertificateChecker.check(parsed.docSigningCertificates)!!.isAffected)
    }

    @Test
    fun embeddedDataIsComplete() {
        assertEquals(60, WeakCertificateData.revokedChinaSerials.size)
        assertFalse(CertificateChecker.hasClosePrimes(BigInteger.valueOf(3L * 1_000_003L)))
    }
}

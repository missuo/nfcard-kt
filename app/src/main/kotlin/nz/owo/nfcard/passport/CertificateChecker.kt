package nz.owo.nfcard.passport

import java.math.BigInteger
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import javax.security.auth.x500.X500Principal

enum class CertificateIssue {
    /** On the list of revoked certificates. */
    REVOKED,

    /** The RSA primes are so close together that the key can be factored (Fermat). */
    CLOSE_PRIMES,

    /** The RSA key shares a prime with other disclosed keys. */
    SHARED_PRIME,
}

data class CertificateCheck(
    val serialNumber: String,
    val subject: String,
    val issues: Set<CertificateIssue>,
) {
    val isAffected: Boolean get() = issues.isNotEmpty()
}

/**
 * Checks a Document Signer certificate for the weak RSA keys disclosed in December 2026:
 * https://blog.hboeck.de/archives/911-Insecure-RSA-Keys-in-Chinas-Passport-issuing-certificates.html
 *
 * This runs offline, and it does not verify that the passport itself is authentic.
 */
object CertificateChecker {

    // All disclosed keys are factored at the first step; the margin covers slightly wider gaps.
    private const val FERMAT_STEPS = 100

    private val CHINA = Regex("(^|,)C=CN(,|$)", RegexOption.IGNORE_CASE)

    /** Returns the affected certificate if there is one, otherwise the first; null if empty. */
    fun check(certificates: List<X509Certificate>): CertificateCheck? {
        val checks = certificates.map(::check)
        return checks.firstOrNull { it.isAffected } ?: checks.firstOrNull()
    }

    fun check(certificate: X509Certificate): CertificateCheck {
        val issues = mutableSetOf<CertificateIssue>()
        val issuer = certificate.issuerX500Principal.getName(X500Principal.RFC2253)
        if (CHINA.containsMatchIn(issuer) &&
            certificate.serialNumber in WeakCertificateData.revokedChinaSerials
        ) {
            issues += CertificateIssue.REVOKED
        }
        (certificate.publicKey as? RSAPublicKey)?.modulus?.let { modulus ->
            if (hasClosePrimes(modulus)) issues += CertificateIssue.CLOSE_PRIMES
            if (modulus.gcd(WeakCertificateData.sharedPrimeProduct) != BigInteger.ONE) {
                issues += CertificateIssue.SHARED_PRIME
            }
        }
        return CertificateCheck(
            serialNumber = certificate.serialNumber.toString(16).uppercase(),
            subject = certificate.subjectX500Principal.getName(X500Principal.RFC2253),
            issues = issues,
        )
    }

    /** Fermat factorization: looks for a, b with n = a^2 - b^2, starting at a = ceil(sqrt(n)). */
    internal fun hasClosePrimes(n: BigInteger): Boolean {
        var a = floorSqrt(n)
        if (a * a < n) a += BigInteger.ONE
        repeat(FERMAT_STEPS) {
            val square = a * a - n
            val b = floorSqrt(square)
            if (b * b == square) return true
            a += BigInteger.ONE
        }
        return false
    }

    // BigInteger.sqrt() needs API 33, so use Newton's method.
    private fun floorSqrt(n: BigInteger): BigInteger {
        if (n.signum() == 0) return n
        var x = BigInteger.ONE.shiftLeft((n.bitLength() + 1) / 2)
        while (true) {
            val next = (x + n / x).shiftRight(1)
            if (next >= x) return x
            x = next
        }
    }
}

package com.counterquote

import com.funkatronics.encoders.Base58
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.LocalDate
import java.time.ZoneOffset

class QuoteCardTest {
    private val key = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val address = Base58.encodeToString(key.public.encoded.takeLast(32).toByteArray())
    private val day = LocalDate.parse("2026-12-11")
    private val midnight = day.atStartOfDay(ZoneOffset.UTC).toEpochSecond()
    private val rate = DailyRate(Fiat.VND, day, midnight, BigDecimal("1506160.753036886"))
    private val card = QuoteCard(address, "Cà phê", BigDecimal("45000"), rate, midnight + 100)
    private val message get() = card.message().encodeToByteArray()

    private fun sign(bytes: ByteArray): ByteArray = Signature.getInstance("Ed25519").run {
        initSign(key.private)
        update(bytes)
        sign()
    }

    @Test fun walletFormatsRoundTrip() {
        val sig = sign(message)
        assertEquals(card.signedByWallet(sig), card.signedByWallet(message + sig))
        assertEquals(card, QuoteCard.verify(card.signedByWallet(sig)))
    }

    @Test fun verifiesThePublishedCoffeeQrAndDetectsAnEditedItem() {
        val original = requireNotNull(javaClass.getResource("/coffee-devnet.txt")).readText(Charsets.UTF_8)
        val verified = QuoteCard.verify(original)
        assertEquals("Coffee at the counter", verified.item)
        assertEquals(29_877_289L, verified.lamports)
        assertEquals(MerchantMatch.MATCH, verified.compareMerchant("E1bLp51UZBY2JyoziBWYMJGDpxmpCUd7cU7txxX6zC7t"))
        assertEquals(MerchantMatch.DIFFERENT, verified.compareMerchant("11111111111111111111111111111111"))
        assertEquals("Expired", verified.timeStatus(1796974889))
        assertThrows(Exception::class.java) { QuoteCard.verify(original.replace("Coffee", "Tea")) }
    }

    @Test fun rejectsChangedSignedFields() {
        val text = card.signedByWallet(sign(message))
        for ((before, after) in listOf("Cà phê" to "Coffee", "45000" to "45001",
            "Lamports " to "Lamports 1", "Expires " to "Expires 1", "Counterquote v1" to "CQ",
            "1506160" to "1506161", "Price VND" to "Price USD")) {
            assertNotEquals(text, text.replace(before, after))
            assertThrows(Exception::class.java) { QuoteCard.verify(text.replace(before, after)) }
        }
    }

    @Test fun rejectsWrongSignatureAndWalletPayload() {
        val other = "Hello from Counterquote!".encodeToByteArray()
        assertThrows(Exception::class.java) { card.signedByWallet(sign(other)) }
        assertThrows(Exception::class.java) { card.signedByWallet(other + sign(other)) }
        val sig = sign(message).apply { this[0] = (this[0].toInt() xor 1).toByte() }
        assertThrows(Exception::class.java) { card.signedByWallet(sig) }
    }

    @Test fun comparesAnIndependentAddressToTheVerifiedSigner() {
        val verified = QuoteCard.verify(card.signedByWallet(sign(message)))
        assertEquals(MerchantMatch.MATCH, verified.compareMerchant("  $address\n"))
        assertEquals(MerchantMatch.UNCHECKED, verified.compareMerchant(" "))
        val bytes = Base58.decode(address).copyOf()
        bytes[16] = (bytes[16].toInt() xor 1).toByte()
        assertEquals(MerchantMatch.DIFFERENT, verified.compareMerchant(Base58.encodeToString(bytes)))
        for (bad in listOf("not a wallet", "0".repeat(44), "1".repeat(33), "z".repeat(44), "$address!")) {
            assertEquals(MerchantMatch.INVALID_ADDRESS, verified.compareMerchant(bad))
        }
    }

    @Test fun rejectsMalformedQr() {
        for (text in listOf("", "hello", "a".repeat(1025), card.message(),
            card.message()+"\nSignature " + "0".repeat(88))) {
            assertThrows(Exception::class.java) { QuoteCard.verify(text) }
        }
    }

    @Test fun enforcesTimeAndReferenceBoundaries() {
        assertEquals("Phone time is before issue time", card.timeStatus(card.issuedAt - 1))
        assertEquals("Within 5-minute quote window", card.timeStatus(card.issuedAt))
        assertEquals("Within 5-minute quote window", card.timeStatus(card.expiresAt - 1))
        assertEquals("Expired", card.timeStatus(card.expiresAt))
        assertFalse(card.matches(null))
        assertTrue(card.matches(rate.copy(price = rate.price.setScale(rate.price.scale()+1))))
        assertFalse(card.matches(rate.copy(price = rate.price + BigDecimal.ONE)))
        assertFalse(card.matches(rate.copy(day = day.minusDays(1), observedAt = midnight - 86400)))
        assertThrows(Exception::class.java) { card.copy(issuedAt = midnight - 1) }
    }

    @Test fun expiredQuoteCanStillCheckItsOriginalReferenceOnJudgingDay() {
        val quote = QuoteCard.verify(requireNotNull(javaClass.getResource("/coffee-devnet.txt")).readText())
        val judgingDay = LocalDate.parse("2027-01-16")
        val referencePath = RateService.snapshotPath(quote.rate.day, judgingDay)
        assertEquals("/rates/2026-12-11.json", referencePath)
        assertEquals("Expired", quote.timeStatus(judgingDay.atStartOfDay(ZoneOffset.UTC).toEpochSecond()))
        assertThrows(IllegalArgumentException::class.java) {
            RateService.snapshotPath(judgingDay.plusDays(1), judgingDay)
        }
    }

    @Test fun roundsHalfUpAndRejectsUnsupportedPrices() {
        val usd = rate.copy(currency = Fiat.USD, price = BigDecimal("20"))
        assertEquals(500000, usd.lamports(BigDecimal("0.01")))
        assertEquals(1, usd.copy(price = BigDecimal("20000000")).lamports(BigDecimal("0.01")))
        for (amount in listOf("0", "-1", "0.123", "1000000001")) {
            assertThrows(Exception::class.java) { usd.lamports(BigDecimal(amount)) }
        }
        assertThrows(Exception::class.java) { rate.lamports(BigDecimal("1.5")) }
        assertThrows(Exception::class.java) { card.copy(item = "Coffee\nExpires 999999999") }
    }
}

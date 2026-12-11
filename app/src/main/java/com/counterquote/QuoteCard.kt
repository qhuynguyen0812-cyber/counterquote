package com.counterquote

import com.funkatronics.encoders.Base58
import com.google.crypto.tink.subtle.Ed25519Verify
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

enum class Fiat(val places: Int) { VND(0), USD(2) }

enum class MerchantMatch { UNCHECKED, INVALID_ADDRESS, DIFFERENT, MATCH }

/** The last published SOL observation at or before the start of a UTC market day. */
data class DailyRate(val currency: Fiat, val day: LocalDate, val observedAt: Long, val price: BigDecimal) {
    init {
        require(price.signum() > 0 && price.precision() <= 24 && price.scale() in 0..18)
        val midnight = day.atStartOfDay(ZoneOffset.UTC).toEpochSecond()
        require(observedAt in (midnight - 3600)..midnight)
    }

    fun lamports(amount: BigDecimal): Long {
        require(amount.signum() > 0 && amount <= BigDecimal("1000000000"))
        require(amount.stripTrailingZeros().scale() <= currency.places)
        val result = amount.movePointRight(9).divide(price, 0, RoundingMode.HALF_UP).longValueExact()
        require(result > 0)
        return result
    }
}

data class QuoteCard(val merchant: String, val item: String, val amount: BigDecimal, val rate: DailyRate, val issuedAt: Long) {
    init {
        require(merchant.length in 32..44 && Base58.decode(merchant).size == 32)
        require(item == item.trim() && item.encodeToByteArray().size in 1..60)
        require(item.matches(Regex("""[\p{L}\p{M}\p{N} .,()'&/+\-]+""")))
        require(Instant.ofEpochSecond(issuedAt).atZone(ZoneOffset.UTC).toLocalDate() == rate.day)
        rate.lamports(amount)
    }

    val expiresAt: Long get() = issuedAt + 300
    val lamports: Long get() = rate.lamports(amount)

    fun message(): String = listOf(
        "Counterquote v1", "Price quote only. No payment authorization.",
        "Merchant $merchant", "Item $item", "Price ${rate.currency.name} ${amount.setScale(rate.currency.places).toPlainString()}",
        "UTC day ${rate.day}", "SOL rate ${rate.price.stripTrailingZeros().toPlainString()}",
        "Observed ${rate.observedAt}", "Lamports $lamports", "Issued $issuedAt", "Expires $expiresAt"
    ).joinToString("\n")

    /** Seeker Connect can return message || signature. Accept only an exact message match. */
    fun signedByWallet(response: ByteArray): String {
        val bytes = message().encodeToByteArray()
        val signature = when {
            response.size == 64 -> response
            response.size == bytes.size + 64 && response.copyOfRange(0, bytes.size).contentEquals(bytes) ->
                response.copyOfRange(bytes.size, response.size)
            else -> throw IllegalArgumentException("Wallet returned a different message")
        }
        Ed25519Verify(Base58.decode(merchant)).verify(signature, bytes)
        return message() + "\nSignature " + Base58.encodeToString(signature)
    }

    fun timeStatus(now: Long): String = when {
        now < issuedAt -> "Phone time is before issue time"
        now >= expiresAt -> "Expired"
        else -> "Within 5-minute quote window"
    }

    fun matches(reference: DailyRate?): Boolean = reference != null && rate.currency == reference.currency &&
        rate.day == reference.day && rate.observedAt == reference.observedAt && rate.price.compareTo(reference.price) == 0

    fun compareMerchant(input: String): MerchantMatch {
        val address = input.trim()
        if (address.isEmpty()) return MerchantMatch.UNCHECKED
        if (!address.matches(Regex("[1-9A-HJ-NP-Za-km-z]{32,44}")) || Base58.decode(address).size != 32)
            return MerchantMatch.INVALID_ADDRESS
        return if (address == merchant) MerchantMatch.MATCH else MerchantMatch.DIFFERENT
    }

    companion object {
        /** Verify the signed text, including all amounts and times displayed on the receiving phone. */
        fun verify(text: String): QuoteCard {
            require(text.encodeToByteArray().size <= 1024)
            val lines = text.split('\n')
            require(lines.size == 12)
            fun field(i: Int, name: String): String {
                val prefix = "$name "
                require(lines[i].startsWith(prefix))
                return lines[i].substring(prefix.length)
            }
            val fiatPrice = field(4, "Price").split(' ')
            require(fiatPrice.size == 2)
            fun decimal(value: String): BigDecimal {
                require(value.matches(Regex("""[0-9]{1,18}(\.[0-9]{1,18})?""")))
                return value.toBigDecimal()
            }
            val rate = DailyRate(Fiat.valueOf(fiatPrice[0]), LocalDate.parse(field(5,"UTC day")),
                field(7,"Observed").toLong(), decimal(field(6,"SOL rate")))
            val card = QuoteCard(field(2,"Merchant"), field(3,"Item"), decimal(fiatPrice[1]), rate, field(9,"Issued").toLong())
            val rawSignature = field(11,"Signature")
            require(rawSignature.length in 64..88)
            val signature = Base58.decode(rawSignature)
            require(signature.size == 64 && text == card.signedByWallet(signature))
            return card
        }
    }
}

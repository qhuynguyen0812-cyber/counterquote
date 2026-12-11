package com.counterquote

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

data class WalletUiState(
    val address: String? = null,
    val busy: Boolean = false,
    val notice: String? = null,
    val draft: QuoteCard? = null,
    val signed: String? = null,
    val scanned: QuoteCard? = null,
    val referenceStatus: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val dialogs = SeekerConnectDialogState()
    private val wallet = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("Counterquote", BuildConfig.IDENTITY_ORIGIN, "icon.webp"),
            chain = "solana:devnet"
        ),
        MwaSeekerLink(application), SharedPreferencesAuthorizationCache(application), dialogs
    )
    private val state = MutableStateFlow(WalletUiState())
    val uiState = state.asStateFlow()

    init {
        wallet.authorization.onEach { auth ->
            val address = auth?.accounts?.firstOrNull()?.address
            state.update { if (it.address == address) it else it.copy(address = address, draft = null, signed = null) }
        }.launchIn(viewModelScope)
        viewModelScope.launch { wallet.restore() }
    }
    private suspend fun perform(action: suspend () -> Unit) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, notice = null) }
        try { action() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { state.update { it.copy(notice = e.message?.take(160) ?: "Could not complete this step.") } }
        finally { state.update { it.copy(busy = false) } }
    }
    fun connect(host: ComponentActivity) = host.lifecycleScope.launch { perform { wallet.connect(host) } }
    fun disconnect() = viewModelScope.launch { perform { wallet.disconnect() } }
    fun clearDraft() { state.update { it.copy(draft = null, signed = null, notice = null) } }
    fun prepare(item: String, amount: String, fiat: Fiat) = viewModelScope.launch {
        perform {
            clearDraft()
            val address = requireNotNull(state.value.address) { "Connect the merchant wallet first." }
            val price = requireNotNull(amount.toBigDecimalOrNull()) { "Enter a positive price." }
            require(amount.matches(Regex("""[0-9]{1,10}(\.[0-9]{1,2})?"""))) { "Use digits and a decimal point for the price." }
            val rate = RateService.fetch(LocalDate.now(ZoneOffset.UTC), fiat)
            val quote = QuoteCard(address, item.trim(), price, rate, Instant.now().epochSecond)
            state.update { it.copy(draft = quote) }
        }
    }
    fun sign(host: ComponentActivity) = host.lifecycleScope.launch {
        perform {
            val quote = requireNotNull(state.value.draft)
            require(quote.merchant == state.value.address) { "The selected wallet changed." }
            require(Instant.now().epochSecond in quote.issuedAt until quote.expiresAt) { "Preview a fresh quote." }
            val response = wallet.signMessages(host, listOf(quote.merchant), listOf(quote.message().encodeToByteArray())).single()
            val text = quote.signedByWallet(response)
            state.update { it.copy(signed = text) }
        }
    }
    fun clearVerification() {
        state.update { it.copy(scanned = null, referenceStatus = null, notice = null) }
    }
    fun verify(text: String) = viewModelScope.launch {
        perform {
            state.update { it.copy(scanned = null, referenceStatus = null) }
            val card = try { QuoteCard.verify(text) } catch (e: Exception) {
                throw IllegalArgumentException("Invalid quote or signature. Scan the original merchant QR.")
            }
            state.update { it.copy(scanned = card, referenceStatus = "Checking CoinGecko reference…") }
            val status = try {
                if (card.matches(RateService.fetch(card.rate.day, card.rate.currency))) "Matches CoinGecko daily reference"
                else "Rate differs from CoinGecko"
            } catch (e: CancellationException) { throw e }
              catch (e: Exception) { "Reference unavailable · rate unconfirmed" }
            state.update { it.copy(referenceStatus = status) }
        }
    }
}

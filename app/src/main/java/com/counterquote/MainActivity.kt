package com.counterquote

import android.content.Intent
import android.os.Bundle
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.counterquote.ui.theme.CounterquoteTheme
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.journeyapps.barcodescanner.BarcodeEncoder
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CounterquoteTheme {
                val model: MainViewModel = viewModel()
                val state by model.uiState.collectAsStateWithLifecycle()
                var buyer by rememberSaveable { mutableStateOf(false) }
                Scaffold { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Counterquote", style = MaterialTheme.typography.headlineMedium)
                        Text("A signed SOL price for the next five minutes.")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(!buyer, { buyer = false }, { Text("Merchant") }, enabled = !state.busy)
                            FilterChip(buyer, { buyer = true }, { Text("Buyer") }, enabled = !state.busy)
                        }
                        HorizontalDivider()
                        if (buyer) Buyer(state, model) else Merchant(state, model, this@MainActivity)
                        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        state.notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                }
                SeekerConnectDialogs(model.dialogs)
            }
        }
    }
}

@Composable
private fun Merchant(state: WalletUiState, model: MainViewModel, host: ComponentActivity) {
    var item by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var fiat by rememberSaveable { mutableStateOf(Fiat.VND) }
    if (state.address == null) {
        Text("Connect the wallet that will sign your quote.")
        SeekerConnectButton(onClick = { model.connect(host) }, enabled = !state.busy)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Wallet  ${state.address.take(4)}…${state.address.takeLast(4)}")
        TextButton({ model.disconnect() }, enabled = !state.busy) { Text("Disconnect") }
    }
    OutlinedTextField(item, { item = it; model.clearDraft() }, Modifier.fillMaxWidth(), enabled = !state.busy,
        label = { Text("Item") }, singleLine = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Fiat.entries.forEach { currency ->
            FilterChip(fiat == currency, { fiat = currency; model.clearDraft() }, { Text(currency.name) }, enabled = !state.busy)
        }
    }
    OutlinedTextField(amount, { amount = it; model.clearDraft() }, Modifier.fillMaxWidth(), enabled = !state.busy,
        label = { Text("Price in ${fiat.name}") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    OutlinedButton({ model.prepare(item, amount, fiat) }, enabled = !state.busy && item.isNotBlank() && amount.isNotBlank()) {
        Text("Preview quote")
    }
    state.draft?.let { quote ->
        QuoteDetails(quote)
        val now = clock()
        Text(quote.timeStatus(now))
        if (state.signed == null) {
            Button({ model.sign(host) }, enabled = !state.busy && now in quote.issuedAt until quote.expiresAt) {
                Text("Sign price quote")
            }
        }
    }
    state.signed?.let { text ->
        val bitmap: Bitmap = remember(text) { BarcodeEncoder().encodeBitmap(text, BarcodeFormat.QR_CODE, 720, 720,
            mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 4)) }
        Text("Show this code to the buyer.")
        Image(bitmap.asImageBitmap(), "Signed quote QR", Modifier.fillMaxWidth().height(280.dp))
        val context = LocalContext.current
        OutlinedButton({
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, "Share signed quote"))
        }) { Text("Share signed text") }
    }
}

@Composable
private fun Buyer(state: WalletUiState, model: MainViewModel) {
    var paste by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var expectedMerchant by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let { scannedText ->
            text = ""
            paste = false
            model.verify(scannedText)
        }
    }
    Text("Scan the merchant’s quote to check its origin, price and expiry.")
    Button({ scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
        .setPrompt("Scan the signed Counterquote").setBeepEnabled(false).setOrientationLocked(false)) },
        enabled = !state.busy) { Text("Scan QR code") }
    OutlinedButton(onClick = {
        text = context.assets.open("coffee-devnet.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
        paste = false
        model.verify(text)
    }, enabled = !state.busy) { Text("Try expired coffee quote") }
    TextButton({ paste = !paste }) { Text(if (paste) "Hide text entry" else "Use signed text") }
    if (paste) {
        OutlinedTextField(text, {
            text = it.take(1025)
            model.clearVerification()
        }, Modifier.fillMaxWidth(), enabled = !state.busy, minLines = 2, maxLines = 4,
            label = { Text("Signed quote") })
        OutlinedButton({ model.verify(text) }, enabled = !state.busy && text.isNotBlank()) { Text("Check signed text") }
    }
    state.scanned?.let { card ->
        val merchantMatch = remember(card.merchant, expectedMerchant) { card.compareMerchant(expectedMerchant) }
        Text("Quote signature verified", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(expectedMerchant, { expectedMerchant = it }, Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("Expected merchant wallet (optional)") },
            supportingText = { Text("Use the address from the shop’s website or another trusted source.") },
            isError = merchantMatch == MerchantMatch.INVALID_ADDRESS)
        val matchText = when (merchantMatch) {
            MerchantMatch.UNCHECKED -> "Merchant address unchecked"
            MerchantMatch.INVALID_ADDRESS -> "Enter a full Solana address."
            MerchantMatch.DIFFERENT -> "Different wallet signed this quote"
            MerchantMatch.MATCH -> "Signing wallet matches the expected address"
        }
        Text(matchText, style = MaterialTheme.typography.titleMedium,
            color = if (merchantMatch == MerchantMatch.DIFFERENT || merchantMatch == MerchantMatch.INVALID_ADDRESS)
                MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        QuoteDetails(card)
        Text(card.timeStatus(clock()))
        Text(state.referenceStatus.orEmpty())
        Text("Signing a quote moves no funds.")
    }
}

@Composable
private fun clock(): Long {
    val now by produceState(initialValue = Instant.now().epochSecond) {
        while (true) { value = Instant.now().epochSecond; delay(1000) }
    }
    return now
}

@Composable
private fun QuoteDetails(card: QuoteCard) {
    val time = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneOffset.UTC)
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(card.item, style = MaterialTheme.typography.titleLarge)
            Text("${card.rate.currency} ${card.amount.toPlainString()}  ·  ${BigDecimal.valueOf(card.lamports, 9).stripTrailingZeros().toPlainString()} SOL")
            Text("Daily reference · ${card.rate.day} UTC")
            val links = LocalUriHandler.current
            TextButton(onClick = { links.openUri("https://www.coingecko.com/en/coins/solana") }) {
                Text("Data provided by CoinGecko")
            }
            Text("1 SOL = ${card.rate.price.toPlainString()} ${card.rate.currency}")
            Text("Expires ${time.format(Instant.ofEpochSecond(card.expiresAt))} UTC")
            Text("Merchant  ${card.merchant}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

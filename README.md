# Counterquote

A merchant at a counter can price an item in VND or USD and show a signed SOL quote on their Android phone. The buyer scans the QR, sees which wallet signed it, and compares the exchange rate with a separate copy of the CoinGecko daily reference. Neither phone creates a payment transaction.

**Try the buyer check first.** [Watch the wallet flow](https://youtu.be/fekkpQen5nQ) or install the APK and [paste a recorded quote](#test-the-buyer-without-a-wallet). A valid signature and an expired offer can appear together. Older samples also fall outside the two-day rate window. For a fresh offer, follow the [one-phone test](#check-a-quote-on-one-phone) with a test wallet once [today’s UTC rate](backend/rates/) is available.

**What was tested?** Camera scanning and message signing ran on an Android emulator with Fake Wallet. The [offline verifier](replay/check.mjs) reproduces two signed amounts and rejects ten edits. A physical Seeker has yet to be tested.

## Install the reviewed build

[Download the Android APK](https://raw.githubusercontent.com/qhuynguyen0812-cyber/counterquote/v1.0.0-seeker/downloads/Counterquote.apk) · [Check the Android app association](https://counterquote-seeker.timelycello128.chatgpt.site/.well-known/assetlinks.json)

Android 8 or later. The contest build uses a development signing certificate and Solana devnet. You can test it with the Solana Mobile Fake Wallet and an empty account. SHA-256 of the APK:

`5361cbc043efd27d192592d6ad30ca638238642e39c009c411b5cc2cacd4efc3`

## A coffee priced in dong

On December 11 the merchant entered 45,000 VND. At CoinGecko's daily reference of 1,506,160.753036886 VND per SOL, the offer came to 29,877,289 lamports. The wallet signed the offer, and the buyer scanned the same QR within its five-minute lifetime. These are screenshots of the installable APK on an Android emulator. [Data provided by CoinGecko](https://www.coingecko.com/en/coins/solana).

<table><tr><th>Merchant preview</th><th>Message approval</th><th>Signed price</th><th>Buyer check</th></tr>
<tr><td><img src="screenshots/quote.png" alt="Merchant reviews the price" width="180"></td><td><img src="screenshots/wallet.png" alt="Devnet Fake Wallet message approval" width="180"></td><td><img src="screenshots/qr.png" alt="Signed merchant QR" width="180"></td><td><img src="screenshots/buyer.png" alt="Buyer checks the signature, reference and expiry" width="180"></td></tr></table>

## Check a quote on one phone

Install the APK and a compatible wallet on an Android test device. An emulator with the [Solana Mobile Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases) works. Only a message signature is needed. [Watch the wallet flow](https://youtu.be/fekkpQen5nQ).

1. Open **Merchant**, connect the test wallet and enter `Lotus tea` and `45000` VND. Choose **Preview quote**. Check the day and the rate, then choose **Sign price quote** and approve the message.
2. Choose **Share signed text** and use **Copy** if your Android share sheet offers it. Return to **Buyer → Use signed text**, paste the full quote and tap **Check signed text**. With two devices, scan the merchant QR on the buyer phone instead.
3. Within five minutes, look for **Merchant signature verified**, **Matches CoinGecko daily reference** and **Within 5-minute quote window**. Change one letter of the item in the pasted text and check again. The edited message should fail verification.

### Test the buyer without a wallet

Scan the [coffee QR](screenshots/qr.png) from a second screen or paste the [signed text](replay/2026-12-11.txt) into **Buyer**. The signature should verify and the quote should say **Expired**. A valid signature can outlive the offer. Android only fetches rates for today and yesterday in UTC, so older samples also show **Reference unavailable · rate unconfirmed**. This is expected. If today's file has yet to appear in the [daily feed](backend/rates/), try this buyer check first and retry the merchant preview once the file appears.

### Why the same VND amount changed

Two emulator runs used the same APK and a price of 45,000 VND. The [coffee](replay/2026-12-11.txt) was quoted at 29,877,289 lamports on [December 11](backend/rates/2026-12-11.json). The [tea](replay/2026-12-12.txt) was quoted at 30,109,201 lamports on [December 12](backend/rates/2026-12-12.json). The second quote required 231,912 more lamports because SOL was worth fewer dong at the next daily observation. [Data provided by CoinGecko](https://www.coingecko.com/en/coins/solana).

Run `node replay/check.mjs` from the repository root with Node 20+ to verify both historical examples offline. It checks the Ed25519 signatures against the embedded public keys, reads the two stored rates, recomputes the amounts with integer arithmetic and rejects five edits per quote. This checks the recorded messages against the saved data. It cannot establish merchant identity or confirm a payment.

## Build from source

Use JDK 21 and the Android SDK with platform 37. Run `./gradlew :app:testDebugUnitTest :app:installDebug` (`gradlew.bat` on Windows) on a development device. Use the released APK to test the published app association.

## How CoinGecko API is used

Both phones independently fetch a UTC-dated reference from this project's public [rate feed](backend/rates/). The Python backend requests the CoinGecko SOL history endpoint, verifies the asset and publishes the original USD and VND decimal prices. The app contains no CoinGecko API key. The five-minute time limit applies to the merchant's offer. Its conversion uses the daily snapshot and may differ from a live execution price. [Data provided by CoinGecko](https://www.coingecko.com/en/coins/solana).

The scheduled GitHub workflow checks for new snapshots several times a day and publishes each available date once. A quote spanning midnight remains checkable against its original date. If today's snapshot is unavailable, the merchant cannot issue a quote for that day. The buyer can still check the signature and expiry of a received quote and sees when its price could not be independently confirmed.

For local development, see [.env.example](.env.example). Run `python backend/rates.py`, use `adb reverse tcp:8765 tcp:8765` with the test device, and build with `-Pcounterquote.rateOrigin=http://127.0.0.1:8765`. The optional Demo API key stays on the backend.

## How Solana Mobile is used

Counterquote started from the official Kotlin Compose Minimal template. The merchant connects with Seeker Connect and authorizes a message which includes their public key, item, fiat price, SOL reference, exact lamports, issue time and expiry. The receiving phone checks the Ed25519 signature, reconstructs the signed message and recomputes the lamports. The amount rounds to the nearest lamport, with half-lamport ties rounding up. Changing the item, price or expiry invalidates the quote.

The merchant public key identifies the signer. Buyers should compare it with the merchant they intend to deal with. Expiration uses the receiving device clock. A quote signed on one day remains checkable after midnight until its five-minute window ends. No part of the app asks the wallet to send SOL or sign a transaction.

## Development

This is an entry by @H8816660217848. OpenAI Codex assisted with the native implementation, backend, testing and demo. The recorded camera input reproduces the merchant QR in the Android emulator.

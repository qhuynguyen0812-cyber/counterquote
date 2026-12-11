# Counterquote

A merchant at a counter can price an item in VND or USD and show a signed SOL quote on their Android phone. The buyer scans the QR, sees which wallet signed it, and compares the exchange rate with a separate copy of the CoinGecko daily reference. Neither phone creates a payment transaction.

## Install the reviewed build

[Download the Android APK](https://raw.githubusercontent.com/qhuynguyen0812-cyber/counterquote/v1.0.0-seeker/downloads/Counterquote.apk) · [Check the Android app association](https://counterquote-seeker.timelycello128.chatgpt.site/.well-known/assetlinks.json)

Android 8 or later. The contest build uses a development signing certificate and Solana devnet. You can test it with the Solana Mobile Fake Wallet and an empty account. SHA-256 of the APK:

`5361cbc043efd27d192592d6ad30ca638238642e39c009c411b5cc2cacd4efc3`

## A coffee priced in dong

On December 11 the merchant entered 45,000 VND. At CoinGecko's daily reference of 1,506,160.753036886 VND per SOL, the offer came to 29,877,289 lamports. The wallet signed the offer, and the buyer scanned the same QR within its five-minute lifetime. These are screenshots of the installable APK on an Android emulator.

<table><tr><th>Merchant preview</th><th>Message approval</th><th>Signed price</th><th>Buyer check</th></tr>
<tr><td><img src="screenshots/quote.png" alt="Merchant reviews the price" width="180"></td><td><img src="screenshots/wallet.png" alt="Devnet Fake Wallet message approval" width="180"></td><td><img src="screenshots/qr.png" alt="Signed merchant QR" width="180"></td><td><img src="screenshots/buyer.png" alt="Buyer checks the signature, reference and expiry" width="180"></td></tr></table>

## Try it on an emulator

Use JDK 21, the Android SDK with platform 37, an Android 8.0+ emulator or device, and a Seeker Connect compatible wallet. For development, install the [Solana Mobile Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases) in the **test emulator**. Counterquote uses devnet for the wallet session.

1. Install the contest APK on the merchant and buyer devices, or build it with `./gradlew :app:testDebugUnitTest :app:installDebug` (use `gradlew.bat` on Windows).
2. Open **Merchant**, connect a compatible wallet, enter an item and its price, then select **Preview quote**. Review the conversion and approve the price message in the wallet.
3. Open **Buyer** on the other device and select **Scan QR code**. For a quote shared as text, choose **Use signed text**. Check the merchant address, amount, expiration and reference status.

## How CoinGecko API is used

Both phones independently fetch a UTC-dated reference from this project's public [rate feed](backend/rates/). The Python backend requests the CoinGecko SOL history endpoint, verifies the asset and publishes the original USD and VND decimal prices. The app contains no CoinGecko API key. The five-minute time limit applies to the merchant's offer. Its conversion uses the daily snapshot and may differ from a live execution price. [Data provided by CoinGecko](https://www.coingecko.com/en/coins/solana).

The scheduled GitHub workflow checks for new snapshots several times a day and publishes each available date once. A quote spanning midnight remains checkable against its original date. If today's snapshot is unavailable, the merchant cannot issue a quote for that day. The buyer can still check the signature and expiry of a received quote and sees when its price could not be independently confirmed.

For local development, see [.env.example](.env.example). Run `python backend/rates.py`, use `adb reverse tcp:8765 tcp:8765` with the test device, and build with `-Pcounterquote.rateOrigin=http://127.0.0.1:8765`. The optional Demo API key stays on the backend.

## How Solana Mobile is used

Counterquote started from the official Kotlin Compose Minimal template. The merchant connects with Seeker Connect and authorizes a message which includes their public key, item, fiat price, SOL reference, exact lamports, issue time and expiry. The receiving phone checks the Ed25519 signature, reconstructs the signed message and recomputes the lamports. The amount rounds to the nearest lamport, with half-lamport ties rounding up. Changing the item, price or expiry invalidates the quote.

The merchant public key identifies the signer. Buyers should compare it with the merchant they intend to deal with. Expiration uses the receiving device clock. A quote signed on one day remains checkable after midnight until its five-minute window ends. No part of the app asks the wallet to send SOL or sign a transaction.

## Development

This is an entry by @H8816660217848. OpenAI Codex assisted with the native implementation, backend, testing and demo. The recorded camera input reproduces the merchant QR in the Android emulator.

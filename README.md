# Counterquote

A merchant at a counter can price an item in VND or USD and show a signed SOL quote on their Android phone. The buyer scans the QR, sees which wallet signed it, and compares the exchange rate with a separate copy of the CoinGecko daily reference. Neither phone creates a payment transaction.

**[Install the APK](#install-the-reviewed-build)** and try one of these checks.

| What you have | What to do | What to look for |
|---|---|---|
| One phone and a test wallet | [Sign a fresh quote and paste it back](#check-a-quote-on-one-phone) | The signature, daily price and five-minute window pass. Change one letter and the signature fails. |
| A phone without a wallet | [Check a recorded quote](#test-the-buyer-without-a-wallet) | An authentic signature can survive an expired offer. |
| Node 20+ | Run `node replay/check.mjs` from the repo root | Three signed prices match their saved daily rates. All 15 edits fail. No network required. |

Camera scanning and message signing were tested on an Android emulator with Fake Wallet. A physical Seeker remains untested.

## Install the reviewed build

[Download the Android APK](https://raw.githubusercontent.com/qhuynguyen0812-cyber/counterquote/v1.0.0-seeker/downloads/Counterquote.apk) · [Check the Android app association](https://counterquote-seeker.timelycello128.chatgpt.site/.well-known/assetlinks.json)

Android 8 or later. The contest build uses a development signing certificate and Solana devnet. You can test it with the Solana Mobile Fake Wallet and an empty account. SHA-256 of the APK:

`5361cbc043efd27d192592d6ad30ca638238642e39c009c411b5cc2cacd4efc3`

**If the merchant preview is unavailable**, check the [dated files](backend/rates/) for today in UTC. You can still [verify an expired quote](#test-the-buyer-without-a-wallet) while the new observation is pending.

## A coffee priced in dong

On December 11 the merchant entered 45,000 VND. At CoinGecko's daily reference of 1,506,160.753036886 VND per SOL, the offer came to 29,877,289 lamports. The wallet signed the offer, and the buyer scanned the same QR within its five-minute lifetime. These are screenshots of the installable APK on an Android emulator. [Data provided by CoinGecko](https://www.coingecko.com/en/coins/solana).

<table><tr><th>Merchant preview</th><th>Message approval</th><th>Signed price</th><th>Buyer check</th></tr>
<tr><td><img src="screenshots/quote.png" alt="Merchant reviews the price" width="180"></td><td><img src="screenshots/wallet.png" alt="Devnet Fake Wallet message approval" width="180"></td><td><img src="screenshots/qr.png" alt="Signed merchant QR" width="180"></td><td><img src="screenshots/buyer.png" alt="Buyer checks the signature, reference and expiry" width="180"></td></tr></table>

## Check a quote on one phone

Install the APK and a compatible wallet on an Android test device. An emulator with the [Solana Mobile Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases) works. Only a message signature is needed.

1. Open **Merchant**, connect the test wallet and enter `Lotus tea` and `45000` VND. Choose **Preview quote**. Check the day and the rate, then choose **Sign price quote** and approve the message.
2. Choose **Share signed text** and use **Copy** if your Android share sheet offers it. Return to **Buyer → Use signed text**, paste the full quote and tap **Check signed text**. With two devices, scan the merchant QR on the buyer phone instead.
3. Within five minutes, look for **Merchant signature verified**, **Matches CoinGecko daily reference** and **Within 5-minute quote window**. Change one letter of the item in the pasted text and check again. The edited message should fail verification.

### Test the buyer without a wallet

Scan the [coffee QR](screenshots/qr.png) from a second screen or paste the [signed text](replay/2026-12-11.txt) into **Buyer**. The signature should verify and the quote should say **Expired**. A valid signature can outlive the offer. Android only fetches rates for today and yesterday in UTC, so older samples also show **Reference unavailable · rate unconfirmed**. This is expected.

### Why 45,000 VND buys a different amount of SOL each day

The seller kept the price at 45,000 VND across three emulator runs. As the reference value of one SOL fell, the quote rose by 337,145 lamports from the first day to the third. Follow an item to inspect the signed message or a date to check the stored rate.

| UTC date | Item | Lamports | Change from previous day |
|---|---|---:|---:|
| [Dec 11](backend/rates/2026-12-11.json) | [Coffee at the counter](replay/2026-12-11.txt) | 29,877,289 | — |
| [Dec 12](backend/rates/2026-12-12.json) | [Lotus tea](replay/2026-12-12.txt) | 30,109,201 | +231,912 |
| [Dec 13](backend/rates/2026-12-13.json) | [Jasmine tea](replay/2026-12-13.txt) | 30,214,434 | +105,233 |

[Data provided by CoinGecko](https://www.coingecko.com/en/coins/solana). The December 13 quote used the midnight UTC chart point while the history endpoint lacked prices. During the five-minute window the buyer verified the original. Changing `Jasmine tea` to `Jasmine Tea` failed the signature check.

Run `node replay/check.mjs` from the repository root with Node 20+ to repeat the three checks offline. The verifier checks each Ed25519 signature against its embedded public key, reads the corresponding daily rate, recomputes the lamports with integer arithmetic and rejects five edits per quote. It cannot establish merchant identity or confirm a payment.

## Build from source

Use JDK 21 and the Android SDK with platform 37. Run `./gradlew :app:testDebugUnitTest :app:installDebug` (`gradlew.bat` on Windows) on a development device. Use the released APK to test the published app association.

## How CoinGecko API is used

Both phones independently fetch a UTC-dated reference from this project's public [rate feed](backend/rates/). The Python backend checks CoinGecko’s [SOL history](https://docs.coingecko.com/reference/coins-id-history) first. Just after midnight UTC, history can return the asset without prices. In that case the backend reads [daily chart data](https://docs.coingecko.com/reference/coins-id-market-chart) for both USD and VND. Each series must have exactly one point at 00:00:00 UTC on the requested date. The last row can be a live tick, so choosing it by position would give the buyer the wrong reference.

The feed keeps the first published snapshot for each day. CoinGecko can subsequently revise historical data. Each phone checks the same dated file, so the buyer can detect a changed quote but still relies on the publisher for the reference. The app contains no CoinGecko API key. The five-minute time limit applies to the merchant's offer. Its conversion uses the daily snapshot and may differ from a live execution price. [Data provided by CoinGecko](https://www.coingecko.com/en/coins/solana).

The scheduled GitHub workflow checks for new snapshots several times a day and publishes each available date once. A quote spanning midnight remains checkable against its original date. If today's snapshot is unavailable, the merchant cannot issue a quote for that day. The buyer can still check the signature and expiry of a received quote and sees when its price could not be independently confirmed.

Run `python -m unittest discover -s backend` to check the date selection, price precision and missing data behavior offline. For local development, see [.env.example](.env.example). Run `python backend/rates.py`, use `adb reverse tcp:8765 tcp:8765` with the test device, and build with `-Pcounterquote.rateOrigin=http://127.0.0.1:8765`. The optional Demo API key stays on the backend.

## How Solana Mobile is used

Counterquote started from the official Kotlin Compose Minimal template. The merchant connects with Seeker Connect and authorizes a message which includes their public key, item, fiat price, SOL reference, exact lamports, issue time and expiry. The receiving phone checks the Ed25519 signature, reconstructs the signed message and recomputes the lamports. The amount rounds to the nearest lamport, with half-lamport ties rounding up. Changing the item, price or expiry invalidates the quote.

The merchant public key identifies the signer. Buyers should compare it with the merchant they intend to deal with. Expiration uses the receiving device clock. A quote signed on one day remains checkable after midnight until its five-minute window ends. No part of the app asks the wallet to send SOL or sign a transaction.

## Development

This is an entry by @H8816660217848. OpenAI Codex assisted with the native implementation, backend, testing and demo. The recorded camera input reproduces the merchant QR in the Android emulator.

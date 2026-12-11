# Counterquote

A merchant at a counter can price an item in VND or USD and show a signed SOL quote on their Android phone. The buyer scans the QR, sees which wallet signed it, and compares the exchange rate with a separate copy of the CoinGecko daily reference. Neither phone creates a payment transaction.

## Check a signed quote in the browser

[Open the Winter browser demo](https://qhuynguyen0812-cyber.github.io/counterquote/) to verify the Android coffee example with Web Crypto. The signature, exact lamport amount, five-minute window and optional shop address are checked locally. **Try a 1 VND edit** changes the signed price from 45,000 to 45,001 VND and the signature check fails. **Load coffee quote** restores the original.

The page bundles the [11 December 2026 UTC rate snapshot](backend/rates/2026-12-11.json). For a signed quote from another date, choose **Load daily reference** to compare its price and observation time with the same published archive used by Android. Only the UTC date goes to GitHub. A successful lookup stays available for the rest of the tab session, including offline. If the archive is unavailable, the page still checks the signature, amount, shop wallet and expiry locally.

Open the [Vietnamese counter display](https://qhuynguyen0812-cyber.github.io/counterquote/quay/) on a second screen and scan the three test quotes with Android. Use the same reference shop address for all three. The changed price fails signature verification. The different signer passes signature verification and fails the shop-address comparison.

## Install the Winter Challenge build (1.2.0)

[Download the Android APK](https://raw.githubusercontent.com/qhuynguyen0812-cyber/counterquote/refs/heads/winter/merchant-address-check/downloads/Counterquote.apk) · [Check the Android app association](https://counterquote-seeker.timelycello128.chatgpt.site/.well-known/assetlinks.json)

Android 8 or later. The contest build uses a development signing certificate and Solana devnet. You can test it with the Solana Mobile Fake Wallet and an empty account. SHA-256 of the APK:

`1b882b9f1fa4d33c08f32cde07df9313ba040aa74feeeb32a48d3c548fe88a01`

## Try the buyer on one Android phone

Open **Buyer**, then tap **Try expired coffee quote**. The app checks the signed 45,000 VND sample and looks up its December 11 price. The signature and expiry checks run on the phone, even offline. The price comparison requires an internet connection. You can open **Use signed text** to inspect or edit the sample and tap **Check signed text** to verify your edit. The packaged [signed coffee quote](app/src/main/assets/coffee-devnet.txt) contains the same bytes as the [merchant QR](screenshots/qr.png). You can also scan that QR from another screen or paste your own signed quote.

| Try it | What the buyer should see |
| --- | --- |
| Check the original text | A verified signature and `VND 45000 · 0.029877289 SOL` (29,877,289 lamports). The five-minute offer expired on December 11, 2026 at 07:41:29 UTC. |
| Enter `E1bLp51UZBY2JyoziBWYMJGDpxmpCUd7cU7txxX6zC7t` as the expected merchant | The signing wallet matches. The offer still shows **Expired**. |
| Replace the expected address with `11111111111111111111111111111111` | **Different wallet signed this quote**. This is a second valid address used for the comparison. |
| Change only `Coffee` to `Tea` in the signed text and check it again | The signature check fails. |

The fixture uses a public devnet test wallet. In a real shop, get the expected address from a source independent of the quote. Signature, address and expiry can be checked offline. The separate price check needs the [dated reference](backend/rates/2026-12-11.json). The app looks up the original UTC date, including for expired quotes. On a test Android device set to 14 December, the coffee quote from 11 December showed both **Expired** and **Matches CoinGecko daily reference**. A missing snapshot leaves the price unconfirmed.

## A coffee priced in dong

On December 11 the merchant entered 45,000 VND. At CoinGecko's daily reference of 1,506,160.753036886 VND per SOL, the offer came to 29,877,289 lamports. The wallet signed the offer, and the buyer scanned the same QR within its five-minute lifetime. These screenshots show the original Seeker build running on an Android emulator.

<table><tr><th>Merchant preview</th><th>Message approval</th><th>Signed price</th><th>Buyer check</th></tr>
<tr><td><img src="screenshots/quote.png" alt="Merchant reviews the price" width="180"></td><td><img src="screenshots/wallet.png" alt="Devnet Fake Wallet message approval" width="180"></td><td><img src="screenshots/qr.png" alt="Signed merchant QR" width="180"></td><td><img src="screenshots/buyer.png" alt="Buyer checks the signature, reference and expiry" width="180"></td></tr></table>

## Try it on an emulator

Use JDK 21, the Android SDK with platform 37, an Android 8.0+ emulator or device, and a Seeker Connect compatible wallet. For development, install the [Solana Mobile Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases) in the **test emulator**. Counterquote uses devnet for the wallet session.

1. Install the contest APK on the merchant and buyer devices, or build it with `./gradlew :app:testDebugUnitTest :app:installDebug` (use `gradlew.bat` on Windows).
2. Open **Merchant**, connect a compatible wallet, enter an item and its price, then select **Preview quote**. Review the conversion and approve the price message in the wallet.
3. Open **Buyer** on the other device and select **Scan QR code**. For a quote shared as text, choose **Use signed text**. Check the merchant address, amount, expiration and reference status.

### Compare a shop's wallet in the Winter Challenge build

Install the Winter APK above or build this branch. After scanning the quote, paste the shop's known Solana address into **Expected merchant wallet**. Use an address obtained independently, for example from the shop's website. The phone compares the full address with the verified signer and displays the result immediately, including when offline. To try the mismatch case, paste a different valid address. The expiry and daily price checks still have their own results.

The Android emulator scanned a signed 45,000 VND coffee quote through the camera. Leaving the shop address empty showed an unchecked signer. The three images below use the same signed QR with different address inputs. The test quote had expired, so it remained expired even when the signer matched.

<table><tr><th>Different shop wallet</th><th>Matching shop wallet</th><th>Invalid address</th></tr>
<tr><td><img src="screenshots/winter-different.png" alt="Different wallet signed the quote" width="180"></td><td><img src="screenshots/winter-matched.png" alt="Signer matches the entered shop address" width="180"></td><td><img src="screenshots/winter-invalid.png" alt="Address format is invalid" width="180"></td></tr></table>

## How CoinGecko API is used

Both phones independently fetch a UTC-dated reference from this project's public [rate feed](backend/rates/). The Python backend requests the CoinGecko SOL history endpoint, verifies the asset and publishes the original USD and VND decimal prices. The app contains no CoinGecko API key. The five-minute time limit applies to the merchant's offer. Its conversion uses the daily snapshot and may differ from a live execution price. [Data provided by CoinGecko](https://www.coingecko.com/en/coins/solana).

The scheduled GitHub workflow checks for new snapshots several times a day and publishes each available date once. A quote spanning midnight remains checkable against its original date. If today's snapshot is unavailable, the merchant cannot issue a quote for that day. The buyer can still check the signature and expiry of a received quote and sees when its price could not be independently confirmed.

For local development, see [.env.example](.env.example). Run `python backend/rates.py`, use `adb reverse tcp:8765 tcp:8765` with the test device, and build with `-Pcounterquote.rateOrigin=http://127.0.0.1:8765`. The optional Demo API key stays on the backend.

## How Solana Mobile is used

Counterquote started from the official Kotlin Compose Minimal template. The merchant connects with Seeker Connect and authorizes a message which includes their public key, item, fiat price, SOL reference, exact lamports, issue time and expiry. The receiving phone checks the Ed25519 signature, reconstructs the signed message and recomputes the lamports. The amount rounds to the nearest lamport, with half-lamport ties rounding up. Changing the item, price or expiry invalidates the quote.

The merchant public key identifies the signer. Buyers should compare it with the merchant they intend to deal with. Expiration uses the receiving device clock. A quote signed on one day remains checkable after midnight until its five-minute window ends. No part of the app asks the wallet to send SOL or sign a transaction.

## Development

This is an entry by @H8816660217848. OpenAI Codex assisted with the native implementation, backend, testing and demo. The recorded camera input reproduces the merchant QR in the Android emulator.

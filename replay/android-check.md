# Buyer on the released Android build

On 15 December 2026 UTC the original QR produced all three results below. They answer different questions.

| Buyer output | What it tells the person at the counter |
|---|---|
| Merchant signature verified | The message still matches its embedded signer. Check the address against the merchant separately. |
| Expired | The five-minute offer ended at 00:18:01 UTC on 13 December. The buyer clock controls this check. |
| Reference unavailable · rate unconfirmed | The phone only requests a reference for today or yesterday UTC. This quote is older, so the app stops before a request. For a recent quote the same label can also mean the server was unreachable. |

## Repeat the test without a wallet

1. Install the [contest APK](https://raw.githubusercontent.com/qhuynguyen0812-cyber/counterquote/v1.0.0-seeker/downloads/Counterquote.apk) on an Android test device. Open [the two sample cards](https://qhuynguyen0812-cyber.github.io/counterquote/seeker/).
2. Choose **Original → Copy original text**. In **Buyer → Use signed text**, paste all twelve lines, then select **Check signed text**. Scroll below the merchant address. The amount is 0.030214434 SOL for 45,000 VND.
3. Select **Edit one letter** and repeat with the edited text. Buyer reports “Invalid quote or signature. Scan the original merchant QR.” The change from tea to Tea leaves the numbers intact.
4. Back on the original card, [replay the clock](https://qhuynguyen0812-cyber.github.io/counterquote/seeker/#replay). Try 4 min 59 sec and 5 min, then one and two days. The page simulates these times locally. Leave the device clock alone.

## Reproduce the price separately

The [signed message](2026-12-13.txt) used [this stored daily price](../backend/rates/2026-12-13.json). Divide 45,000 by 1,489,354.388336499 VND per SOL, multiply by 1 billion and round to the nearest lamport. The result is 30,214,434 lamports. [Data provided by CoinGecko](https://www.coingecko.com/en/coins/solana).

The archive reproduces the historical calculation even after the phone stops checking that day. The app and this replay rely on the same publisher. The price can differ from a live execution price. No payment took place.

Run `node replay/check.mjs` in the repository root for an independent Node check of the three original messages. Run `node --test replay/test-window.cjs` to check the time boundaries, saved price and altered sample.

## Test conditions

- Android 11 emulator, original submitted build. APK SHA-256 `5361cbc043efd27d192592d6ad30ca638238642e39c009c411b5cc2cacd4efc3`.
- A test harness decoded the two published QR images and entered their exact text in Buyer. Both rendered outputs above were observed on 15 December. Only the two-day case reflects the date of this run. The precise times in the selector are simulated.
- This run exercised the text path. The earlier camera test is in the demo video. A physical Seeker remains untested.
- See the app's [time comparison](../app/src/main/java/com/counterquote/QuoteCard.kt), [UTC date filter](../app/src/main/java/com/counterquote/RateService.kt) and [screen messages](../app/src/main/java/com/counterquote/MainViewModel.kt).

package com.counterquote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneOffset

object RateService {
    internal fun snapshotPath(day: LocalDate, today: LocalDate): String {
        require(day.year in 1..9999 && !day.isAfter(today)) { "Invalid UTC reference day" }
        return "/rates/$day.json"
    }

    suspend fun fetch(day: LocalDate, fiat: Fiat): DailyRate = withContext(Dispatchers.IO) {
        val today = LocalDate.now(ZoneOffset.UTC)
        val url = BuildConfig.RATE_ORIGIN + snapshotPath(day, today)
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8000
            connection.readTimeout = 10000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "Counterquote/1.0 (Android)")
            require(connection.responseCode == 200) { "Daily reference unavailable (HTTP ${connection.responseCode})" }
            connection.inputStream.bufferedReader().use { input ->
                val json = JSONObject(input.readText())
                val observed = day.atStartOfDay(ZoneOffset.UTC).toEpochSecond()
                require(json.getString("asset") == "solana" && json.getString("source") == "CoinGecko")
                require(json.getString("day") == day.toString() && json.getLong("observedAt") == observed)
                DailyRate(fiat, day, observed, json.getJSONObject("prices").getString(fiat.name).toBigDecimal())
            }
        } finally {
            connection.disconnect()
        }
    }
}

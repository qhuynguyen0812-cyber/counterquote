"""Exercise the publisher without network access or wallet credentials."""
from datetime import date, datetime, timedelta, timezone
from decimal import Decimal
import unittest
from unittest.mock import patch
from urllib.error import HTTPError

import rates

DAY = date(2026, 12, 13)
STAMP = 1797120000
MIDNIGHT = STAMP * 1000
USD = Decimal("57.094399506294025")
VND = Decimal("1489354.388336499")
EXPECTED = {"USD": str(USD), "VND": str(VND)}
EMPTY = {"id": "solana"}


def chart(price):
    return {"prices": [[MIDNIGHT - 86400000, 11], [MIDNIGHT, price], [MIDNIGHT + 320000, 12]]}


class SnapshotTests(unittest.TestCase):
    def setUp(self):
        rates.daily_snapshot.cache_clear()
        self.addCleanup(rates.daily_snapshot.cache_clear)
        stub = patch.object(rates, "request_json")
        self.get = stub.start()
        self.addCleanup(stub.stop)

    def test_history_preferred(self):
        self.get.return_value = {"id": "solana", "market_data": {"current_price": {"usd": USD, "vnd": VND}}}
        ref = rates.daily_snapshot(DAY)
        self.assertEqual(ref["endpoint"], "history")
        self.assertEqual(ref["prices"], EXPECTED)
        self.get.assert_called_once_with("history?localization=false&date=13-12-2026")

    def test_metadata_only_uses_same_midnight_in_both_currencies(self):
        self.get.side_effect = [EMPTY, chart(USD), chart(VND)]
        ref = rates.daily_snapshot(DAY)
        self.assertEqual(ref, {"day": DAY.isoformat(), "source": "CoinGecko", "asset": "solana",
                                "endpoint": "market_chart", "prices": EXPECTED, "observedAt": STAMP})
        self.assertEqual([c.args[0] for c in self.get.call_args_list[1:]],
                         ["market_chart?vs_currency=" + f + "&days=90&interval=daily" for f in ("usd", "vnd")])
        self.assertEqual(rates.daily_snapshot(DAY), ref)
        self.assertEqual(self.get.call_count, 3)

    def test_ignore_chart_order(self):
        row = chart(USD)
        row["prices"].reverse()
        self.get.side_effect = [EMPTY, row, chart(VND)]
        self.assertEqual(rates.daily_snapshot(DAY)["prices"], EXPECTED)

    def test_no_partial_price_or_cached_failure(self):
        self.get.side_effect = [EMPTY, chart(USD), {"prices": [[MIDNIGHT + 1, VND]]},
                                EMPTY, chart(USD), chart(VND)]
        with self.assertRaises(ValueError):
            rates.daily_snapshot(DAY)
        self.assertEqual(rates.daily_snapshot(DAY)["prices"], EXPECTED)

    def test_duplicate_midnight_is_ambiguous(self):
        self.get.side_effect = [EMPTY, {"prices": [[MIDNIGHT, USD], [MIDNIGHT, USD]]}]
        with self.assertRaises(ValueError):
            rates.daily_snapshot(DAY)

    def test_no_timestamp_guessing(self):
        for stamp in (STAMP, MIDNIGHT + 1, MIDNIGHT - 1, float(MIDNIGHT), str(MIDNIGHT)):
            with self.subTest(stamp=stamp), self.assertRaises(ValueError):
                self.get.side_effect = [EMPTY, {"prices": [[stamp, USD]]}]
                rates.daily_snapshot(DAY)

    def test_not_solana(self):
        self.get.return_value = {"id": "other"}
        with self.assertRaises(ValueError):
            rates.daily_snapshot(DAY)
        self.assertEqual(self.get.call_count, 1)

    def test_no_chart_retry_on_rate_limit(self):
        self.get.side_effect = HTTPError("history", 429, "Too Many Requests", {}, None)
        with self.assertRaises(HTTPError):
            rates.daily_snapshot(DAY)
        self.assertEqual(self.get.call_count, 1)

    def test_incomplete_history_does_not_mix_endpoints(self):
        self.get.return_value = {"id": "solana", "market_data": {"current_price": {"usd": USD}}}
        with self.assertRaises(KeyError):
            rates.daily_snapshot(DAY)
        self.assertEqual(self.get.call_count, 1)

    def test_no_future_snapshots(self):
        with self.assertRaises(ValueError):
            rates.daily_snapshot(datetime.now(timezone.utc).date() + timedelta(days=1))
        self.get.assert_not_called()

    def test_precision(self):
        self.assertEqual(rates.price_string(Decimal("1E-8")), "0.00000001")
        for v in (None, True, 0, -2, "12", Decimal("Infinity"), Decimal("NaN"),
                  Decimal("1E-19"), Decimal("1E18"), Decimal("1000000.123456789123456789")):
            with self.subTest(value=v), self.assertRaises(ValueError):
                rates.price_string(v)

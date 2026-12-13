"""Serve dated CoinGecko SOL reference prices. Only the proxy contacts CoinGecko."""
import json
import os
import re
import sys
from datetime import date, datetime, timedelta, timezone
from decimal import Decimal
from functools import lru_cache
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen


BASE = "https://api.coingecko.com/api/v3/coins/solana/"


def request_json(path):
    headers = {"User-Agent": "Counterquote/1.0", "Accept": "application/json"}
    if key := os.environ.get("COINGECKO_DEMO_API_KEY"):
        headers["x-cg-demo-api-key"] = key
    with urlopen(Request(BASE + path, headers=headers), timeout=12) as response:
        return json.load(response, parse_float=Decimal)


def price_string(value):
    if isinstance(value, bool) or not isinstance(value, (Decimal, int)):
        raise ValueError("Expected a numeric SOL price")
    price = Decimal(value)
    if not price.is_finite() or price <= 0:
        raise ValueError("Invalid daily price")
    # The Android verifier reads plain decimal strings of at most 24 digits.
    digits = price.as_tuple()
    if price.adjusted() >= 18 or digits.exponent < -18 or len(digits.digits) + max(digits.exponent, 0) > 24:
        raise ValueError("Price outside Android precision")
    return format(price, "f")


def midnight_price(currency, observed):
    # A daily chart can end with a live point. Never select by array position.
    path = f"market_chart?vs_currency={currency}&days=90&interval=daily"
    data = request_json(path)
    matches = [value for stamp, value in data["prices"]
               if type(stamp) is int and stamp == observed * 1000]
    if len(matches) != 1:
        raise ValueError("Expected one exact 00:00 UTC price for " + currency)
    return price_string(matches[0])


@lru_cache(maxsize=8)
def daily_snapshot(day):
    if day > datetime.now(timezone.utc).date():
        raise ValueError("Future reference date")
    observed = int(datetime(day.year, day.month, day.day, tzinfo=timezone.utc).timestamp())
    payload = request_json("history?localization=false&date=" + day.strftime("%d-%m-%Y"))
    if payload["id"] != "solana":
        raise ValueError("Unexpected asset")
    # At rollover the history endpoint can return metadata before prices.
    # Use a single endpoint for the pair. Request failures still propagate.
    if payload.get("market_data") is None:
        prices = {k.upper(): midnight_price(k, observed) for k in ("usd", "vnd")}
        endpoint = "market_chart"
    else:
        current = payload["market_data"]["current_price"]
        prices = {k.upper(): price_string(current[k]) for k in ("usd", "vnd")}
        endpoint = "history"
    return {"asset": "solana", "source": "CoinGecko", "day": day.isoformat(),
            "observedAt": observed, "prices": prices, "endpoint": endpoint}


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        match = re.fullmatch(r"/rates/(\d{4}-\d{2}-\d{2})\.json", self.path)
        if not match:
            return self.send_error(404)
        try:
            day = date.fromisoformat(match[1])
        except ValueError:
            return self.send_error(400)
        today = datetime.now(timezone.utc).date()
        if day not in (today, today - timedelta(days=1)):
            return self.send_error(404)
        try:
            body = json.dumps(daily_snapshot(day)).encode()
        except (HTTPError, URLError, OSError, ValueError, TypeError, KeyError):
            return self.send_error(503, "Daily CoinGecko reference unavailable")
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "public, max-age=300")
        self.end_headers()
        self.wfile.write(body)


if __name__ == "__main__":
    if len(sys.argv) == 2:
        # Can also be run on a schedule to publish the same document on a static host.
        print(json.dumps(daily_snapshot(date.fromisoformat(sys.argv[1])), indent=2))
    else:
        ThreadingHTTPServer(("127.0.0.1", int(os.environ.get("PORT", 8765))), Handler).serve_forever()

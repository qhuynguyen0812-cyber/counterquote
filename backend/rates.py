"""Serve dated CoinGecko SOL reference prices. Only the proxy contacts CoinGecko."""
import json
import os
import re
import sys
from datetime import date, datetime, timedelta, timezone
from decimal import Decimal
from functools import lru_cache
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen


@lru_cache(maxsize=8)
def daily_snapshot(day):
    headers = {"User-Agent": "Counterquote/1.0", "Accept": "application/json"}
    if key := os.environ.get("COINGECKO_DEMO_API_KEY"):
        headers["x-cg-demo-api-key"] = key
    url = ("https://api.coingecko.com/api/v3/coins/solana/history?localization=false"
           + "&date=" + day.strftime("%d-%m-%Y"))
    with urlopen(Request(url, headers=headers), timeout=12) as response:
        payload = json.load(response, parse_float=Decimal)
    if payload["id"] != "solana":
        raise ValueError("Unexpected asset")
    prices = {}
    for currency in ("usd", "vnd"):
        price = Decimal(payload["market_data"]["current_price"][currency])
        if not price.is_finite() or price <= 0:
            raise ValueError("Invalid daily price")
        prices[currency.upper()] = format(price, "f")
    return {"asset": "solana", "source": "CoinGecko", "day": day.isoformat(),
            "observedAt": int(datetime(day.year, day.month, day.day, tzinfo=timezone.utc).timestamp()),
            "prices": prices}


def reference_bytes(day, today):
    if day > today:
        return None
    archive = Path(__file__).with_name("rates") / (day.isoformat() + ".json")
    try:
        return archive.read_bytes()
    except FileNotFoundError:
        if day < today - timedelta(days=1):
            return None
    return json.dumps(daily_snapshot(day)).encode()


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
        try:
            body = reference_bytes(day, today)
        except (HTTPError, URLError, OSError, ValueError, TypeError, KeyError):
            return self.send_error(503, "Daily CoinGecko reference unavailable")
        if body is None:
            return self.send_error(404)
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

#!/usr/bin/env python3
"""Crucible Earnings backend: AdMob earnings summary for the Android widget."""
import hmac, json, os, threading, time, urllib.parse, urllib.request
from datetime import datetime, timedelta, date
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from zoneinfo import ZoneInfo

ACCOUNT = os.environ.get("ADMOB_ACCOUNT", "accounts/pub-9080659165255670")
TZ = ZoneInfo("America/Detroit")
CACHE_SECONDS = int(os.environ.get("CACHE_SECONDS", "600"))
PORT = int(os.environ.get("PORT", "8080"))

def _secret(name, file_env):
    v = os.environ.get(name)
    if v:
        return v
    p = os.environ.get(file_env)
    if p and os.path.exists(p):
        return open(p).read().strip()
    return ""

def creds():
    cid = os.environ.get("ADMOB_CLIENT_ID")
    cs = os.environ.get("ADMOB_CLIENT_SECRET")
    if not (cid and cs):
        p = os.environ.get("ADMOB_CLIENT_FILE")
        if p and os.path.exists(p):
            c = json.load(open(p))["installed"]
            cid, cs = c["client_id"], c["client_secret"]
    rt = os.environ.get("ADMOB_REFRESH_TOKEN")
    if not rt:
        p = os.environ.get("ADMOB_TOKEN_FILE")
        if p and os.path.exists(p):
            rt = json.load(open(p)).get("refresh_token")
    return cid, cs, rt

API_KEY = _secret("EARNINGS_API_KEY", "EARNINGS_API_KEY_FILE")

_lock = threading.Lock()
_tok = {"value": None, "exp": 0}
_cache = {"data": None, "at": 0}

def access_token():
    if _tok["value"] and time.time() < _tok["exp"] - 120:
        return _tok["value"]
    cid, cs, rt = creds()
    data = urllib.parse.urlencode({"client_id": cid, "client_secret": cs, "refresh_token": rt,
                                   "grant_type": "refresh_token"}).encode()
    tok = json.load(urllib.request.urlopen("https://oauth2.googleapis.com/token", data, timeout=20))
    _tok["value"] = tok["access_token"]
    _tok["exp"] = time.time() + int(tok.get("expires_in", 3600))
    return _tok["value"]

def d(x):
    return {"year": x.year, "month": x.month, "day": x.day}

def fetch_rows(start, end):
    body = {"reportSpec": {
        "dateRange": {"startDate": d(start), "endDate": d(end)},
        "dimensions": ["DATE", "APP"],
        "metrics": ["ESTIMATED_EARNINGS", "IMPRESSIONS", "CLICKS"],
        "localizationSettings": {"currencyCode": "USD"}}}
    req = urllib.request.Request(
        "https://admob.googleapis.com/v1/%s/networkReport:generate" % ACCOUNT,
        data=json.dumps(body).encode(),
        headers={"Authorization": "Bearer " + access_token(), "Content-Type": "application/json"})
    items = json.load(urllib.request.urlopen(req, timeout=40))
    rows = []
    for it in items:
        r = it.get("row")
        if not r:
            continue
        dv, mv = r.get("dimensionValues", {}), r.get("metricValues", {})
        app = dv.get("APP", {})
        rows.append({
            "date": dv.get("DATE", {}).get("value", ""),
            "appId": app.get("value", ""),
            "app": app.get("displayLabel") or app.get("value", "Unknown"),
            "micros": int(mv.get("ESTIMATED_EARNINGS", {}).get("microsValue", 0) or 0),
            "impressions": int(mv.get("IMPRESSIONS", {}).get("integerValue", 0) or 0),
            "clicks": int(mv.get("CLICKS", {}).get("integerValue", 0) or 0),
        })
    return rows

def summarize(rows):
    micros = sum(r["micros"] for r in rows)
    imp = sum(r["impressions"] for r in rows)
    clicks = sum(r["clicks"] for r in rows)
    earn = micros / 1e6
    return {"earnings": round(earn, 6), "impressions": imp, "clicks": clicks,
            "ecpm": round(earn / imp * 1000, 4) if imp else 0.0}

def by_app(rows):
    groups = {}
    for r in rows:
        g = groups.setdefault(r["appId"], {"name": r["app"], "rows": []})
        g["rows"].append(r)
    out = []
    for app_id, g in groups.items():
        s = summarize(g["rows"])
        s.update({"app": g["name"], "appId": app_id})
        out.append(s)
    out.sort(key=lambda x: (-x["earnings"], -x["impressions"], x["app"]))
    return out

def ymd(x):
    return x.strftime("%Y%m%d")

def build():
    today = datetime.now(TZ).date()
    yest = today - timedelta(days=1)
    d7 = today - timedelta(days=6)
    month_start = today.replace(day=1)
    lm_end = month_start - timedelta(days=1)
    lm_start = lm_end.replace(day=1)
    start = min(lm_start, d7)
    rows = fetch_rows(start, today)
    def rng(a, b):
        return [r for r in rows if ymd(a) <= r["date"] <= ymd(b)]
    periods = {
        "today": (today, today),
        "yesterday": (yest, yest),
        "last7Days": (d7, today),
        "thisMonth": (month_start, today),
        "lastMonth": (lm_start, lm_end),
    }
    totals = {}
    for k, (a, b) in periods.items():
        s = summarize(rng(a, b))
        s["start"] = a.isoformat(); s["end"] = b.isoformat()
        totals[k] = s
    daily = []
    for i in range(6, -1, -1):
        day = today - timedelta(days=i)
        s = summarize(rng(day, day)); s["date"] = day.isoformat()
        daily.append(s)
    return {
        "currency": "USD",
        "timeZone": "America/Detroit",
        "date": today.isoformat(),
        "generatedAt": datetime.now(TZ).isoformat(timespec="seconds"),
        "totals": totals,
        "apps": {
            "today": by_app(rng(today, today)),
            "yesterday": by_app(rng(yest, yest)),
            "thisMonth": by_app(rng(month_start, today)),
        },
        "daily": daily,
    }

def get_data(force=False):
    with _lock:
        age = time.time() - _cache["at"]
        if _cache["data"] is not None and age < CACHE_SECONDS and not force:
            out = dict(_cache["data"]); out["cached"] = True; out["cacheAgeSeconds"] = int(age)
            return out
        try:
            data = build()
        except Exception:
            if _cache["data"] is not None:
                out = dict(_cache["data"]); out["cached"] = True; out["stale"] = True
                out["cacheAgeSeconds"] = int(age)
                return out
            raise
        _cache["data"] = data; _cache["at"] = time.time()
        out = dict(data); out["cached"] = False; out["cacheAgeSeconds"] = 0
        return out

class H(BaseHTTPRequestHandler):
    server_version = "CrucibleEarnings"
    def log_message(self, fmt, *args):
        # never log query strings or headers
        print("%s %s" % (self.command, urllib.parse.urlparse(self.path).path), flush=True)
    def send_json(self, code, obj):
        b = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)
    def do_GET(self):
        u = urllib.parse.urlparse(self.path)
        if u.path in ("/healthz", "/"):
            return self.send_json(200, {"ok": True, "service": "crucible-earnings"})
        if u.path in ("/api/earnings", "/earnings"):
            key = self.headers.get("X-Api-Key", "")
            auth = self.headers.get("Authorization", "")
            if not key and auth.startswith("Bearer "):
                key = auth[7:].strip()
            if not API_KEY or not hmac.compare_digest(key.encode(), API_KEY.encode()):
                return self.send_json(401, {"error": "unauthorized"})
            force = urllib.parse.parse_qs(u.query).get("refresh") == ["1"]
            try:
                return self.send_json(200, get_data(force))
            except urllib.error.HTTPError as e:
                return self.send_json(502, {"error": "admob_error", "status": e.code})
            except Exception as e:
                return self.send_json(502, {"error": "upstream_error", "type": type(e).__name__})
        return self.send_json(404, {"error": "not_found"})

if __name__ == "__main__":
    print("crucible-earnings listening on %d" % PORT, flush=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()

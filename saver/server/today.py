#!/usr/bin/env python3
"""One "today" for every screensaver in the house: the photos, the weather and a line of your own.

  today.py serve          asks for the weather every 15 minutes and answers on port 8095, in the home network only:
                          /today.json      {"day", "line", "weather", "weather_at", "tomorrow", "photos": [{"name", "size"}]}
                          /photos/<name>   one of those photos
  today.py show           what it would answer now

Reads settings.json beside it. Only "photos" has to be there:
  "photos"                             the folder with the .jpg files
  "place", "latitude", "longitude"     for the weather, such as "Chicago", 41.9, -87.6. It comes from open-meteo.com, which wants no account
  "lines"                              a text file with a line of your own: "label|name|text", such as "Tonight|Movie night|Popcorn at eight".
                                       With several lines each day has one, number <days since 1970> modulo <lines>, as in the launcher
  "line", "weather"                    files to write the day's line and the weather into, for other programs on this machine"""
import datetime, http.client, http.server, ipaddress, json, os, sys, threading, time, urllib.parse, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__)); PORT, EVERY = 8095, 900
SKY = {0: "Clear", 1: "Mostly Clear", 2: "Partly Cloudy", 3: "Cloudy", 45: "Fog", 48: "Fog", 51: "Light Drizzle", 53: "Drizzle", 55: "Drizzle", 56: "Freezing Drizzle", 57: "Freezing Drizzle", 61: "Light Rain", 63: "Rain", 65: "Heavy Rain",
       66: "Freezing Rain", 67: "Freezing Rain", 71: "Light Snow", 73: "Snow", 75: "Heavy Snow", 77: "Snow", 80: "Showers", 81: "Showers", 82: "Heavy Showers", 85: "Snow Showers", 86: "Snow Showers", 95: "Thunderstorms", 96: "Thunderstorms", 99: "Thunderstorms"}


def settings(path=HERE + "/settings.json"):
    """or ValueError, which says what is wrong"""
    try:
        with open(path, encoding="utf-8-sig") as f: s = json.load(f)
    except OSError: raise ValueError("no %s; it needs at least {\"photos\": \"the folder with your photos\"}" % path) from None
    except ValueError as e: raise ValueError("%s: %s" % (path, e)) from None
    if not isinstance(s, dict) or not isinstance(s.get("photos"), str): raise ValueError('%s: "photos" has to name the folder with your photos' % path)
    return s


def own_line(path, day):
    """the line of a day, "label|name|text" without the spaces around the bars, or an empty word"""
    try:
        with open(path, encoding="utf-8-sig", errors="replace") as f: lines = [l.strip() for l in f if l.strip()]
    except (OSError, TypeError): lines = []          # no such file, or none named
    return "|".join(p.strip() for p in lines[(day - datetime.date(1970, 1, 1)).days % len(lines)].split("|", 2)) if lines else ""


def weather_words(said, place):
    """("52\u00b0F \u00b7 Mostly Clear \u00b7 Chicago", "Tomorrow 69\u00b0F, Rain") from open-meteo's answer"""
    now, later = said["current"], said["daily"]; sky = lambda code: SKY.get(int(code), "")
    today = "  \u00b7  ".join(w for w in ("%d\u00b0F" % round(now["temperature_2m"]), sky(now["weather_code"]), place) if w)
    return today, ", ".join(w for w in ("Tomorrow %d\u00b0F" % round(later["temperature_2m_max"][1]), sky(later["weather_code"][1])) if w)


def ask_weather(s):
    query = urllib.parse.urlencode({"latitude": s["latitude"], "longitude": s["longitude"], "current": "temperature_2m,weather_code", "daily": "temperature_2m_max,weather_code", "temperature_unit": "fahrenheit", "timezone": "auto", "forecast_days": 2})
    with urllib.request.urlopen("https://api.open-meteo.com/v1/forecast?" + query, timeout=20) as r: return weather_words(json.load(r), s.get("place"))


def photos(folder):
    try: names = sorted(n for n in os.listdir(folder) if n.lower().endswith((".jpg", ".jpeg")) and not n.startswith("."))
    except OSError: names = []
    found = []
    for n in names:
        try: found.append({"name": n, "size": os.path.getsize(os.path.join(folder, n))})
        except OSError: pass          # gone since the folder was read
    return found


class Today:
    def __init__(self, s): self.s, self.weather, self.tomorrow, self.at, self.seen, self.day, self.written = s, "", "", 0, None, None, {}

    def age(self):
        """seconds since the weather was asked for; not by the clock, which may be put right in between"""
        return time.monotonic() - self.seen if self.seen is not None else 1e9

    def words(self, day):
        """(weather, tomorrow) while they hold: three hours, and "tomorrow" only on the day it was said"""
        return (self.weather, self.tomorrow if day == self.day else "") if self.age() < 3 * 3600 else ("", "")

    def answer(self, day=None):
        day = day or datetime.date.today(); weather, tomorrow = self.words(day)
        return {"day": day.isoformat(), "line": own_line(self.s.get("lines"), day), "weather": weather, "weather_at": int(self.at), "tomorrow": tomorrow, "photos": photos(self.s["photos"])}

    def write(self, what, text, at=None):
        """for the screensavers on this machine, whole or not at all; they look at how old the weather is"""
        path = self.s.get(what)
        if not path or self.written.get(what) == (text, at): return
        with open(path + ".new", "w", encoding="utf-8") as f: f.write(text)
        if at: os.utime(path + ".new", (at, at))
        os.replace(path + ".new", path); self.written[what] = text, at

    def turn(self):
        """once a minute: the day's line, and the weather when it is due or the day is new"""
        day = datetime.date.today(); line = own_line(self.s.get("lines"), day)
        if line or "line" in self.written: self.write("line", line)          # without a line of ours, one that somebody else wrote stays
        if "latitude" in self.s and (self.age() >= EVERY or day != self.day):
            try: self.weather, self.tomorrow = ask_weather(self.s); self.at, self.seen, self.day = time.time(), time.monotonic(), day
            except (OSError, ValueError, KeyError, IndexError, TypeError, http.client.HTTPException): pass          # the old one stays until it is 3 hours old
        weather, tomorrow = self.words(day)
        if weather: self.write("weather", weather + "\n" + tomorrow, self.at)


def at_home(address):
    try: a = ipaddress.ip_address(address)
    except ValueError: return False
    return a.is_private or a.is_loopback


def handler(today):
    class Handler(http.server.BaseHTTPRequestHandler):
        timeout = 30
        def do_GET(self):
            if not at_home(self.client_address[0]): return self.send_error(403)
            path = urllib.parse.unquote(urllib.parse.urlsplit(self.path).path); found = today.answer() if path == "/today.json" else None
            if found is not None: return self.give(json.dumps(found).encode(), "application/json")
            name = path[len("/photos/"):] if path.startswith("/photos/") else None
            if name not in [p["name"] for p in photos(today.s["photos"])]: return self.send_error(404)      # only what is in the list: no way out of the folder
            with open(os.path.join(today.s["photos"], name), "rb") as f: self.give(f.read(), "image/jpeg")
        def give(self, data, kind):
            self.send_response(200); self.send_header("Content-Type", kind); self.send_header("Content-Length", str(len(data))); self.end_headers()
            try: self.wfile.write(data)
            except OSError: pass
        def log_message(self, *_): pass
    return Handler


def main(argv):
    if argv not in (["show"], ["serve"]): print(__doc__); return 2
    try: today = Today(settings())
    except ValueError as e: print(e, file=sys.stderr); return 1
    if argv == ["show"]:
        today.turn(); said = today.answer(); said["photos"] = "%d photos" % len(said["photos"]); print(json.dumps(said, ensure_ascii=False, indent=1)); return 0
    server = http.server.ThreadingHTTPServer(("0.0.0.0", PORT), handler(today)); server.daemon_threads = True
    answers = threading.Thread(target=server.serve_forever, daemon=True)
    while True:
        try: today.turn()
        except Exception as e: print(repr(e), file=sys.stderr)          # whatever it was, the next minute is another try
        if not answers.ident: answers.start()          # not before the first weather is there: who asks now waits 15 minutes until the next time
        time.sleep(60)


if __name__ == "__main__": sys.exit(main(sys.argv[1:]))

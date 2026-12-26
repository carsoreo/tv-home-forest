import datetime, http.client, http.server, json, os, sys, tempfile, threading, time, unittest
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__))); import today as t

SAID = {"current": {"temperature_2m": 51.6, "weather_code": 1}, "daily": {"temperature_2m_max": [60, 69.2], "weather_code": [3, 63]}}

class Today(unittest.TestCase):
    def setUp(self):
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup); self.d = d.name; os.mkdir(self.d + "/p")
        for n, b in (("p/A b - C.jpg", b"abc"), ("p/.hidden.jpg", b"x"), ("p/note.txt", b"x"), ("lines.txt", "Tonight | Movie night|Popcorn at eight\nCafé|Noon\n\nRest\n".encode()), ("secret.jpg", b"no")):
            with open(self.d + "/" + n, "wb") as f: f.write(b)
        self.t = t.Today({"photos": self.d + "/p", "lines": self.d + "/lines.txt", "line": self.d + "/line.txt", "weather": self.d + "/weather.txt", "place": "Chicago", "latitude": 0, "longitude": 0})
        old = t.ask_weather; self.addCleanup(setattr, t, "ask_weather", old); t.ask_weather = lambda s: t.weather_words(SAID, s["place"])
    def test_line(self):
        day = datetime.date(1970, 1, 1); self.assertEqual([t.own_line(self.d + "/lines.txt", day + datetime.timedelta(n)) for n in range(4)], ["Tonight|Movie night|Popcorn at eight", "Café|Noon", "Rest", "Tonight|Movie night|Popcorn at eight"])
        for none in ("/none", None): self.assertEqual(t.own_line(none, day), "")
        with open(self.d + "/one.txt", "wb") as f: f.write(b"\xef\xbb\xbfA|B|C|D\r\n")
        self.assertEqual(t.own_line(self.d + "/one.txt", day), "A|B|C|D")
    def test_off_without_settings(self):
        """photos alone are enough: no line, no weather, nobody is asked, and somebody else's line stays"""
        with open(self.d + "/line.txt", "w") as f: f.write("theirs")
        def never(s): raise AssertionError("asked")
        t.ask_weather = never; only = t.Today({"photos": self.d + "/p", "line": self.d + "/line.txt"}); only.turn(); a = only.answer()
        self.assertEqual((a["line"], a["weather"], len(a["photos"])), ("", "", 1))
        with open(self.d + "/line.txt") as f: self.assertEqual(f.read(), "theirs")
    def test_settings(self):
        def read(b):
            with open(self.d + "/s.json", "wb") as f: f.write(b)
            return t.settings(self.d + "/s.json")
        self.assertEqual(read(b'\xef\xbb\xbf{"photos": "/p"}'), {"photos": "/p"})
        for bad in (b"", b"{", b"[]", b"{}", b'{"photos": 3}'):
            with self.assertRaises(ValueError, msg=bad): read(bad)
        with self.assertRaisesRegex(ValueError, "photos"): t.settings("/none/settings.json")
    def test_away_is_refused(self):
        old = t.at_home; self.addCleanup(setattr, t, "at_home", old); t.at_home = lambda a: False
        s = http.server.ThreadingHTTPServer(("127.0.0.1", 0), t.handler(self.t)); threading.Thread(target=s.serve_forever, daemon=True).start(); self.addCleanup(s.server_close); self.addCleanup(s.shutdown)
        c = http.client.HTTPConnection("127.0.0.1", s.server_port, timeout=5); c.request("GET", "/today.json"); self.assertEqual(c.getresponse().status, 403); c.close()
    def test_a_line_taken_back(self):
        self.t.turn(); os.remove(self.d + "/lines.txt"); self.t.turn()
        with open(self.d + "/line.txt") as f: self.assertEqual(f.read(), "")
    def test_words(self): self.assertEqual(t.weather_words(SAID, "Chicago"), ("52°F  ·  Mostly Clear  ·  Chicago", "Tomorrow 69°F, Rain"))
    def test_turn_and_answer(self):
        self.t.turn(); a = self.t.answer(); self.assertEqual((a["weather"][:4], a["photos"]), ("52°F", [{"name": "A b - C.jpg", "size": 3}]))
        self.assertTrue(a["line"])
        with open(self.d + "/line.txt", encoding="utf8") as f: self.assertEqual(f.read(), a["line"])
        with open(self.d + "/weather.txt", encoding="utf8") as f: self.assertEqual(f.read(), a["weather"] + "\n" + a["tomorrow"])
        self.assertAlmostEqual(os.path.getmtime(self.d + "/weather.txt"), self.t.at, 1)
        self.t.seen -= 4 * 3600; self.assertEqual(self.t.answer()["weather"], "")
    def test_tomorrow_only_on_its_day(self):
        self.t.turn(); day = datetime.date.today(); self.assertTrue(self.t.answer(day)["tomorrow"]); a = self.t.answer(day + datetime.timedelta(1)); self.assertEqual((a["tomorrow"], a["weather"][:4]), ("", "52°F"))
        self.t.day -= datetime.timedelta(1); t.ask_weather = lambda s: ("60°F", "Tomorrow 1°F"); self.t.turn(); self.assertEqual(self.t.answer()["weather"], "60°F")          # a new day: asked again at once
    def test_a_new_day_without_an_answer(self):
        def fail(s): raise http.client.IncompleteRead(b"")
        self.t.turn(); self.t.day -= datetime.timedelta(1); t.ask_weather = fail; self.t.turn()
        with open(self.d + "/weather.txt", encoding="utf8") as f: self.assertEqual(f.read(), "52°F  ·  Mostly Clear  ·  Chicago\n")
    def test_a_clock_put_right(self):
        self.t.turn(); self.t.at += 5 * 3600; self.t.seen -= t.EVERY; t.ask_weather = lambda s: ("60°F", ""); self.t.turn(); self.assertEqual(self.t.answer()["weather"], "60°F")
    def test_broken_files(self):
        with open(self.d + "/lines.txt", "wb") as f: f.write(b"Caf\xe9|x\n")
        self.assertTrue(t.own_line(self.d + "/lines.txt", datetime.date(1970, 1, 1)).endswith("|x"))
        old = os.path.getsize; self.addCleanup(setattr, os.path, "getsize", old)
        def gone(p): raise FileNotFoundError(p)
        os.path.getsize = gone; self.assertEqual(self.t.answer()["photos"], [])
    def test_no_weather_is_no_error(self):
        def fail(s): raise OSError
        t.ask_weather = fail; self.t.turn(); self.assertEqual(self.t.answer()["weather"], "")
    def test_who_may_ask(self): self.assertEqual([t.at_home(a) for a in ("192.168.1.21", "127.0.0.1", "10.0.0.2", "8.8.8.8", "x")], [True, True, True, False, False])
    def test_serves_only_the_photos(self):
        s = http.server.ThreadingHTTPServer(("127.0.0.1", 0), t.handler(self.t)); threading.Thread(target=s.serve_forever, daemon=True).start(); self.addCleanup(s.server_close); self.addCleanup(s.shutdown)
        def get(path): c = http.client.HTTPConnection("127.0.0.1", s.server_port, timeout=5); c.request("GET", path); r = c.getresponse(); b = r.read(); c.close(); return r.status, b
        self.assertEqual(get("/photos/A%20b%20-%20C.jpg"), (200, b"abc")); self.assertEqual(json.loads(get("/today.json")[1])["photos"][0]["name"], "A b - C.jpg")
        for bad in ("/", "/photos/", "/photos/../secret.jpg", "/photos/..%2Fsecret.jpg", "/photos/.hidden.jpg", "/photos/note.txt", "/secret.jpg", "/lines.txt"): self.assertEqual(get(bad)[0], 404, bad)

if __name__ == "__main__": unittest.main()

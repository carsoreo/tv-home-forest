# Forest Photos: the server

[`saver/server/today.py`](../saver/server/today.py) is one file and needs only Python 3. It answers on port 8095, in the home network only.
`python3 today.py show` prints what it would answer now.

It runs until its window is closed. On Linux this line in `crontab -e` starts it with the computer:

```
@reboot python3 /home/you/tv-home-forest/saver/server/today.py serve
```

On Windows it is `python today.py serve`, a folder in `settings.json` is written `"C:/Users/you/tv-photos"`, with `/`, and a task "At log on" in the
Task Scheduler starts it.

A firewall on that computer has to let port 8095 in from the home network.

## settings.json

Only `photos` has to be there. What is missing is off. It is read when `today.py` starts.

```json
{
  "photos": "/home/you/tv-photos",
  "place": "Chicago", "latitude": 41.9, "longitude": -87.6,
  "lines": "/home/you/lines.txt"
}
```

| Key | |
|---|---|
| `photos` | The folder with your `.jpg` files, best at 1920 x 1080. A name such as `Coast_02 - Morning Fog.jpg` shows "Morning Fog", `5-4-2026_0123.jpg` shows "May 2026", others nothing |
| `place`, `latitude`, `longitude` | For the weather, from open-meteo.com, in °F |
| `lines` | A text file with [a line of your own](#a-line-of-your-own) |
| `line`, `weather` | Files to write the day's line and the weather into, if other programs on that computer want them. The screensavers of [batocera-forest](https://github.com/carsoreo/batocera-forest) and [kodi-forest-theme](https://github.com/carsoreo/kodi-forest-theme) read such a `line.txt` |

## A line of your own

Label, name and text, with `|` between them. With two parts the label is left out, with one the name too.

```
Tonight|Movie night|Popcorn at eight
```

- **Several lines:** each day has one, and after the last the first comes again. Seven lines come round every week
- **Off:** take `lines` out of `settings.json` and start `today.py` again. If you had it write a `line.txt`, delete that file
- **On Home too:** the launcher has no internet access and does not read this file. Put the same lines into the theme's
  [`lines`](../themes/README.md#a-line-of-your-own); both count the days alike and show the same one

## A server of your own

| Address | Answer |
|---|---|
| `/today.json` | `day` (`2026-12-23`), `line` (`Tonight\|Movie night\|Popcorn at eight`), `weather` (`52°F · Partly Cloudy · Chicago`), `weather_at` (seconds since 1970), `tomorrow` (`Tomorrow 69°F, Rain`), `photos` (a list of `name` and `size` in bytes); each may be missing |
| `/photos/<name>` | The photo |

- The line and `tomorrow` show only on their `day`, the weather for three hours
- The TV keeps at most 500 photos and 500 MB, and none over 10 MB
- Plain `http://` works for addresses in the home network, such as `192.168.1.20` or `server.local`. All others need `https://`

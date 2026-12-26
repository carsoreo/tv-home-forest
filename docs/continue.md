# The last film and the last game, on Home

Two tiles on Home: the film or episode that was stopped last on a [Batocera](https://batocera.org) box beside the TV, and the game that was played last.
One press starts it where it was and shows the box's input. With Home in rows the one with the focus shows its picture in the lava lamp.

It is off, and not even in the launcher, unless you build it in. It needs
[batocera-phone-remote](https://github.com/carsoreo/batocera-phone-remote) 1.0.0 or newer on the box. Without a Batocera box you do not need this page.

The game works with that alone. The film or episode needs Kodi with the add-on Fen Light on the box: films of Kodi's own library are not found.
[What it was tried on](https://github.com/carsoreo/batocera-phone-remote#tried-on)

## Setting it up

1. The launcher with this part, from the computer you installed it with. Say it again with every later install:

   ```sh
   CONTINUE_CARDS=1 TV_HOST=192.168.1.30 launcher/build-and-install.sh
   ```

   ```powershell
   powershell -ExecutionPolicy Bypass -File launcher\build-and-install.ps1 -TvHost 192.168.1.30 -ContinueCards
   ```

2. A code, good for three minutes. In a terminal on the box, or over ssh: `/userdata/system/services/phone_remote code`
3. Address of the box and code to the TV, after `adb connect` with the TV's address. The box knows by its cable which HDMI input it is on; if it does not, add `--ei hdmi 2`:

   ```sh
   adb shell am start -n com.gathin.tvhome/.GoOnSetupActivity --es address 192.168.1.20 --es code 12345678
   ```

   Or on the TV: hold OK on Settings > Launcher settings > Continue.

Give the box a fixed address in the router: the TV does not look for it when it moves. **Off again:** the same screen, "Turn off", and
on the box `/userdata/system/services/phone_remote forget "TV home screen"` (`phones` in place of `forget` lists the names).

## Where they stand

In a theme with [`rows`](../themes/README.md#home-in-rows), where its `"continue"` is. A tile of your own can open something on the box, besides showing its input:

```json
{ "name": "Games", "line": "HDMI 1", "icon": "game", "color": "#FF616B", "input": 1, "box": "menu" }
```

| `"box"` | A press |
|---|---|
| `"menu"` | shows the input and has the box go to its games menu |
| `"kodi"` | shows the input and has the box open Kodi |

When a game or a film is on, paused ones too, or something is starting, the box leaves it alone and the press only shows the input. `input` in the theme
counts until the box is set up; then it is the input chosen there. In a launcher without this part such a tile just shows its input.

In a theme without `rows` they are two cards between the clock and the dock. With `rows_below_dock` above 0 there is no room for them. With the TV's larger
text they take the place of the line of your own under the clock.

## What is shown when

| The box | Home shows |
|---|---|
| is there, nothing on | the film or episode with its percent, the game with its console, and how long ago |
| plays something, whoever started it | one tile with its name: "On now" or "Paused". A press only shows the input |
| is starting something | one tile, "Starting" |
| is off, asleep or out of reach | nothing. The tiles go within about a minute, and with the first press that gets no answer |
| does not know the TV any more | nothing |
| has `continue` off or `recent` at 0 in the remote's settings | what is on, nothing else |
| has `recent_own` on | only what was started from this TV |

- An episode that was seen to its end gives the next one, if that has been on already.
- Nothing older than 30 days. A game whose file is gone is not in the box's list.

## How it holds together

**What was last** is known by the box only: Batocera's game list, and the files of Kodi's add-on Fen Light. The phone remote reads both already for its
own first page. `/api/last` is that in short, with the age in seconds by the box's clock, so a wrong clock on the TV does not matter.

The box could have sent it in the daily file for the screensaver (`today.json`). It does not: anybody at home may read that one, and it would say
yesterday's film all day. So the TV asks, while Home is in front: at once, then every 20 seconds. No answer for 45 seconds and the tiles go. After waking the
TV asks again after 1.5, 3, 6 and 12 seconds, as Wi-Fi takes a moment.

**What starts it** is the phone remote too, with the same question that a phone sends. It has one start at a time and never stops what is on
unless it is told to, and the TV never tells it. So a second press does no harm: the box says that it is busy, the TV looks what is on, and if that is what was
pressed it shows the input. The same look settles a question whose answer was lost on the way.

**The input** is opened by the launcher, the way its Inputs menu does it. The box may send the same through the TV's remote service; the second one changes nothing.
Waking brings that input back like any other.

**When it comes to nothing,** a film without a source or a game that ends at once, the box says so after a while, and the TV shows it as a short
message over the picture.

## Safety

- The TV is let in like a phone: a code that only the box shows, then a pass of its own, which `phone_remote forget` ends. Without a pass nothing is told or started
- Home asks by itself, and while the box is off another device can get its address. So whoever answers there first shows that he knows the pass, without
  it being sent, and again after a silence, at another address and in another network. A stranger gets no pass, and nothing is shown.
- The usual build has no internet permission and none of this code. This one asks the set address only, over plain HTTP as phones do, and
  takes no address outside a home network
- No title in the log of the TV or the box. Pictures come from the box, out of what Kodi has shown already; TMDB is not asked
- The setup screen opens from the launcher and over adb, not from other apps
- **Who sees Home sees the titles.** `continue` off in the remote's settings, or none of this at all, if that is not wanted

## What it cannot do

- Wake a box that is off
- Tell that a film has no source before it is tried
- Know what was watched in the TV's own apps
- Find an episode that came out in the last days, until Fen Light has asked for the show again

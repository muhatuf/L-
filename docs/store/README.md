# Store pictures

Everything to upload to the stores is on the **`store-shots`** branch:
https://github.com/muhatuf/L-/tree/store-shots — or all of it as one zip:
https://github.com/muhatuf/L-/archive/refs/heads/store-shots.zip

| On the branch | What | Where it goes |
|---|---|---|
| `play/feature-graphic.png` | 1024 × 500 banner | Play Console → Store listing → **Feature graphic** |
| `play/fr/`, `play/en/` | 8 phone screenshots, 1080 × 1920, with captions | Play Console → Store listing → **Phone screenshots** (French listing; English translation) |
| `appstore-fr/`, `appstore-en/` | 8 screenshots, 1320 × 2868, with captions | App Store Connect → the version → **iPhone 6.9" Display** (French; English localization) |
| `iphone-fr/`, `iphone-en/` | the same iPhone screens without captions | spare |
| `logs/` | what the iPhone app printed while running | for debugging |

The Play icon is `docs/store/play-icon-512.png` (in this folder), and the
store texts are in `listing.md`. The pictures are numbered in upload order,
strongest first: Now, Move, What's on, Tides, Tonight, Discover, Map,
Essentials.

## Making them again

Do it after the screens change, and before a release.

**iPhone (anyone):** GitHub → **Actions** → **iPhone screenshots** →
**Run workflow**. In about half an hour it builds the app, runs it in Apple's
simulator on a 6.9-inch iPhone at Le Havre town hall with the clock at 14:30
(afternoon light, buses running), takes every screen in French and English,
adds the captions and replaces the iPhone folders on the branch. The
`play/` folder is kept. If the app crashes, the run fails and says on which
screen.

**Android (on a PC with the emulator; for a developer):**

```
adb shell pm clear io.github.muhatuf.lhgo
adb shell pm grant io.github.muhatuf.lhgo android.permission.ACCESS_FINE_LOCATION
adb emu geo fix 0.1077 49.4938          # Le Havre town hall
adb shell wm size 1080x1920             # 9:16, what Play features
adb root && adb shell settings put global auto_time 0
adb shell date -u 120513302026.00       # 14:30 in Paris (UTC+1 in winter)
adb shell settings put system time_12_24 24
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1430
adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile hide
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
```

Set the language in the app (Pratique → Français / Essentials → English),
then for each screen (`now`, `move`, `discover`, `explore`, `essentials`,
`map:see`, `tides`, `evening`):

```
adb shell am start -S -n io.github.muhatuf.lhgo/.MainActivity -e start move
adb exec-out screencap -p > raw/2-move.png      # after ~15 s
```

On the map, tap − twice first for a wider view. Then add the captions and
make the banner:

```
python tools/store_frames.py frames raw play/fr play fr
python tools/store_frames.py feature play/feature-graphic.png
```

Put the results in `play/` on the `store-shots` branch. Afterwards,
`adb shell wm size reset` and `settings put global auto_time 1`.

Captions live in `tools/store_frames.py` (`CAPTIONS`); the app opens a given
screen through `App(start)`: `-e start …` on Android, `-LHGO_START …` on iOS.

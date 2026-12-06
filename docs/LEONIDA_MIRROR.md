# Leonida subtitle-window mirror (experimental)

TV APK **0.3.0** and Mac **0.7.0** add `leonida-tv-mirror`. This captures the two
observed Leonida subtitle windows (`Leonida Sub TH overlay` and
`Leonida Sub TH overlay history`) belonging to `th.leonidasub.app`. It preserves their
rendered text, font, color, background and placement relative to Remote Play. It does
not capture the entire display, game video, Leonida settings, or its translation library.
Other overlay window names are deliberately excluded until verified.

คู่มือภาษาไทยตั้งแต่ติดตั้งและตั้งค่า Leonida: [เริ่มใช้งาน Leonida](LEONIDA.md)

## Run

1. Install `playthai-bridge-tv-0.3.0-debug.apk` over the previous locally signed APK.
2. Start Service on TV; enable Thai Audio only if also using `--audio`.
3. Keep Mac unlocked, Remote Play connected and visible, and Leonida subtitles enabled.
4. Stop the old `leonida-tv-bridge` or OCR publisher. Only run one visual publisher.
5. From the repo root, with `PS5_TV_TOKEN` set:

```sh
uv run --project apps/mac-translator leonida-tv-mirror --target TV_IP
# Optional experimental app audio:
uv run --project apps/mac-translator leonida-tv-mirror --target TV_IP --audio
```

Windowed Remote Play uses a **28 point titlebar inset** based on the inspected Mac window.
Use `--titlebar 0` for a borderless/fullscreen source; if the captured titlebar differs,
set its height explicitly. Position is normalized to the game content, then letterboxed
on the TV with the same aspect ratio. TV overscan, unusual aspect ratios and OS bars can
still require calibration. Classic text size/opacity/safe-area presets do not modify
image mirror mode; change the subtitle style in Leonida instead.

## Timing and privacy

The sender captures fresh overlay snapshots sequentially (no queue), with a minimum
250ms interval. Actual initial live capture was **663ms for two windows**, so current
refresh rate is capture-limited, not guaranteed 4fps. Captures taking over one second
are discarded/cleared. Each frame expires after 1.5s without updates; empty scenes clear
immediately. Source disappearance clears or stops; errors never fall back to desktop
capture. Ctrl-C clears the scene. Images normally remain in memory and are not logged.
No translation API is used and this mode does not translate text Leonida fails to show.

`POST /v1/frame` uses existing bearer authentication/LAN restrictions, bounded JSON <=1MiB,
up to eight PNG layers <=256KiB each, and <=2,073,600 total decoded pixels. Each scene
replaces the entire previous scene, so removed subtitle windows do not linger. Audio and
legacy captions retain their original 8KiB limits. APK 0.2.0 rejects this endpoint with
404; the mirror command exits with an upgrade message rather than silently falling back.

## Verification

- Live capture verified both main Thai caption and gray history caption, including placement.
- Python 77 tests pass, Ruff and mypy pass; Android frame parser/HTTP tests cover auth,
  scene replacement, invalid geometry and oversized image dimensions.
- A Thai synthesized test phrase was heard by the user on TV with APK 0.2.0 on Nov 30.
  This proves the PCM transport/playback path, not Leonida-specific TTS capture.
- Generic Android emulator: both actual captured layers rendered with transparency; 1.5s
  expiry and explicit empty-scene clear removed the overlay. Physical TV alignment and HDMI behavior
  still need installation and inspection on the physical TV. Live Leonida audio capture later produced a nonzero signal (peak 0.400);
  intelligibility and end-to-end delay remain unverified. Audio is optional and defaults off.

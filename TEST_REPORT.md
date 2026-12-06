# Test report — 2026-11-22

**Physical BRAVIA 9 + PS5 HDMI: NOT TESTED.** No physical TV/PS5 was attached.

Environment: Apple Silicon M4 Max, macOS 26.7 arm64; Python 3.12.8; Android SDK 35;
Gradle 8.11.1; Android Studio bundled JDK; generic Android 16/API 36 arm64 emulator.
The emulator uses a phone system image at 1920×1080 / 160dpi, not Sony/Android TV firmware.

| Verification | Result |
|---|---|
| `./gradlew assembleDebug lintDebug testDebugUnitTest` | PASS; APK built; 4 JUnit tests; lint 0 errors, 6 localization warnings |
| `uv sync --locked` | PASS; uv.lock resolves 24 packages |
| `uv run pytest -q` | PASS; 21 tests |
| `uv run ruff check .` / `ruff format --check .` | PASS |
| `uv run mypy --config-file pyproject.toml src` | PASS; 8 source files |
| `uv run ps5-thai-sub run --demo --demo-once` | PASS; three Thai fixture captions; no microphone or AI used |
| Demo with emulator target via ADB-forwarded TCP | PASS; authenticated health 200; all three captions acknowledged |
| `scripts/emulator_smoke.py --serial emulator-5556` | PASS; local test, background rendering, 401 auth, UTF-8, dedup, real WindowManager expiry/hide, Stop closes listener |
| Browser fallback | PASS; HTTP 200 and Thai text observed in BrowserOS; host/expiry tests automated |
| `uv build` | PASS; wheel and sdist; wheel includes viewer.html |
| `ps5-thai-sub devices` | PASS; Core Audio lists built-in microphone |
| Microphone open/close | PASS; 300ms in-memory 16kHz mono capture; no recording saved or content logged |
| Actual Whisper ASR | PASS; whisper.cpp 1.9.5 / base.en transcribed synthesized English |
| Actual AI → emulator transport | PASS; Gemma 3 4B via Ollama, three synthetic English samples; see JSON |
| Actual game audio accuracy / TV speaker pickup | NOT TESTED |
| Physical HDMI, HDR, VRR, Game Mode, DualSense, standby | NOT TESTED |
| Hosted GitHub Actions / draft PR | NOT RUN / NOT OPENED; no remote configured |

## Real-model smoke, not microphone latency

[scripts/ai_smoke.py](scripts/ai_smoke.py) uses macOS `say` to create disposable **synthetic**
WAV files, then calls real Whisper ASR and real Gemma translation and publishes to the
emulator. The client microphone path never writes recordings. No cloud keys were used.

Recorded warm processing-only p50 **0.196s**, p95 **0.211s**,
**n=3** on this Mac. This tiny synthetic sample excludes microphone capture, VAD silence
wait and physical display rendering. It does NOT establish the ≤3s gameplay median goal.
Actual end-of-utterance-to-caption p50/p95 remains NOT TESTED; the runtime logs that metric
at publish acknowledgement, not actual panel composition. See [raw fixture evidence](docs/evidence/ai-smoke.json).

Model smoke output differs from golden mock translations; exact golden equality is not
required of an AI model. No fluent-reader/game-dialogue acceptance is claimed.

## Problems found and resolved

- Existing emulator stayed RUNNING_LOCKED and could not launch installed apps. A separate
  disposable AVD was created; original AVD data was not wiped. Fresh AVD launched correctly.
- Homebrew whisper-server 1.9.5 did not accept upstream-master `--no-context`; tested command
  omits it. Do not assume master documentation exactly matches an installed release.
- TV shutdown can close HTTP mid-response. Publisher now retries TransportError (including
  RemoteProtocolError); regression test covers bounded retry and preserves caption ID.
- A single JSON context message confused a model and repeated earlier dialogue. Replaced
  with explicit user/assistant translation history plus current user line. A conservative
  echo guard skips repeated previous translations; regression test covers this. The final
  three-sample smoke translates all current lines, but broader hallucination risk remains.
- Qwen 1.5B and 7B produced awkward Thai in exploratory tests. Gemma 3 4B is the documented
  default. Rejected Qwen downloads were removed; Gemma and base.en remain for use.

## Evidence and artifacts

- [M0 Thai overlay over emulator home](docs/evidence/emulator-m0.png)
- [Authenticated LAN overlay](docs/evidence/emulator-lan.png)
- [Real AI samples and timing](docs/evidence/ai-smoke.json)
- APK: `artifacts/tv-overlay-debug.apk` (also normal Gradle output).
- SHA256: `9563f95011b890877527ac6069633dc5758287b5f890148a0632e001f5640acd`
- Python wheel: `artifacts/dist/ps5_thai_sub-0.1.0-py3-none-any.whl`.
- Source/patch handoff: `artifacts/ps5-thai-subtitles-handoff.zip` after final packaging.

Gradle detailed reports are under `apps/tv-overlay/build/reports/`. Screenshots show a
generic Android home screen, never a claimed BRAVIA HDMI result. Manual worksheet:
[docs/MANUAL_ACCEPTANCE.md](docs/MANUAL_ACCEPTANCE.md).

## Local environment changes

Installed whisper.cpp via Homebrew (including dependency installation/upgrades reported
by Homebrew), downloaded base.en into ignored artifacts/models, and Gemma 3 4B into
Ollama's local model store. uv environment and Gradle outputs are ignored. Test servers
and disposable emulator are stopped at handoff; existing Ollama service remains running.

## Follow-up: physical user report and Remote Play OCR

After the original report, the user reported Thai overlay visible over the PS5 HDMI image
on their BRAVIA. Record this as **USER-REPORTED PASS**, not an independently observed device
test. The updated APK also returned authenticated health 200 and accepted captions from
this Mac on the physical LAN. Other video modes/controller/standby checks remain pending.

Remote Play OCR follow-up: 27 Python tests pass; Ruff and mypy pass. Native Vision bitmap
self-test and actual ScreenCaptureKit test-window crop pass. Synthetic window OCR → real
Gemma translation → physical TV acknowledgement passed. The signed/notarized Sony Remote
Play package was installed per-user and opened. Screen Recording preflight returned allowed.
No actual Remote Play game stream has been tested yet: user sign-in/connect is required.
The microphone session was stopped; OCR is not auto-started on the sign-in screen.

Remote Play connection follow-up: actual window capture reached the PS5 video. A native
WindowServer initialization assertion was found and fixed by initializing NSApplication
before ScreenCaptureKit. Three actual Remote Play capture/OCR calls then succeeded.
The PS5 controller-user chooser covered the game, so continuous translation remains
paused until the user dismisses it. No actual game subtitle translation is claimed yet.
The one diagnostic calibration screenshot was deleted after inspection.

## User-selected model default

Version 0.2.1 sets OpenThai as default and adds `openthai` / `gemma` presets plus a
`models` command. CLI overrides environment; environment overrides the default. Both
input modes share resolution. 33 Python tests, Ruff and mypy pass. This preference
change does not revise the comparative translation-quality findings.

## Remote Play direct audio (v0.3.0)

Added application-filtered ScreenCaptureKit PCM capture. Native helper compiled; actual
Remote Play 5s capture initially silent, then after user reconnect produced 256 frames,
57 over the energy gate and peak 0.0720. Whisper, OpenThai and TV readiness passed.
40 Python tests, Ruff/mypy and wheel build validate framing, backpressure, silence,
chunk cap, errors and cleanup. See docs/REMOTE_PLAY_AUDIO.md for scope and limitations.

Live app-audio run: two real captured-audio utterances completed Whisper → OpenThai → authenticated TV acknowledgement; end-of-utterance-to-ack 0.56–0.60 seconds. This excludes utterance collection time and panel rendering, and does not establish transcription/translation accuracy. No dialogue content was included in the client log.

Speech filtering 0.3.1: strict WebRTC speech gate for Remote Play audio plus sound/lyric cue removal before translation. 48 Python tests pass; mypy passes. Includes loud non-speech rejection with a controlled detector, actual detector silence rejection, and cue preservation/removal tests. Real-game music/speech discrimination is not yet validated.

0.3.2 latency tuning: app audio collection cap 4s → 2s; silence finalization 500ms → 300ms; stage timings added without dialogue logs. Strict speech filtering and OpenThai preserved. 49 tests and mypy pass. Shorter chunks trade sentence context for earlier results; total live latency still needs observation.

0.3.3: optional --ocr-chat adds independently stabilized bottom-right OCR alongside the subtitle crop. Combined bounded overlay; no simultaneous audio. 50 tests and mypy pass. Live capture returned subtitle characters but no chat; real chat-region alignment remains unverified.

0.3.4 adds --ocr-phone and --ocr-phone-region. Phone crop defaults to 0.35,0.23,0.27,0.59.
A configurable center crop with >=60 recognized characters and >=10 words takes priority
while the phone is open; otherwise normal subtitle/chat regions are processed. This is a
text-density heuristic, not a visual phone detector: short messages may be missed and other
text-heavy center panels can trigger it. It does not scroll or operate the phone for the user.
51 tests pass including return to subtitles after phone text disappears. Live session uses
subtitle 0.15,0.70,0.60,0.25; chat 0.79,0.77,0.20,0.21; phone 0.35,0.20,0.27,0.65,
based on inspection of the actual Remote Play window. Audio capture is stopped for OCR.

0.4.0 hybrid: single native window/audio stream, OCR priority with speech fallback,
independent chat/phone regions, bounded two-job processing and one publisher. 58 Python
tests pass plus native compilation. Live hybrid received video OCR and audio frames
concurrently and sent subtitle/chat translations to TV. Live speech fallback, accuracy
and long-run stability remain unverified. See docs/HYBRID.md for plan and limitations.

0.5.0 adds `leonida-tv-bridge`: forwards new captions from Leonida Mac's enabled LAN web viewer to Mac preview/optional existing TV overlay, with no library extraction or AI calls. 62 tests and mypy pass. Actual SSE connection verified; new gameplay captions and TV delivery still require verification. See docs/LEONIDA.md.

0.6.0 / TV APK 0.2.0: experimental actual-Leonida-audio relay via `leonida-tv-bridge --audio`, app-only native capture, 100ms PCM packets, authenticated bounded receiver, mute/enable controls and disconnect watchdog. 66 Python and 7 Android JVM tests pass; APK builds. Actual TTS capture and TV/HDMI playback remain unverified. See docs/LEONIDA_AUDIO.md.

## 2026-11-30: subtitle-window mirror

APK 0.3.0 / Mac 0.7.0: native app-filtered main/history overlay screenshots, original
RGBA and normalized game-relative placement, authenticated bounded scene endpoint,
latest-only UI handoff and 1.5s stale-image expiry. Live capture produced two Thai
subtitle layers (960x92 and 960x76) with alpha ranging from transparent to opaque.
Initial capture took 663ms. 74 Python tests, 10 Android JVM tests, Ruff/mypy and APK
build/lint pass. Exact TV alignment/expiry still requires installing this APK.
User confirmed hearing the previous 0.2.0 Thai PCM test on TV; Leonida TTS still
not confirmed and its read-aloud checkbox was off when inspected.
Generic Android emulator visual check additionally confirmed both captured Thai layers
rendering with original white/gray styles and transparent background. HTTP scene
replacement, 1.5s expiry and empty-scene clear passed. Screenshot kept locally only
(not published because it includes live third-party translated dialogue).

## 2026-12-06: release verification

77 Python tests pass, including rolling-history sequence tracking and brief-caption recovery.
The latest feature commit passed GitHub CI (Android build/lint/10 JVM tests, Python
checks and macOS native helper compilation). Mac 0.7.0 wheel and source distribution
were rebuilt from the final caption fixes.

Later live Leonida audio capture produced a nonzero signal (peak 0.400); the user
confirmed a direct Thai test caption on TV. Neither proves sustained gameplay subtitle
delivery or live TTS intelligibility. Audio stays optional/off. APK 0.3.0 physical-TV
installation, mirror alignment, HDMI coexistence and long-run stability remain pending.

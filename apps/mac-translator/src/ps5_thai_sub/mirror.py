"""Mirror only Leonida subtitle overlay windows, with Remote Play-relative placement."""

import argparse
import hashlib
import json
import logging
import os
import subprocess
import time
from contextlib import ExitStack
from pathlib import Path

import httpx

from .audio_relay import AudioRelay
from .publisher import lan_host

LOG = logging.getLogger("ps5-thai-sub")


def build_helper():
    source = Path(__file__).with_name("native") / "mirror.swift"
    digest = hashlib.sha256(source.read_bytes()).hexdigest()[:16]
    cache = Path.home() / "Library/Caches/ps5-thai-sub"
    cache.mkdir(parents=True, exist_ok=True)
    binary = cache / f"mirror-{digest}"
    if not binary.exists():
        result = subprocess.run(
            [
                "xcrun",
                "swiftc",
                "-parse-as-library",
                "-O",
                str(source),
                "-o",
                str(binary),
                "-framework",
                "AppKit",
                "-framework",
                "ScreenCaptureKit",
            ],
            capture_output=True,
            timeout=120,
        )
        if result.returncode:
            raise RuntimeError("Mirror helper build failed; check Xcode Command Line Tools")
    return binary


def frame_payload(snapshot):
    if not isinstance(snapshot, dict) or not isinstance(snapshot.get("layers"), list):
        raise ValueError("Invalid native snapshot")
    layers = snapshot["layers"]
    if len(layers) > 8:
        raise ValueError("Too many overlay windows")
    aspect = snapshot.get("aspect", 16 / 9)
    if not isinstance(aspect, (float, int)) or not 0.5 <= aspect <= 4:
        raise ValueError("Invalid game aspect")
    result = {"aspect": aspect, "duration_ms": 1500, "layers": layers}
    if len(json.dumps(result).encode()) > 1048576:
        raise ValueError("Mirror frame exceeds transport bound")
    return result


def snapshot(binary, inset):
    result = subprocess.run([str(binary), str(inset)], capture_output=True, timeout=3)
    if result.returncode or len(result.stdout) > 1048576:
        raise RuntimeError("Overlay capture unavailable; keep Mac unlocked and Remote Play visible")
    return json.loads(result.stdout)


def main():
    parser = argparse.ArgumentParser(description="Mirror Leonida subtitle windows onto TV")
    parser.add_argument("--target", required=True)
    parser.add_argument("--token", default=os.getenv("PS5_TV_TOKEN", ""))
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument(
        "--titlebar",
        type=float,
        default=28,
        help="Remote Play titlebar height in Mac points; use 0 for borderless",
    )
    parser.add_argument("--audio", action="store_true")
    args = parser.parse_args()
    if len(args.token) < 24 or not 1 <= args.port <= 65535 or not 0 <= args.titlebar <= 100:
        parser.error("Valid TV token, port and titlebar height required")
    logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
    logging.getLogger("httpx").setLevel(logging.WARNING)
    url = f"http://{lan_host(args.target)}:{args.port}/v1/frame"
    clear = frame_payload({"layers": []})
    binary = build_helper()
    with httpx.Client(
        trust_env=False, timeout=0.6, headers={"Authorization": f"Bearer {args.token}"}
    ) as client:
        try:
            # Probe with an empty scene before starting capture/audio; old APKs fail clearly.
            response = client.post(url, json=clear)
            if response.status_code != 202:
                raise RuntimeError(
                    f"TV mirror requires APK 0.3.0 and current token (HTTP {response.status_code})"
                )
            with ExitStack() as stack:
                relay = (
                    stack.enter_context(AudioRelay(args.target, args.token, args.port))
                    if args.audio
                    else None
                )
                LOG.info("Mirror active: only Leonida overlay windows; no screen/audio files saved")
                count = 0
                last_report = 0.0
                while True:
                    started = time.monotonic()
                    if relay and relay.error:
                        raise RuntimeError(relay.error)
                    try:
                        current = snapshot(binary, args.titlebar)
                        payload = frame_payload(current)
                        if time.monotonic() - started > 1:
                            payload = clear  # Never publish a late image as a fresh caption.
                        result = client.post(url, json=payload)
                        if result.status_code in (401, 403, 404):
                            raise RuntimeError("TV mirror unavailable; check APK/token")
                        result.raise_for_status()
                        count += 1
                        if time.monotonic() - last_report >= 10:
                            LOG.info(
                                "TV mirror frames=%d layers=%d capture-send=%.0fms ready=%s",
                                count,
                                len(payload["layers"]),
                                (time.monotonic() - started) * 1000,
                                current.get("ready", False),
                            )
                            last_report = time.monotonic()
                    except (subprocess.TimeoutExpired, ValueError, httpx.HTTPError):
                        LOG.warning("Mirror frame dropped; TV expiry clears stale images")
                        time.sleep(0.5)
                    time.sleep(max(0, 0.25 - (time.monotonic() - started)))
        except KeyboardInterrupt:
            LOG.info("Mirror stopped")
        except (RuntimeError, OSError, httpx.HTTPError) as error:
            parser.exit(1, f"Mirror failed: {error}\n")
        finally:
            try:
                client.post(url, json=clear)
            except httpx.HTTPError:
                pass

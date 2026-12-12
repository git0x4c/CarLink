#!/usr/bin/env python3
"""Summarise performance KPIs from a CarPlayLegacy44 or CarLink diagnostic report, offline.

Supports both:
  1. Legacy CarLink connection logs (`YYYY-MM-DD HH:MM:SS.SSS  CL/CP ... #s1`)
  2. CarPlayLegacy44 USB diagnostic reports (`CarPlayLegacy44-report-*.txt`, with `HH:MM:SS.SSS  ...`,
     `WIRELESS_TIMING`, `video stats`, `PERF video.rx`, `PERF video.decode`, `PERF sys`)

Examples:
    scripts/perf/analyze.py path/to/CarPlayLegacy44-report.txt [--json]
    scripts/perf/analyze.py --compare before.txt after.txt
"""
import argparse
import json
import re
import statistics
import sys
from collections import defaultdict

LINE = re.compile(r"^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3})\s+(CP|AA|CL)\s+(\S)\s+(.*)$")
LEGACY_LINE = re.compile(r"^(\d{2}:\d{2}:\d{2}\.\d{3})\s+(.*)$")
SESSION = re.compile(r"#s(\d+)\s*$")
CONNECTED = re.compile(r"(CARPLAY|ANDROID_AUTO) connected on (.+?) in (\d+) ms")
STOPPED = re.compile(r"(CARPLAY|ANDROID_AUTO) stopped in (\d+) ms")
RETRY = re.compile(r"(CARPLAY|ANDROID_AUTO) retrying at (\S+) \(attempt (\d+), ([A-Z_]+)")
STALL = re.compile(r"^stall: ")
START = re.compile(r"^start (CARPLAY|ANDROID_AUTO) (\S+)")
WARMUP = re.compile(r"Bluetooth warm-up finished in (\d+) ms")
TIMING = re.compile(r"(WIRED_TIMING|WIRELESS_TIMING) (\S+) (?:plug|start)\+(\d+)ms")
PERF = re.compile(r"PERF (\S+) (.*)")
VIDEO_STATS = re.compile(
    r"video stats.*?rx=(\d+(?:\.\d+)?)fps shown=(\d+(?:\.\d+)?)fps maxGap=(\d+)ms "
    r"kbps=(\d+) recoveries=(\d+) touch2frame avg=(-?\d+)ms max=(\d+)ms"
)
KV = re.compile(r"([\w.-]+)=([^\s;|]+)")


def _new_session():
    return {
        "engine": None, "transport": None, "path": None, "connected_ms": None, "stopped_ms": None,
        "retries": [], "stalls": 0, "warmup_ms": None, "timing": {}, "exp": None,
        "perf": defaultdict(list),
    }


def parse(path):
    caps, build, experiments_state = [], {}, []
    sessions = defaultdict(_new_session)
    current = 0
    legacy_session = 0
    with open(path, encoding="utf-8", errors="replace") as f:
        for raw in f:
            raw = raw.rstrip("\r\n")
            if raw.startswith("PERF caps"):
                parts = raw.split()
                kind = parts[2] if len(parts) > 2 and parts[2] == "decoder" else "device"
                caps.append(dict(KV.findall(raw)) | {"_kind": kind})
                continue
            if raw.startswith("PERF build"):
                build = dict(KV.findall(raw))
                continue
            if raw.startswith("PERF exp state"):
                experiments_state.append(raw[len("PERF exp state "):])
                continue
            if raw.startswith("DiPlay log started "):
                legacy_session += 1
                current = legacy_session
                s = sessions[current]
                s["engine"] = "CARPLAY"
                s["transport"] = "WIRELESS"
                continue

            m = LINE.match(raw)
            if m:
                _, source, _, text = m.groups()
                sm = SESSION.search(text)
                if source == "CL" and sm:
                    current = int(sm.group(1))
                    text = text[: sm.start()].rstrip()
                s = sessions[current]
                if source == "CL":
                    if (x := START.search(text)):
                        s["engine"], s["transport"] = x.group(1), x.group(2)
                    elif (x := CONNECTED.search(text)):
                        s["path"], s["connected_ms"] = x.group(2), int(x.group(3))
                    elif (x := STOPPED.search(text)):
                        s["stopped_ms"] = int(x.group(2))
                    elif (x := RETRY.search(text)):
                        s["retries"].append(f"{x.group(2)}:{x.group(4)}")
                    elif STALL.search(text):
                        s["stalls"] += 1
                    elif (x := WARMUP.search(text)):
                        s["warmup_ms"] = int(x.group(1))
            else:
                lm = LEGACY_LINE.match(raw)
                if not lm:
                    continue
                if current == 0:
                    legacy_session += 1
                    current = legacy_session
                text = lm.group(2)
                s = sessions[current]
                if s["engine"] is None:
                    s["engine"] = "CARPLAY"
                if "transport=wired" in text:
                    s["transport"] = "USB"
                elif "transport=wireless" in text or "wireless bring-up" in text:
                    s["transport"] = "WIRELESS"
                if "wireless bring-up generation=" in text and s["timing"]:
                    legacy_session += 1
                    current = legacy_session
                    s = sessions[current]
                    s["engine"], s["transport"] = "CARPLAY", "WIRELESS"
                if "recovery:" in text or "stalled" in text:
                    s["stalls"] += 1

            if (x := TIMING.search(text)):
                key = f"{x.group(1).split('_')[0].lower()}.{x.group(2)}"
                ms = int(x.group(3))
                s["timing"].setdefault(key, ms)
                if x.group(2) == "first-frame" and s["connected_ms"] is None:
                    s["connected_ms"] = ms
                    if s["path"] is None:
                        s["path"] = s["transport"] or "wireless"
            if (x := VIDEO_STATS.search(text)):
                row = {
                    "rxFps-avg": x.group(1),
                    "shownFps-avg": x.group(2),
                    "maxGap-max": x.group(3),
                    "kbps-avg": x.group(4),
                    "recoveries": x.group(5),
                }
                t_avg = int(x.group(6))
                if t_avg >= 0:
                    row["touchAvg-ms"] = str(t_avg)
                    row["touchMax-max"] = x.group(7)
                s["perf"]["video.stats"].append(row)
            for pm in PERF.finditer(text):
                stream, rest = pm.group(1), pm.group(2)
                if stream == "exp" and rest.startswith("session="):
                    s["exp"] = rest.split(" ", 1)[1] if " " in rest else ""
                elif stream not in ("exp", "caps", "build"):
                    first_tok = rest.split(" ", 1)[0]
                    if "=" in first_tok:
                        metric_key = stream
                    else:
                        metric_key = f"{stream}.{first_tok}"
                    s["perf"][metric_key].append(dict(KV.findall(rest)))
    return caps, build, experiments_state, sessions


def summarise_perf(rows):
    """Median of each per-second p50/p95/p99 and the worst max, over a session."""
    out = {}
    for key in ("p50", "p95", "p99"):
        values = [int(r[key]) for r in rows if r.get(key, "").lstrip("-").isdigit()]
        if values:
            out[key] = int(statistics.median(values))
    maxes = [int(r["max"]) for r in rows if r.get("max", "").lstrip("-").isdigit()]
    if maxes:
        out["max"] = max(maxes)
    keys = {k for r in rows for k in r} - {"p50", "p95", "p99", "max", "n", "s"}
    number = re.compile(r"^(\d+(?:\.\d+)?)(?:ms|us|%)?$")
    avg_suffixes = ("-avg", "-ms", "-p50", "-p95", "AvgUs", "Pct", "Mb")
    max_suffixes = ("-max", "MaxUs")
    for key in sorted(keys):
        values = [float(m.group(1)) for r in rows if (m := number.match(r.get(key, "")))]
        if not values:
            continue
        if key.endswith(max_suffixes):
            out[key] = max(values)
        elif key.endswith("-min"):
            out[key] = min(values)
        elif key.endswith(avg_suffixes) or key in ("cores",):
            out[key] = round(statistics.mean(values), 1)
        else:
            out[key] = int(sum(values))
        if isinstance(out[key], float) and out[key].is_integer() and not key.endswith(("-avg", "-ms", "Pct")):
            out[key] = int(out[key])
    out["periods"] = len(rows)
    return out


def build_report(path):
    caps, build, state, sessions = parse(path)
    return {
        "caps": caps, "build": build, "experiments": state,
        "sessions": {
            n: {k: v for k, v in s.items() if k != "perf"}
               | {"perf": {m: summarise_perf(r) for m, r in s["perf"].items()}}
            for n, s in sorted(sessions.items()) if n > 0
        },
    }


def aggregate_kpis(report):
    """Flatten session metrics into comparable scalar KPIs for --compare."""
    first_frames, decrypt_us, codec_in_us, cpu_pct, gc_per_period, shown_fps, touch_ms = (
        [], [], [], [], [], [], []
    )
    for s in report["sessions"].values():
        if s["connected_ms"] is not None:
            first_frames.append(s["connected_ms"])
        perf = s["perf"]
        if "video.rx" in perf and "decryptAvgUs" in perf["video.rx"]:
            decrypt_us.append(perf["video.rx"]["decryptAvgUs"])
        if "video.decode" in perf and "codecInAvgUs" in perf["video.decode"]:
            codec_in_us.append(perf["video.decode"]["codecInAvgUs"])
        if "sys" in perf:
            if "appCpuPct" in perf["sys"]:
                cpu_pct.append(perf["sys"]["appCpuPct"])
            if "gcDelta" in perf["sys"] and perf["sys"].get("periods", 0) > 0:
                gc_per_period.append(perf["sys"]["gcDelta"] / perf["sys"]["periods"])
        if "video.stats" in perf:
            if "shownFps-avg" in perf["video.stats"]:
                shown_fps.append(perf["video.stats"]["shownFps-avg"])
            if "touchAvg-ms" in perf["video.stats"]:
                touch_ms.append(perf["video.stats"]["touchAvg-ms"])
    def med(vals):
        return round(statistics.median(vals), 1) if vals else None
    return {
        "first_frame_ms": med(first_frames),
        "decrypt_avg_us": med(decrypt_us),
        "codec_in_avg_us": med(codec_in_us),
        "app_cpu_pct": med(cpu_pct),
        "gc_per_10s": med(gc_per_period),
        "shown_fps": med(shown_fps),
        "touch_avg_ms": med(touch_ms),
    }


def print_comparison(before_path, after_path):
    before = aggregate_kpis(build_report(before_path))
    after = aggregate_kpis(build_report(after_path))
    print(f"Compare: {before_path} -> {after_path}\n")
    rows = [
        ("first_frame_ms", "First frame (ms)", False),
        ("decrypt_avg_us", "Video decrypt avg (us)", False),
        ("codec_in_avg_us", "Codec input avg (us)", False),
        ("app_cpu_pct", "App CPU (%)", False),
        ("gc_per_10s", "Dalvik GC / 10s", False),
        ("touch_avg_ms", "Touch-to-frame (ms)", False),
        ("shown_fps", "Rendered FPS", True),
    ]
    for key, label, higher_is_better in rows:
        b, a = before[key], after[key]
        if b is None and a is None:
            continue
        delta = "n/a"
        if b is not None and a is not None and b != 0:
            pct = (a - b) / b * 100.0
            better = (pct > 0) if higher_is_better else (pct < 0)
            tag = "better" if better else ("same" if pct == 0 else "worse")
            delta = f"{pct:+.1f}% ({tag})"
        print(f"  {label:<24} before={b!s:<8} after={a!s:<8} delta={delta}")


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("log", nargs="?", help="diagnostic report or connection log")
    ap.add_argument("--json", action="store_true", help="machine-readable output")
    ap.add_argument("--compare", nargs=2, metavar=("BEFORE", "AFTER"), help="compare two reports")
    args = ap.parse_args()
    if args.compare:
        print_comparison(args.compare[0], args.compare[1])
        return
    if not args.log:
        ap.error("provide a log file or --compare BEFORE AFTER")
    report = build_report(args.log)
    if args.json:
        json.dump(report, sys.stdout, indent=2, default=str)
        print()
        return
    for c in report["caps"]:
        print("caps:", " ".join(f"{k}={v}" for k, v in c.items() if k != "_kind"))
    if report["build"]:
        print("build:", " ".join(f"{k}={v}" for k, v in report["build"].items()))
    for line in report["experiments"]:
        print("experiment:", line)
    connected = []
    for n, s in report["sessions"].items():
        head = f"#s{n} {s['engine'] or '?'} {s['transport'] or '?'}"
        parts = [f"path={s['path']}" if s["path"] else "no picture"]
        if s["connected_ms"] is not None:
            parts.append(f"first-picture={s['connected_ms']} ms")
            connected.append((s["engine"], s["transport"], s["connected_ms"]))
        if s["stopped_ms"] is not None:
            parts.append(f"stop={s['stopped_ms']} ms")
        if s["warmup_ms"] is not None:
            parts.append(f"bt-warmup={s['warmup_ms']} ms")
        if s["retries"]:
            parts.append("retries=" + ",".join(s["retries"]))
        if s["stalls"]:
            parts.append(f"stalls={s['stalls']}")
        print(head + ": " + " ".join(parts))
        if s["exp"]:
            print("    " + s["exp"])
        for milestone, ms in s["timing"].items():
            print(f"    {milestone} +{ms} ms")
        for metric, v in s["perf"].items():
            print(f"    PERF {metric} " + " ".join(f"{k}={x}" for k, x in v.items()))
    if connected:
        print("\nfirst picture by engine/transport (median ms, n):")
        groups = defaultdict(list)
        for engine, transport, ms in connected:
            groups[(engine, transport)].append(ms)
        for (engine, transport), values in sorted(groups.items(), key=lambda kv: str(kv[0])):
            print(f"  {engine} {transport}: {int(statistics.median(values))} ({len(values)})")


if __name__ == "__main__":
    main()

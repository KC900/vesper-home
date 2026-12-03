#!/bin/bash
# What the Shield sends to the TV and soundbar right now, and what's worth adjusting. Reads only.
# Tip: run it while a film plays (or is paused) to see frame-rate matching and the live audio format.
. "$(dirname "$0")/_common.sh"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
B() { A shell "$@" </dev/null | tr -d '\r'; }
B getprop > "$T/props"
B dumpsys display > "$T/display"
B dumpsys media_session > "$T/sessions"
B dumpsys media.audio_policy > "$T/policy"
B dumpsys hdmi_control > "$T/hdmi"
B dumpsys activity activities | grep -m1 mResumedActivity > "$T/top"
{ B settings get global encoded_surround_output; B settings get global encoded_surround_output_enabled_formats; } > "$T/surround"
python3 -I - "$T" <<'EOF'
import os, re, sys
d = sys.argv[1]
r = lambda n: open(os.path.join(d, n), errors="replace").read()
props = dict(re.findall(r"\[([^\]]+)\]: \[([^\]]*)\]", r("props")))
disp, sess, pol, hdmi, top = r("display"), r("sessions"), r("policy"), r("hdmi"), r("top")
tips = []
def line(k, v): print(f"  {k:<18}{v}")

# ---- what's on
apps = re.findall(r"package=(\S+)\s+.*?state=PlaybackState \{state=(\d+)", sess, re.S)
playing = [(p, s) for p, s in apps if s in ("2", "3")]
fg = re.search(r"u0 ([\w.]+)/", top)
print("\nRight now")
line("On screen", fg.group(1) if fg else "unknown")
line("Playback", ", ".join(f"{p} ({'playing' if s == '3' else 'paused'})" for p, s in playing) or "nothing playing")

# ---- picture
print("\nPicture")
size = props.get("vendor.display-size", "?")
hz = props.get("vendor.sys.tegra.refresh", "?")
cs = props.get("vendor.sys.display-colorspace", "")
m = re.match(r"(RGB|YUV)(\d*)-(\d+)", cs)
cs_txt = f"{m.group(1)} {'4:%s:%s' % (m.group(2)[1], m.group(2)[2]) if m and m.group(2) else ''}, {m.group(3)}-bit".replace(" ,", ",") if m else cs
line("Sending", f"{size.replace('x', '×')} at {hz} Hz · {cs_txt}")
ui = (props.get("vendor.sys.ui.resolution.x"), props.get("vendor.sys.ui.resolution.y"))
if all(ui): line("Menus drawn at", f"{ui[0]}×{ui[1]} (scaled up to the output)")
modes = {(int(w), int(h), round(float(f), 3)) for w, h, f in re.findall(r"width=(\d+), height=(\d+), fps=([\d.]+)", disp)}
uhd = sorted(f for w, h, f in modes if w >= 3840)
fhd = sorted(f for w, h, f in modes if w == 1920)
line("TV accepts 4K at", " / ".join(f"{f:g}" for f in uhd) + " Hz" if uhd else "no 4K modes")
line("TV accepts 1080p", " / ".join(f"{f:g}" for f in fhd) + " Hz" if fhd else "—")
hdr = re.search(r"mSupportedHdrTypes=\[([^\]]*)\]", disp)
names = {"1": "Dolby Vision", "2": "HDR10", "3": "HLG", "4": "HDR10+"}
hdr_list = [names.get(x.strip(), x.strip()) for x in (hdr.group(1).split(",") if hdr and hdr.group(1).strip() else [])]
line("HDR", ", ".join(hdr_list) if hdr_list else "none reported, so everything is sent as SDR")
try: rate = float(hz)
except ValueError: rate = 0
if playing and rate and rate < 26:
    line("Frame rate", f"matched: the Shield switched to {hz} Hz for this video ✔")
elif playing:
    line("Frame rate", f"{hz} Hz during playback (not switched to the film's rate)")
    tips.append("Match frame rate looks off: Settings > Device Preferences > Display & Sound > Advanced settings > Match content frame rate. Films then play at their own 24/25 Hz without judder.")
elif rate and rate < 26:
    line("Frame rate", f"{hz} Hz with nothing playing: left over from the last video, or your base setting is a film rate")
    tips.append(f"If menus feel jerky at {hz} Hz, set Settings > Device Preferences > Display & Sound > Resolution to 4K 29.97 Hz and keep Match content frame rate on: menus get 30 Hz, films still switch to 24 Hz.")
else:
    line("Frame rate", "play or pause a film, then run this again to see if the Shield matches its rate")
if uhd and max(uhd) <= 30:
    tips.append("Your TV only takes 4K up to 30 Hz right now, so menus at 4K move at 30 frames a second. Many TVs unlock 4K at 60 Hz (and HDR, if the TV has it) with an enhanced-HDMI setting for that input, called something like 'HDMI Ultra HD', 'Input Signal Plus' or 'Enhanced format'. Look for it on the input your soundbar is plugged into.")
if not hdr_list:
    tips.append("No HDR on this TV: HDR films are converted to SDR before they reach it. If one looks grey or washed out, that's the conversion, not your TV's picture settings.")

# ---- sound
print("\nSound")
fmt = {"5": "Dolby Digital", "6": "Dolby Digital Plus", "7": "DTS", "8": "DTS-HD", "14": "Dolby TrueHD",
       "17": "AC-4", "18": "Dolby Atmos (in DD+)", "19": "Dolby MAT"}
mode, enabled = (r("surround").split("\n") + ["", ""])[:2]
mode_txt = {"0": "Auto", "1": "Never (always PCM)", "2": "Always", "3": "Manual"}.get(mode.strip(), mode or "Auto")
en = [fmt.get(x, x) for x in enabled.strip().split(",") if x and x != "null"]
line("Surround sound", mode_txt + (f": {', '.join(en)}" if mode.strip() == "3" else ""))
sb = re.search(r"<Report Physical Address> 5F:84:([0-9A-F]{2}):([0-9A-F]{2}):05", hdmi)
me = re.search(r"display_name: SHIELD.*?physical_address: 0x([0-9a-fA-F]{4})", hdmi)
if sb and me:
    sb_addr, me_addr = (sb.group(1) + sb.group(2)).lower(), me.group(1).lower()
    pre = sb_addr.rstrip("0")
    if me_addr.startswith(pre) and me_addr != sb_addr:
        line("Connection", "Shield → soundbar (HDMI in) → TV: lossless TrueHD and DTS-HD reach the soundbar ✔")
    else:
        line("Connection", "Shield → TV, soundbar on the TV's ARC")
        tips.append("Plugging the Shield into the soundbar's HDMI input (instead of the TV) lets lossless TrueHD Atmos and DTS-HD reach it; plain ARC can't carry those.")
elif "mSystemAudioActivated: true" in hdmi:
    line("Connection", "soundbar found on HDMI (system audio on)")
if mode.strip() == "3" and not {"Dolby TrueHD", "Dolby Atmos (in DD+)"} <= set(en):
    tips.append("Surround sound is on Manual without all Atmos formats: tick Dolby TrueHD and Dolby Atmos in Settings > Device Preferences > Display & Sound > Advanced settings > Surround sound.")
if mode.strip() == "1":
    tips.append("Surround sound is set to Never, so the soundbar only gets PCM (no Atmos). Set it to Auto or Manual.")

# live audio: the direct (bitstream) output to HDMI that carries a media client
out = None
for blk in re.split(r"\n- Output \d+ dump:", pol.split("Outputs dump:", 1)[-1].split("Inputs dump:")[0])[1:]:
    if "0x400" in blk and "AUDIO_USAGE_MEDIA" in blk:
        f = re.search(r"Format: ([0-9a-f]{8})", blk); c = re.search(r"Channels: ([0-9a-f]{8})", blk)
        fl = re.search(r"Flags ([0-9a-f]{8})", blk)
        out = (int(f.group(1), 16), int(c.group(1), 16), int(fl.group(1), 16) if fl else 0)
        if out[2] & 1: break
if out:
    main, sub = out[0] >> 24, out[0] & 0xFFFFFF
    kind = {0x09: "Dolby Digital", 0x0A: "Dolby Digital Plus" + (" with Atmos" if sub == 1 else ""), 0x0B: "DTS",
            0x0C: "DTS-HD (DTS:X when the film has it)", 0x0D: "bitstream (IEC 61937)", 0x0E: "Dolby TrueHD (Atmos when the film has it)",
            0x22: "AC-4", 0x24: "Dolby MAT (TrueHD/Atmos)"}.get(main)
    chans = {0x3: "stereo", 0x3F: "5.1", 0x63F: "7.1", 0x60F: "5.1 (side)"}.get(out[1], f"{bin(out[1]).count('1')} channels")
    label = "Now sending" if playing else "Last sound out"
    if kind:
        line(label, f"{kind} {chans}, passed straight to the soundbar ✔")
    else:
        line(label, f"PCM {chans}: the app decoded the sound itself, so no Atmos reaches the soundbar")
        tips.append("Audio arrives as PCM: the playing app decoded it. In the player's audio settings, look for passthrough / 'audio output: bitstream' so Dolby and DTS reach the soundbar untouched.")
else:
    line("Now sending", "nothing playing" if not playing else "couldn't read the live format")

print("\nWorth adjusting" if tips else "\nNothing to adjust. ✔")
for t in tips:
    print("  • " + t)
EOF

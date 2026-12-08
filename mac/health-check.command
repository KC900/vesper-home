#!/bin/bash
# Checks that everything the kit set up on the Shield is still in place. Reads only, changes nothing.
# HK_IP set = the weekly copy in ~/Library/Application Support/VesperKit (no keys, no kit folder): device checks only.
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
LOCAL_ENV="$HOME/.config/vesper-kit/config.env"
if [ -n "$HK_IP" ]; then get() { :; }
else
  ROOT="$(cd "$(dirname "$0")/.." && pwd)"
  cd "$ROOT/windows" || exit 1
  get() {
    local val=""
    if [ -f "$LOCAL_ENV" ]; then
      val=$(awk -F= -v k="$1" '$1 == k { sub(/^[^=]*=/, ""); gsub(/\r$/, ""); gsub(/^"|"$/, ""); print; exit }' "$LOCAL_ENV")
    fi
    if [ -z "$val" ] && [ -f "$ROOT/windows/config.bat" ]; then
      val=$(sed -n "s/^set \"$1=\(.*\)\"\r*$/\1/p" "$ROOT/windows/config.bat" | head -1)
    fi
    printf '%s' "$val"
  }
fi
OK=0; BAD=0
pass() { printf '  \033[32m✔\033[0m %s\n' "$1"; OK=$((OK + 1)); }
fail() { printf '  \033[31m✘\033[0m %s\n' "$1"; [ -n "$2" ] && printf '      → %s\n' "$2"; BAD=$((BAD + 1)); }
info() { printf '  · %s\n' "$1"; }

echo "Vesper Home Kit health check · $(date '+%a %d %b %H:%M')"
command -v adb >/dev/null || { echo "ADB is missing: brew install --cask android-platform-tools"; exit 1; }
IP=${HK_IP:-$(get IP)}

echo; echo "Shield"
adb connect "$IP" >/dev/null 2>&1
if adb -s "$IP" get-state >/dev/null 2>&1; then
  pass "Reachable at $IP"
else
  fail "Can't reach the Shield at $IP" "Is it on, with Network debugging on? (Settings > Device Preferences > Developer options)"
  found=$(adb mdns services 2>/dev/null | grep -o '[0-9.]*:[0-9]*' | grep -v "^$IP$" | sort -u | head -3 | tr '\n' ' ')
  [ -n "$found" ] && info "Found on the network: $found— if the Shield's address changed, put it in IP= in windows/config.bat"
  echo; echo "Stopped: the other checks need the Shield."; exit 1
fi
A() { adb -s "$IP" "$@" | tr -d '\r'; }
info "Up $(A shell uptime | sed -n 's/.*up \([^,]*\),.*/\1/p')"
avail=$(A shell cat /proc/meminfo | awk '/MemAvailable/ {print int($2/1024)}')
[ "${avail:-0}" -ge 400 ] && pass "Memory available: $avail MB" || fail "Memory available: ${avail:-?} MB (low)" "Restart Vesper or reboot the Shield (mac/restart-vesper.command, mac/reboot-shield.command)"
free=$(A shell df -k /data | awk 'NR==2 {printf "%.1f", $4/1024/1024}')
if [ "$(echo "${free:-0} >= 2" | bc)" = 1 ]; then pass "Storage free: $free GB"
else
  big=$(A shell dumpsys diskstats | python3 -I -c '
import json, re, sys
t = sys.stdin.read()
a = lambda k: json.loads(re.search(k + r": (\[.*?\])", t).group(1))
n, c = a("Package Names"), a("Cache Sizes")
p, s = max(zip(n, c), key=lambda x: x[1])
print(f"{p} has {s / 1e9:.1f} GB of cache")' 2>/dev/null)
  fail "Storage free: ${free:-?} GB (low)" "Double-click mac/free-up-space.command${big:+ (biggest: $big)}"
  if [ -t 0 ] && [ -t 1 ]; then
    read -r -p "      Free up space now (clears app caches, keeps logins and settings)? [y/N] " a
    { [ "$a" = y ] || [ "$a" = Y ]; } && "$(dirname "$0")/free-up-space.command" | sed 's/^/      /'
  fi
fi

echo; echo "Vesper Home"
P=com.vesper.home
apk=$(A shell pm path $P | sed -n 's/^package://p' | head -1)
if [ -z "$apk" ]; then
  fail "Vesper Home is not installed" "Run mac/install-vesper.command (or mac/build-and-install.command)"
else
  ver=$(A shell dumpsys package $P | sed -n 's/.*versionName=//p' | head -1)
  code=$(A shell dumpsys package $P | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -1)
  build="v${ver:-?} (build ${code:-?})"
  if [ -z "$HK_IP" ] && [ -f VesperHome.apk ]; then
    sum=$(A shell sha256sum "$apk" | cut -d' ' -f1)
    if [ "$(shasum -a 256 VesperHome.apk | cut -d' ' -f1)" = "$sum" ]; then
      build="$build — matches windows/VesperHome.apk"
    else
      build="$build — differs from windows/VesperHome.apk (run mac/install-vesper.command to update)"
    fi
  fi
  pass "Installed: $build"
  home=$(A shell cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN | tail -1)
  [ "$home" = "$P/.HomeActivity" ] && pass "It's the home screen" || fail "The home screen is $home" "Double-click mac/use-vesper-home.command"
  svc=$(A shell settings get secure enabled_accessibility_services)
  on=$(A shell settings get secure accessibility_enabled)
  case "$svc" in
    *HomeButtonService*)
      if [ "$on" = 1 ] && A shell dumpsys accessibility | grep -q 'Bound services:{Service'; then pass "The Home button opens Vesper"
      else fail "Home button service is switched on but not running" "Double-click mac/use-vesper-home.command"; fi;;
    *) fail "Home button service is off" "Double-click mac/use-vesper-home.command";; esac
  case "$(A shell pm list packages -d)" in
    *package:com.netflix.ninja*) info "Netflix button does nothing: Netflix is switched off (mac/netflix-on.command turns it back on)";;
  esac
fi

echo; echo "Players (Nuvio / Stremio)"
nuvio_pkg=""
stremio_pkg=""
for cand in com.nuvio.tv.test com.nuvio.tv com.nuvio.app com.nuvio.tv.ke com.nuvio.enhanced; do
  v=$(A shell dumpsys package "$cand" 2>/dev/null | sed -n 's/.*versionName=//p' | head -1)
  if [ -n "$v" ]; then
    [ -z "$nuvio_pkg" ] && { nuvio_pkg="$cand"; pass "$cand $v is installed"; } || info "Also installed: $cand $v"
  fi
done
for cand in com.stremio.one com.stremio.android; do
  v=$(A shell dumpsys package "$cand" 2>/dev/null | sed -n 's/.*versionName=//p' | head -1)
  if [ -n "$v" ]; then
    [ -z "$stremio_pkg" ] && { stremio_pkg="$cand"; pass "$cand $v is installed"; } || info "Also installed: $cand $v"
  fi
done
if [ -n "$nuvio_pkg" ]; then
  case "$(A shell cmd package query-activities --brief -a android.intent.action.VIEW -d nuvio://tmdb/movie/1)" in
    */*) pass "Titles from Vesper open in Nuvio";;
    *) fail "Nuvio links don't open in Nuvio" "Open Nuvio once, then run this again";;
  esac
elif [ -n "$stremio_pkg" ]; then
  pass "Stremio is available as your player app"
else
  info "No Nuvio or Stremio app installed (optional — Vesper still works without one)"
fi

echo; echo "Ad blocking (NextDNS)"
ID=$(get NEXTDNS_ID); KEY=$(get NEXTDNS_KEY)
mode=$(A shell settings get global private_dns_mode); host=$(A shell settings get global private_dns_specifier)
if [ "$mode" = hostname ] && { [ "$host" = "$ID.dns.nextdns.io" ] || { [ -z "$ID" ] && [ "${host%.dns.nextdns.io}" != "$host" ]; }; }; then
  pass "Private DNS points to your NextDNS profile"
  if A shell dumpsys connectivity | grep -q 'ValidatedPrivateDnsAddresses: \[[0-9a-f]'; then pass "Connected and verified (encrypted)"
  else fail "Set, but not connected right now" "Check the internet connection; if apps fail, double-click mac/ad-block-off.command"; fi
else
  fail "Ad blocking is off (Private DNS: ${mode:-off})" "Double-click mac/ad-block-on.command"
fi
if [ -n "$KEY" ]; then
  stats=$(curl -s -m 10 -H "X-Api-Key: $KEY" "https://api.nextdns.io/profiles/$ID/analytics/status?from=-1d")
  allow=$(curl -s -m 10 -H "X-Api-Key: $KEY" "https://api.nextdns.io/profiles/$ID/allowlist")
  python3 -I - "$stats" "$allow" <<'EOF'
import json, sys
try:
    d = {x["status"]: x["queries"] for x in json.loads(sys.argv[1])["data"]}
    total = sum(d.values()); blocked = d.get("blocked", 0)
    print(f"  · Last 24 h: {total:,} lookups, {blocked:,} blocked ({blocked * 100 // max(total, 1)}%)")
    al = [x for x in json.loads(sys.argv[2])["data"] if x.get("active", True)]
    print(f"  · Allowlist: {len(al)} domains (streaming services the blocklists would otherwise break)")
except Exception:
    print("  · NextDNS stats unavailable right now")
EOF
fi

echo; echo "Your online services"
[ -n "$HK_IP" ] && info "Live TV addon and TMDB key: checked when you run mac/health-check.command yourself"
LIVETV=$(get LIVETV)
if [ -n "$LIVETV" ]; then
  name=$(curl -s -m 15 "$LIVETV/manifest.json" | python3 -I -c 'import json,sys; print(json.load(sys.stdin).get("name",""))' 2>/dev/null)
  [ -n "$name" ] && pass "Live TV addon is online ($name)" || fail "Live TV addon didn't answer" "Try again in a minute; Cloudflare dashboard > Workers > my-livetv"
fi
TMDB=$(get TMDB_KEY)
if [ -n "$TMDB" ]; then
  code=$(curl -s -m 10 -o /dev/null -w '%{http_code}' "https://api.themoviedb.org/3/configuration?api_key=$TMDB")
  [ "$code" = 200 ] && pass "TMDB key works (Vesper's streaming pages)" || fail "TMDB key didn't work (HTTP $code)" "Check TMDB_KEY in windows/config.bat"
fi

echo; echo "Speed-up"
w=$(A shell settings get global window_animation_scale)
[ "$w" = null ] && w=1
dis=$(A shell pm list packages -d)
case "$dis" in *tvrecommendations*) rec="off";; *) rec="on";; esac
info "Animations at ${w}× · Google TV recommendation service $rec"
if [ -f ../mac/unused-apps.txt ]; then
  n=$(printf '%s\n' "$dis" | grep -cxFf <(awk 'NF && $1 !~ /^#/ {print "package:" $1}' ../mac/unused-apps.txt))
  [ "$n" -gt 0 ] && info "$n unused apps switched off (mac/apps-on.command brings them back)"
fi

echo
if [ $BAD = 0 ]; then printf '\033[32mAll %d checks passed.\033[0m\n' $OK
else printf '\033[31m%d problem(s)\033[0m, %d checks fine. Follow the → lines.\n' $BAD $OK; fi
exit $BAD

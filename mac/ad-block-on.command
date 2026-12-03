#!/bin/bash
# NextDNS ad and tracker blocking (encrypted Private DNS). Undo: ad-block-off.command
. "$(dirname "$0")/_common.sh"
ID=$(get NEXTDNS_ID); [ -n "$ID" ] || { echo "Set NEXTDNS_ID in windows/config.bat first."; exit 1; }
[ -f backup/dns-mode.txt ] || A shell settings get global private_dns_mode > backup/dns-mode.txt
[ -f backup/dns-host.txt ] || A shell settings get global private_dns_specifier > backup/dns-host.txt
A shell settings put global private_dns_specifier "$ID.dns.nextdns.io"
A shell settings put global private_dns_mode hostname
echo "Ad and tracker blocking is on (NextDNS)."

#!/bin/bash
# NextDNS ad and tracker blocking (encrypted Private DNS). Undo: ad-block-off.command
set -e
. "$(dirname "$0")/_common.sh"
ID=$(get NEXTDNS_ID); [ -n "$ID" ] || { echo "Set NEXTDNS_ID in ~/.config/vesper-kit/config.env or windows/config.bat first."; exit 1; }
backup_setting "dns-mode.txt" global private_dns_mode
backup_setting "dns-host.txt" global private_dns_specifier
A shell settings put global private_dns_specifier "$ID.dns.nextdns.io"
A shell settings put global private_dns_mode hostname
echo "Ad and tracker blocking is on (NextDNS)."

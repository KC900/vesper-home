#!/bin/bash
# Undo ad-block-on: Private DNS back to how it was.
. "$(dirname "$0")/_common.sh"
restore global private_dns_mode "$(back dns-mode.txt)"
restore global private_dns_specifier "$(back dns-host.txt)"
echo "DNS is back to how it was."

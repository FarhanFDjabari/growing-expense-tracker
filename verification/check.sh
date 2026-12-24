#!/usr/bin/env bash
# Checks every proof, then regenerates the Java that the Kotlin tests compare against.
# Run it after changing Ledger.dfy or LedgerProofs.dfy.
set -euo pipefail
cd "$(dirname "$0")"
dafny verify LedgerProofs.dfy --verification-time-limit 30
rm -rf generated Ledger-java
dafny translate java Ledger.dfy --no-verify --output Ledger
mv Ledger-java generated
rm -f generated/*.dtr generated/Ledger.java
echo "Proofs checked, generated/ updated."

#!/usr/bin/env bash
set -e

cd -- "$(dirname -- "$0")"
if [[ $# -ne 2 ]]; then
    echo "Usage: $0 PARTICIPANT_NAME MAX_BID" >&2
    exit 1
fi
exec java -Dauction.ownsContainer=true -cp 'out:lib/jade.jar' jade.Boot -container "$1:Participant($2)"

#!/usr/bin/env bash
set -e

cd -- "$(dirname -- "$0")"
exec java -Dauction.ownsContainer=true -cp 'out:lib/jade.jar' jade.Boot -gui 'auctioneer:Auctioneer'

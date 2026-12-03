#!/usr/bin/env bash
set -e

java -cp 'out:lib/jade.jar' jade.Boot -gui 'participant:Participant'

#!/usr/bin/env bash
set -e

javac -cp lib/jade.jar -d out src/Participant.java
javac -cp lib/jade.jar -d out src/Auctioneer.java

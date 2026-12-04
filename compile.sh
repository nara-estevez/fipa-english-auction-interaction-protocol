#!/usr/bin/env bash
set -e

cd -- "$(dirname -- "$0")"
mkdir -p out
javac -cp lib/jade.jar -d out src/*.java

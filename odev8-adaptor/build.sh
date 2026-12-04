#!/bin/sh
set -e
cd "$(dirname "$0")"
rm -rf out && mkdir out
javac -encoding UTF-8 --release 17 -d out src/adaptor/*.java src/adaptor/legacy/*.java
echo "Derlendi: out/"

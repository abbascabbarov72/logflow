#!/bin/sh
set -e
rm -rf out && mkdir out
javac -encoding UTF-8 -d out $(find src -name '*.java')
cp -R resources/. out/

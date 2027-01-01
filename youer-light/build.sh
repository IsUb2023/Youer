#!/bin/bash
set -eu
lib=$(realpath "$1")
cd "$(dirname "$0")"
mkdir -p build
python3 assemble.py "$2"
cp -r resources/. build/classes/
cp=$(find "$lib" -name '*.jar' |grep -vE 'unpacked|slim|extra|srg'|paste -sd:):$(find "$lib" -name '*srg.jar'|head -1)
python3 verify_targets.py "$cp"
javac --release 21 -proc:none -cp "$cp" -d build/classes $(find src build/src -name '*.java')
jar --create --file build/Youer-Light.jar -C build/classes .
sha256sum build/Youer-Light.jar


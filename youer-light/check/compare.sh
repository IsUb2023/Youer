#!/bin/bash
set -euo pipefail
lib=$(realpath "$1")
region=$(realpath "$2")
cd "$(dirname "$0")/.."
project=$PWD
cp=$(find "$lib" -name '*.jar' |grep -vE 'unpacked|slim|extra|srg'|paste -sd:):$(find "$lib" -name '*srg.jar'|head -1)
cp="$project/build/Youer-Light.jar:$cp"
work=$(mktemp -d "$project/build/verify.XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
cd "$work"
javac --release 21 -proc:none -cp "$cp" -d . "$project/check/CheckPalette.java"
java -cp ".:$cp" CheckPalette patch modified
java -Xmx512m -cp ".:$cp" CheckPalette "$region" >before
java -Xmx512m -cp "modified:.:$cp" CheckPalette "$region" >after
grep '^PACK ' before after
diff <(grep '^PACK ' before | cut -d' ' -f1-4) <(grep '^PACK ' after | cut -d' ' -f1-4)

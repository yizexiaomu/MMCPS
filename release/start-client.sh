#!/bin/sh
set -eu
cd "$(dirname "$0")"
export MINDUSTRY_DATA_DIR="$PWD/data"
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -Dfile.encoding=UTF-8 "-Dmindustry.data.dir=$MINDUSTRY_DATA_DIR" -jar Mindustry.jar

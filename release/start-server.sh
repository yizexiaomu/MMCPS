#!/bin/sh
set -eu
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    exec "$JAVA_HOME/bin/java" -Dfile.encoding=UTF-8 -jar server-release.jar campaign
fi
exec java -Dfile.encoding=UTF-8 -jar server-release.jar campaign

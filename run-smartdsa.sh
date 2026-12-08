#!/usr/bin/env bash
# Starts SmartDSA (Linux / Fedora / macOS). Optional argument: DICOM folder or file to open.
DIR="$(cd "$(dirname "$0")" && pwd)"
JAR="$DIR/smartdsa-app/target/smartdsa.jar"
[ -f "$JAR" ] || { echo "smartdsa.jar not found. Build first: mvn clean package"; exit 1; }
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
exec "$JAVA" -Xmx4g -jar "$JAR" "$@"

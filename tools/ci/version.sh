#!/bin/bash
# The app's version, from app/build.gradle.kts
sed -n 's/^ *versionName = "\([0-9.]*\)"$/\1/p' "$(dirname "$0")/../../app/build.gradle.kts" | grep -m1 .

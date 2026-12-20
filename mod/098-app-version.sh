#!/bin/bash
# Keep the APK version independent of imported Telegram gradle.properties.
set -euo pipefail
python3 "$(dirname "$0")/version.py" apply

#!/bin/bash
set -euo pipefail
# exteraGram (exteraSquad), GPLv3+ and ADDITIONAL_TERMS.md
rev=b4d852f48f2734a0bee1a74a0939be621612262a
src=${EXTERA_SOURCE:-"$PWD/.gradle/extera-$rev"}
if [ -z "${EXTERA_SOURCE:-}" ]; then
    if [ ! -d "$src/.git" ]; then
        git init -q "$src"
        git -C "$src" remote add origin https://github.com/exteraSquad/exteraGram.git
    fi
    git -C "$src" sparse-checkout set plugins-pysdk/src plugins-pysdk/tests Tools/maven/com/exteragram/hook \
        Tools/maven/com/bytedance/android/shadowhook TMessagesProj/src/full/java/com/exteragram/messenger/plugins
    git -C "$src" fetch --filter=blob:none --depth=1 origin "$rev"
    git -C "$src" checkout --detach "$rev"
fi
test "$(git -C "$src" rev-parse HEAD)" = "$rev"
python3 plugins/port_sdk.py "$src"
cp plugins/examples/typing_pulse.plugin TMessagesProj_App/src/main/assets/typing_pulse.plugin
python3 plugins/link_hooks.py "$src"
if [ "${CI:-}" = true ]; then python3 -B plugins/check_android_sdk.py "$src"; fi

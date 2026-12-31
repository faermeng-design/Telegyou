#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import os, json, re
p=Path('gradle.properties')
s=p.read_text()
number=int(os.getenv('GITHUB_RUN_NUMBER','0'))
run=int(os.getenv('GITHUB_RUN_ID','0'))
if number and os.getenv('GITHUB_REF')=='refs/heads/feature/plugins-7391':
    # Both jobs inherit the calling workflow's run number.
    code=max(7395+number, int(re.search(r"(?m)^APP_VERSION_CODE=(\d+)$", s)[1]))
    s,n=re.subn(r'(?m)^APP_VERSION_CODE=\d+$',f'APP_VERSION_CODE={code}',s)
    assert n==1
    p.write_text(s)
target=Path('TMessagesProj/src/main/assets/telegyou/release.json')
target.parent.mkdir(parents=True,exist_ok=True)
version=re.search(r'\d+\.\d+\.\d+',next(line for line in Path('mod/java/TelegyouRelease.java').read_text().splitlines() if 'static final String VERSION =' in line))[0]
target.write_text(json.dumps(dict(variant='standard',version=version,build=number,run=run)))
PY

"""Trusted master only. Never execute scripts from a selected build."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import urllib.request
import zipfile

URL = 'https://xoxkwidmrxtyhqnnvzxf.supabase.co/functions/v1/telegyou-updates'
REPO = 'faermeng-design/Telegyou'


def call(action, **body):
    req = urllib.request.Request(os.environ['ACTIONS_ID_TOKEN_REQUEST_URL']+'&audience=telegyou-release',
        headers={'Authorization':'Bearer '+os.environ['ACTIONS_ID_TOKEN_REQUEST_TOKEN']})
    with urllib.request.urlopen(req,timeout=20) as response:
        jwt = json.load(response)['value']
    req = urllib.request.Request(URL, data=json.dumps(dict(body,action=action,oidc=jwt)).encode(),
                                 headers={'Content-Type':'application/json'})
    with urllib.request.urlopen(req, timeout=40) as response:
        return json.load(response)


def gh(*args):
    return subprocess.check_output(['gh',*args],text=True).strip()


def check(ok):
    if not ok:
        raise ValueError('Invalid release candidate or stale request')


def main(inputs):
    action = inputs.get('action','poll')
    state = call('poll')
    if action in ('pause','resume'):
        call(action,revision=state['revision'])
        return
    if action == 'publish':
        call(action,revision=state['revision'],run=int(inputs['run_id']),
             notes=inputs['notes'],mandatory=inputs.get('mandatory')=='true')
        state = call('poll')
    p = state.get('pending')
    if not p:
        print('Нет заявок на публикацию')
        return
    run, build, rev = p['run'],p['build'],state['revision']
    info = json.loads(gh('api',f'repos/{REPO}/actions/runs/{run}'))
    check(info['conclusion']=='success' and info['event']=='push' and info['head_repository']['full_name']==REPO
          and info['head_branch']=='feature/plugins-7391' and info['path']=='.github/workflows/build.yml'
          and info['run_number']==build and build>state['build'])
    tag = f'telegyou-{build}-{rev}'
    m = dict(run=run,build=build,tag=tag)
    with tempfile.TemporaryDirectory() as tmp:
        folder=Path(tmp)
        files=[]
        sdk=Path(os.environ['ANDROID_HOME'])/'build-tools'
        signer=sorted(sdk.glob('*/apksigner'))[-1]
        identities=[]
        for kind, name in [('standard','Telegyou-apk'),('plugins','Telegyou-plugins-apk')]:
            out=folder/kind
            gh('run','download',str(run),'-n',name,'-D',str(out))
            apk,=out.rglob('*.apk')
            check(not apk.is_symlink() and apk.resolve().is_relative_to(out))
            cert=subprocess.check_output([str(signer),'verify','--print-certs',str(apk)],text=True)
            identities.append(re.findall(r'certificate SHA-256 digest: (\w+)',cert))
            with zipfile.ZipFile(apk) as z:
                data=json.loads(z.read('assets/telegyou/release.json'))
            check(data['variant']==kind and data['build']==build and data['run']==run)
            check(re.fullmatch(r'\d+\.\d+\.\d+',data['version']) and m.setdefault('version',data['version'])==data['version'])
            target=folder/(kind+'.apk')
            apk.rename(target)
            files.append(str(target))
            with target.open('rb') as f:
                m[kind]=dict(size=target.stat().st_size,sha256=hashlib.file_digest(f,'sha256').hexdigest())
        check(identities[0] and identities[0]==identities[1])
        notes=folder/'notes.txt'
        notes.write_text(p['notes'])
        check(call('poll')['revision']==rev)
        releases=json.loads(gh('api',f'repos/{REPO}/releases?per_page=100'))
        existing=next((r for r in releases if r['tag_name']==tag),None)
        if not existing:
            gh('release','create',tag,'--draft','--target',info['head_sha'],'--title',
               f"Telegyou {m['version']} ({build})",'--notes-file',str(notes))
        if not existing or existing['draft']:
            gh('release','upload',tag,*files,'--clobber')
            check(call('poll')['revision']==rev)
            gh('release','edit',tag,'--draft=false')
        assets=json.loads(gh('api',f'repos/{REPO}/releases/tags/{tag}'))['assets']
        for k in ('standard','plugins'):
            a,=[a for a in assets if a['name']==k+'.apk']
            check(a['size']==m[k]['size'] and a['digest']=='sha256:'+m[k]['sha256'])
        call('commit',revision=rev,manifest=m)
        print('Опубликовано',tag)


if __name__=='__main__':
    main(json.loads(Path(os.environ['GITHUB_EVENT_PATH']).read_text()).get('inputs') or {})

"""No network, no GitHub write permissions, no real releases."""
import hashlib
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

path = Path(__file__).resolve().parents[2]/'.github/release/publish.py'
spec = importlib.util.spec_from_file_location('release', path)
release = importlib.util.module_from_spec(spec)
spec.loader.exec_module(release)


class ReleaseTest(unittest.TestCase):
    def setUp(self):
        self.state = dict(revision=3, pending=None, active=False, build=453)
        self.events = []
        self.files = []
        self.bad_variant = False
        self.pending = dict(run=111, build=460, notes='Test "notes"', mandatory=True)
        for name, mock in [('call',self.api),('gh',self.gh)]:
            patcher=patch.object(release,name,mock)
            patcher.start()
            self.addCleanup(patcher.stop)

    def api(self,action,**kwargs):
        self.events.append(action)
        if action=='poll':
            return self.state.copy()
        self.assertEqual(kwargs['revision'],self.state['revision'])
        self.state['revision']+=1
        if action=='publish':
            self.assertTrue(kwargs['mandatory'])
            self.state['pending']=self.pending
        if action=='commit':
            self.assertEqual(len(self.files),2)
            self.assertEqual(kwargs['manifest']['version'],'4.0.0')

    def gh(self,*cmd):
        if cmd[0]=='api':
            if 'actions/runs' in cmd[1]:
                return json.dumps(dict(conclusion='success',event='push',head_repository={'full_name':release.REPO},
                          head_branch='feature/plugins-7391',path='.github/workflows/build.yml',run_number=460,head_sha='abc'))
            if '/tags/' in cmd[1]:
                return json.dumps({'assets':self.files})
            return '[]'
        if cmd[0]=='run':
            out=Path(cmd[-1])
            out.mkdir()
            with zipfile.ZipFile(out/'app.apk','w') as z:
                z.writestr('assets/telegyou/release.json',json.dumps(dict(run=111, build=460,
                           version='4.0.0',variant='standard' if self.bad_variant else out.name)))
        elif cmd[1]=='upload':
            for file in map(Path,cmd[3:5]):
                self.files.append(dict(name=file.name,size=file.stat().st_size,
                                  digest='sha256:'+hashlib.sha256(file.read_bytes()).hexdigest()))
        elif cmd[1]=='edit':
            self.events.append('public')

    def execute(self,inputs):
        with tempfile.TemporaryDirectory() as sdk:
            p=Path(sdk)/'build-tools/35/apksigner'
            p.parent.mkdir(parents=True)
            p.touch()
            with patch.dict(release.os.environ,ANDROID_HOME=sdk),patch.object(release.subprocess,'check_output',return_value='Signer #1 certificate SHA-256 digest: abc'):
                release.main(inputs)

    def test_idle_pause_resume(self):
        self.execute({})
        self.execute(dict(action='pause'))
        self.execute(dict(action='resume'))
        self.assertEqual(self.events,['poll','poll','pause','poll','resume'])

    def test_manual(self):
        self.execute(dict(action='publish',run_id='111',notes=self.pending['notes'],mandatory='true'))
        self.assertEqual(self.events[-2:],['public','commit'])

    def test_queue(self):
        self.state['pending']=self.pending
        self.execute({})
        self.assertEqual(self.events[-2:],['public','commit'])

    def test_wrong_variant(self):
        self.state['pending']=self.pending
        self.bad_variant=True
        with self.assertRaises(ValueError):
            self.execute({})
        self.assertNotIn('public',self.events)

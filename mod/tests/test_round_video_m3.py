import os
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
BASE = Path('TMessagesProj/src/main/java/org/telegram')
FILES = ('utils/roundvideo/RoundVideoShapes.java', 'ui/Components/InstantCameraView2.java',
         'ui/Components/RoundVideoProgressView.java', 'ui/Components/VideoMessageShapeIsland.java')

class RoundVideoM3Test(unittest.TestCase):
    def test_patch_applies_twice_and_keeps_original_mode(self):
        with tempfile.TemporaryDirectory() as directory:
            dest = Path(directory)
            for name in FILES:
                target = dest / BASE / name
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(subprocess.check_output(['git', 'show', f'HEAD:{BASE / name}'], cwd=ROOT))
            script = ROOT / 'mod/122-round-video-135.sh'
            subprocess.run(['bash', str(script)], cwd=dest, check=True, stdout=subprocess.DEVNULL)
            first = [(dest / BASE / name).read_bytes() for name in FILES]
            subprocess.run(['bash', str(script)], cwd=dest, check=True, stdout=subprocess.DEVNULL)
            self.assertEqual(first, [(dest / BASE / name).read_bytes() for name in FILES])
            camera = first[1].decode()
            menu = first[3].decode()
            self.assertIn('if (m3RoundStyle) { // telegyou:m3-round-controls', camera)
            self.assertIn('if (m3RoundStyle) { // telegyou:m3-round-island', camera)
            self.assertIn('CubicBezierInterpolator.EASE_OUT_BACK', camera)
            self.assertIn('m3Menu ? 192 : OPEN_DP', menu)
            self.assertIn('areAnimatorsEnabled()', menu)
            self.assertIn('performAccessibilityAction', menu)

if __name__ == '__main__':
    unittest.main()

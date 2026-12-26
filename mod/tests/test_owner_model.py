import hashlib
from pathlib import Path
import tempfile
import unittest


class OwnerModelTest(unittest.TestCase):
    def test_android_assets(self):
        root = Path(__file__).resolve().parents[2]
        mod = root / "mod"
        script = (mod / "110-badge-3d.sh").read_text()
        assets = script[script.index("assets_src ="):script.index("# 3. Upgrade")]
        with tempfile.TemporaryDirectory() as tmp:
            import shutil
            exec(assets, {"Path": lambda p: (Path(tmp) if p.startswith("TMessagesProj") else root) / p,
                          "shutil": shutil})
            model = Path(tmp) / "TMessagesProj/src/main/assets/telegyou/badge3d/owner_v1.glb"
            data = model.read_bytes()
            self.assertEqual(data[:4], b"glTF")
            config = (mod / "java/TelegyouBadgeModelConfig.java").read_text()
            self.assertIn(hashlib.sha256(data).hexdigest(), config)

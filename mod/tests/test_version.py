import sys
from pathlib import Path
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from version import base_code, patch_gradle, check_badging, check_signer, CERT_SHA256, PACKAGE


class VersionTests(unittest.TestCase):
    def test_version_is_independent_and_monotonic(self):
        self.assertEqual(base_code("4.0.0") * 10 + 9, 73789)
        self.assertGreater(base_code("4.0.1"), base_code("4.0.0"))
        self.assertGreater(base_code("4.1.0"), base_code("4.0.99"))
        self.assertGreater(base_code("5.0.0"), base_code("4.99.99"))
        for value in ("3.9.0", "4.100.0", "4.0.100", "4.01.0", "13.4", "99999.0.0"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                base_code(value)

    def test_patch_and_reapply(self):
        source = '    defaultConfig.versionCode = Integer.parseInt(APP_VERSION_CODE)\n    defaultConfig {\n        versionName APP_VERSION_NAME\n    }\n'
        patched = patch_gradle(source, "4.0.0")
        self.assertIn('defaultConfig.versionCode = 7378', patched)
        self.assertIn('versionName "4.0.0"', patched)
        self.assertEqual(patch_gradle(patched, "4.0.0"), patched)
        self.assertIn('versionName "4.0.1"', patch_gradle(patched, "4.0.1"))
        with self.assertRaises(ValueError):
            patch_gradle(source.replace("versionName APP_VERSION_NAME", ""), "4.0.0")

    def test_actual_apk_metadata(self):
        def sample(code, name, package=PACKAGE):
            return f"package: name='{package}' versionCode='{code}' versionName='{name}' platformBuildVersionName='16'\n"
        check_badging(sample(73789, "4.0.0"), "4.0.0")
        for value in (sample(73719, "13.4.0"), sample(73779, "4.0.0"), sample(73789, "13.4.0"), sample(73789, "4.0.0", "org.telegram.messenger"), ""):
            with self.subTest(value=value), self.assertRaises(ValueError):
                check_badging(value, "4.0.0")

    def test_apk_signer(self):
        check_signer(f"Signer #1 certificate SHA-256 digest: {CERT_SHA256}\n")
        with self.assertRaises(ValueError):
            check_signer("Signer #1 certificate SHA-256 digest: " + "a" * 64)
        with self.assertRaises(ValueError):
            check_signer("")


if __name__ == "__main__":
    unittest.main()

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
            config = (mod / "java/TelegyouBadgeModelConfig.java").read_text()
            for key in ("owner", "official", "developer", "end_2026", "million_messages"):
                model = Path(tmp) / f"TMessagesProj/src/main/assets/telegyou/badge3d/{key}_v1.glb"
                data = model.read_bytes()
                self.assertEqual(data[:4], b"glTF")
                self.assertIn(hashlib.sha256(data).hexdigest(), config)

    def test_nullable_catalog(self):
        """Android optString returns the literal "null" for JSONObject.NULL."""
        import os
        import subprocess
        source = (Path(__file__).resolve().parents[1] / 'java/TelegyouBadgeModelConfig.java').read_text()
        code = 'import java.util.*;\n' + source[source.index('public final class'):source.index('    public static String resolveTitle')]
        code += source[source.index('    static String sanitizeToken'):source.rindex('}')]
        code += """
    static class Context {}
    static class TelegyouPersonalGoal { static final String KEY="million_messages"; }
    static class JSONObject extends HashMap<String,String> {
        String optString(String key, String fallback) {
            return containsKey(key) ? String.valueOf(get(key)) : fallback;
        }
        boolean isNull(String key) {return get(key)==null;}
    }
    static class TelegyouEdgeClient {
        static JSONObject catalog=new JSONObject();
        static JSONObject peekCatalogBadge(String key){return catalog;}
        static String rewriteAssetUrl(String url){return url;}
        static String edgeBaseUrl(){return "https://example.org";}
    }
    public static void main(String[] args) {
        JSONObject row=TelegyouEdgeClient.catalog;
        for(String k:new String[]{"model_url","model_version","model_sha256"}) row.put(k,null);
        for(String key:new String[]{"owner","million_messages","official","developer","end_2026"}) {
            Spec s=resolve(null,key,-1,row);
            assert s.isBundled() : s.version;
            assert s.sha256.equals(DEFAULTS.get(key).sha256);
        }
        JSONObject remote=new JSONObject();
        remote.put("model_url","https://example.org/owner_v2.glb");
        remote.put("model_version","v2");
        remote.put("model_sha256","a".repeat(64));
        TelegyouEdgeClient.catalog=remote;
        Spec updated=resolve(null,"owner",2,row);
        assert !updated.isBundled() && updated.version.equals("v2");
        assert updated.sha256.equals("a".repeat(64));
    }
}
"""
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "TelegyouBadgeModelConfig.java"
            path.write_text(code)
            if "ECJ_JAR" in os.environ:
                subprocess.run(["java", "-jar", os.environ["ECJ_JAR"], "-17", "-nowarn", str(path)], check=True)
                subprocess.run(["java", "-ea", "-cp", directory, path.stem], check=True)
            else:
                subprocess.run(["java", "-ea", str(path)], check=True)

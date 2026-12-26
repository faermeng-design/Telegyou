"""JVM smoke test with in-memory Android substitutes. Set ECJ_JAR if javac is missing."""
import os
from pathlib import Path
import subprocess
import tempfile

mod = Path(__file__).resolve().parents[1]
script = next(mod.glob('107-*')).read_text()
compile(script.split("<<'PY'\n", 1)[1].rsplit('\nPY', 1)[0], '107', 'exec')
assert 'getString("refresh"' not in script and 'putString("access"' not in script
src = (mod / 'java/TelegyouSessionStore.java').read_text()
src = '\n'.join(line for line in src.splitlines() if not line.startswith('import android.'))
src = src[:src.index('    private static SecretKey key()')] + '''
    static SecretKey testKey;
    private static SecretKey key() throws Exception {
        if (testKey == null) testKey = KeyGenerator.getInstance("AES").generateKey();
        return testKey;
    }
''' + src[src.index('    private static byte[] aad'):]
src += """
class Build { static class VERSION { static int SDK_INT = 22; } }
class Base64 {
    static int NO_WRAP = 2;
    static byte[] decode(String s, int flags) { return java.util.Base64.getDecoder().decode(s); }
    static String encodeToString(byte[] b, int flags) { return java.util.Base64.getEncoder().encodeToString(b); }
}
class SharedPreferences extends java.util.HashMap<String,String> {
    boolean contains(String k) { return containsKey(k); }
    String getString(String k,String d) { return getOrDefault(k,d); }
    Editor edit() { return new Editor(); }
    class Editor {
        Editor putString(String k,String v) { put(k,v); return this; }
        Editor putBoolean(String k,boolean v) { return putString(k,String.valueOf(v)); }
        Editor remove(String k) { SharedPreferences.this.remove(k); return this; }
        boolean commit() { return true; }
        void apply() {}
    }
}
class Test {
    public static void main(String[] args) throws Exception {
        SharedPreferences p = new SharedPreferences();
        TelegyouSessionStore.write(p,"1","access1","refresh1").apply();
        assert p.contains("refresh");
        Build.VERSION.SDK_INT = 23;
        assert TelegyouSessionStore.read(p,"1").access.equals("access1");
        assert !p.contains("access") && !p.contains("refresh");
        assert TelegyouSessionStore.hasSession(p);
        assert TelegyouSessionStore.read(p,"1").refresh.equals("refresh1");
        String first = p.toString();
        TelegyouSessionStore.write(p,"1","access1","refresh1").apply();
        assert !first.equals(p.toString());
        TelegyouSessionStore.write(p,"1","access2","refresh2").apply();
        assert TelegyouSessionStore.read(p,"1").refresh.equals("refresh2");
        try { TelegyouSessionStore.read(p,"2"); throw new AssertionError(); }
        catch (TelegyouSessionStore.PairingRequired expected) {}
        TelegyouSessionStore.testKey = null;
        try { TelegyouSessionStore.read(p,"1"); throw new AssertionError(); }
        catch (TelegyouSessionStore.PairingRequired expected) {}
        assert p.get("requires_pairing").equals("true");
    }
}
"""
with tempfile.TemporaryDirectory() as tmp:
    Path(tmp, 'TelegyouSessionStore.java').write_text(src)
    compiler = ['java', '-jar', os.environ['ECJ_JAR'], '-17', '-nowarn'] if 'ECJ_JAR' in os.environ else ['javac']
    subprocess.run(compiler + ['-d', tmp, 'TelegyouSessionStore.java'], cwd=tmp, check=True)
    subprocess.run(['java', '-ea', '-cp', tmp, 'org.telegram.ui.Test'], check=True)

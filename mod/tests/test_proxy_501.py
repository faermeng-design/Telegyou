import unittest
from test_login_snow_410 import ROOT, run_java

JAVA = ROOT / 'TMessagesProj/src/main/java/org/telegram'


class Proxy501(unittest.TestCase):
    def test_proxy_input(self):
        src = (JAVA / 'utils/proxy/ProxySettings.java').read_text()
        run_java("""
class Test {
    enum Type { SOCKS5, WEB, MTPROTO }
    Type type;
    String address = "example.org", secret;
    int port;
    static class TextUtils {
        static boolean isEmpty(String s) { return s == null || s.isEmpty(); }
    }
    boolean isValidWebAddress(String s) { return true; }
    boolean isValidWebProxySecret(String s) { return true; }
""" + src[src.index('public boolean isValid()'):src.index('public String getLink()')] + """
    public static void main(String[] args) {
        Test t = new Test();
        t.type = Type.SOCKS5;
        assert !t.isValid();
        t.port = 65536;
        assert !t.isValid();
        t.port = 65535;
        assert t.isValid();
        t.type = Type.MTPROTO;
        assert !t.isValid();
        t.secret = "0123456789abcdef0123456789abcdef";
        assert t.isValid();
        t.type = Type.WEB;
        t.port = 0;
        assert t.isValid();
    }
}""")

    def test_rotation_gate(self):
        src = (JAVA / 'messenger/ProxyRotationController.java').read_text()
        run_java("""
class Test {
    static class SharedConfig {
        static boolean proxyRotationEnabled, enabled;
        static java.util.List<Integer> proxyList = new java.util.ArrayList<>();
        static boolean isProxyEnabled() { return enabled; }
    }
""" + src[src.index('private boolean canRotate()'):src.index('private void cancelRotation()')] + """
    public static void main(String[] args) {
        Test t = new Test();
        SharedConfig.enabled = SharedConfig.proxyRotationEnabled = true;
        SharedConfig.proxyList.add(1);
        assert !t.canRotate();
        SharedConfig.proxyList.add(2);
        assert t.canRotate();
        SharedConfig.enabled = false;
        assert !t.canRotate();
        SharedConfig.proxyRotationEnabled = false;
        SharedConfig.enabled = true;
        assert !t.canRotate();
    }
}""")

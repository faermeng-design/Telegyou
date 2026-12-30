from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
LOGIN = (ROOT / 'TMessagesProj/src/main/java/org/telegram/ui/LoginActivity.java').read_text()
SNOW = (ROOT / 'mod/java/TelegyouSnow.java').read_text()


def run_java(source):
    with tempfile.TemporaryDirectory() as directory:
        path = Path(directory) / 'Test.java'
        path.write_text(source)
        subprocess.run(['javac', str(path)], check=True)
        subprocess.run(['java', '-ea', '-cp', directory, 'Test'], check=True)


class LoginSnow410(unittest.TestCase):
    def test_sms_deadline(self):
        methods = LOGIN[LOGIN.index('private int smsGeneration;'):LOGIN.index('private void requestVerifiedSms(')]
        run_java("""
class Test {
    static class AndroidUtilities {
        static Runnable scheduled;
        static void cancelRunOnUIThread(Runnable r) { if (r == scheduled) scheduled = null; }
        static void runOnUIThread(Runnable r, long ms) { assert ms == 45000; scheduled = r; }
    }
    boolean isRequestingFirebaseSms;
    int alerts, cancels;
    Test getParentActivity() { return this; }
    boolean isFinishing() { return false; }
    void needHideProgress(boolean cancel) { if (cancel) cancels++; }
    void needShowAlert(String title, String message) { alerts++; }
    String getString(int res) { return ""; }
    static class R { static class string { static int AppName, ErrorOccurred; } }
""" + methods + """
    void check() {
        int first = beginSmsCheck();
        Runnable stale = smsDeadline;
        int fallback = beginSmsCheck();
        assert fallback != first;
        stale.run();
        assert isRequestingFirebaseSms && alerts == 0 && cancels == 0;
        Runnable timeout = smsDeadline;
        timeout.run();
        timeout.run();
        assert !isRequestingFirebaseSms && alerts == 1 && cancels == 1;
        assert smsGeneration != fallback && AndroidUtilities.scheduled == null;
        int retry = beginSmsCheck();
        Runnable abandoned = smsDeadline;
        cancelSmsCheck();
        abandoned.run();
        assert smsGeneration != retry && alerts == 1 && cancels == 1;
    }
    public static void main(String[] args) { new Test().check(); }
}
""")

    def test_phone_flow(self):
        block = LOGIN[LOGIN.index('private void startSmsVerification'):LOGIN.index('private TLRPC.TL_help_termsOfService currentTermsOfService;', LOGIN.index('private void startSmsVerification'))]
        self.assertIn('resendCodeFromSafetyNet(generation, params, res, "GOOGLE_PLAY_SERVICES_NOT_AVAILABLE")', block)
        self.assertLess(block.index('final int generation = beginSmsCheck();'), block.index('startSmsVerification(generation, params, res, animate);'))
        self.assertIn('Base64.URL_SAFE | Base64.NO_WRAP', block)
        self.assertIn('if (fallback != smsGeneration) return;', LOGIN)
        self.assertIn('pendingSms != smsGeneration || pendingRequest != progressRequestId', LOGIN)
        self.assertIn('watchPhoneRequest(passwordAttempt, passwordRequest);', LOGIN)
        self.assertIn('if (passwordAttempt != sendCodeAttempt) return;', LOGIN)

    def test_snow_cadence(self):
        method = SNOW[SNOW.index('private static long frameDelay'):SNOW.index('private boolean delayedFrame')]
        run_java('class Test {\n' + method + """
            public static void main(String[] args) {
                assert frameDelay(true, false, false) == 0;
                assert frameDelay(true, true, false) == 67;
                assert frameDelay(true, true, true) == 67;
                assert frameDelay(true, false, true) == 0;
                assert frameDelay(false, true, true) == 2000;
                assert frameDelay(false, false, false) == 2000;
            }
        }""")
        draw = SNOW[SNOW.index('protected void onDraw(Canvas canvas)'):SNOW.index('public void onWindowFocusChanged')]
        self.assertNotIn('!motionAllowed', draw)
        self.assertIn('!animate || last == 0', draw)
        self.assertLess(draw.index('canvas.drawPoints'), draw.index('frameDelay('))

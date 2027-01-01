import unittest
from test_login_snow_410 import LOGIN, run_java


class PhoneLogin501(unittest.TestCase):
    def test_confirmation_and_lifecycle(self):
        state = LOGIN[LOGIN.index('private boolean phoneRequestPending;'):LOGIN.index('private static void addLoginTokens')]
        submit = LOGIN[LOGIN.index('private void submitConfirmedNumber'):LOGIN.index('private void preparePhoneRequest')]
        watch = LOGIN[LOGIN.index('private void watchPhoneRequest'):LOGIN.index('private boolean numberFilled;')]
        run_java("""
class Test {
    int currentAccount, currentViewNum, progressRequestId, VIEW_PHONE_INPUT, calls, delivered, alerts, invalid;
    boolean paused, isRequestingFirebaseSms;
    static class TelegyouConnectionTrace { static void record(Object c, String step, String result) {} }
    Object phoneOutlineView;
    Runnable pendingCodePage;
    static class Field { String getText() { return "123"; } }
    Field codeField = new Field(), phoneField = new Field();
    static class AndroidUtilities {
        static Runnable timer;
        static void cancelRunOnUIThread(Runnable r) { if (timer == r) timer = null; }
        static void runOnUIThread(Runnable r, long ms) { assert ms == 30000; timer = r; }
    }
    static class ConnectionsManager {
        static ConnectionsManager getInstance(int account) { return new ConnectionsManager(); }
        void cancelRequest(int id, boolean notify) { assert id > 0; }
    }
    static class PhoneFormat { static String stripExceptNumbers(String s) { return s.replaceAll("[^0-9]", ""); } }
    static class TextUtils { static boolean isEmpty(String s) { return s.isEmpty(); } }
    static class R { static class string { static int AppName, ErrorOccurred; } }
    String getString(int id) { return ""; }
    void needShowAlert(String a, String b) { alerts++; }
    void onFieldError(Object field, boolean animate) { invalid++; }
    void needShowProgress(int id, boolean animate) { progressRequestId = id; }
    void needHideProgress(boolean cancel, boolean animate) { progressRequestId = 0; }
    Test getParentActivity() { return this; }
    boolean codePageUnavailable() { return paused; }
    void preparePhoneRequest() {
        phoneRequestPending = true;
        watchPhoneRequest(++sendCodeAttempt, ++calls);
    }
""" + state + submit + watch + """
    void check() {
        submitConfirmedNumber("+123 456");
        assert invalid == 1 && calls == 0;
        submitConfirmedNumber("+123 1-23");
        submitConfirmedNumber("+123 123");
        assert calls == 1 && phoneRequestPending;
        int first = sendCodeAttempt;
        Runnable stale = AndroidUtilities.timer;
        clearSendCodeAttempt();
        submitConfirmedNumber("+123 123");
        stale.run();
        finishPhoneRequest(first, () -> delivered++);
        assert delivered == 0 && alerts == 0 && phoneRequestPending;
        AndroidUtilities.timer.run();
        assert alerts == 1 && !phoneRequestPending && progressRequestId == 0;
        submitConfirmedNumber("+123 123");
        paused = true;
        int active = sendCodeAttempt;
        finishPhoneRequest(active, () -> delivered++);
        assert delivered == 0 && pendingCodePage != null && AndroidUtilities.timer == null;
        paused = false;
        pendingCodePage.run();
        finishPhoneRequest(active, () -> delivered++);
        assert delivered == 1 && calls == 3;
    }
    public static void main(String[] args) { new Test().check(); }
}
""")

    def test_optional_tokens(self):
        tokens = LOGIN[LOGIN.index('private static void addLoginTokens'):LOGIN.index('public class PhoneView extends')]
        run_java("""
import java.util.ArrayList;
class Test {
    static class FileLog { static void d(String msg) {} }
    static class TLRPC {
        static class TL_codeSettings { int flags; ArrayList<byte[]> logout_tokens = new ArrayList<>(); }
        static class TL_auth_authorization { byte[] future_auth_token; }
        static class TL_auth_loggedOut extends TL_auth_authorization {}
    }
    static class AuthTokensHelper {
        static ArrayList<TLRPC.TL_auth_authorization> getSavedLogInTokens() { throw new IllegalArgumentException(); }
        static ArrayList<TLRPC.TL_auth_loggedOut> list = new ArrayList<>();
        static ArrayList<TLRPC.TL_auth_loggedOut> getSavedLogOutTokens() { return list; }
    }
""" + tokens + """
    public static void main(String[] args) {
        TLRPC.TL_codeSettings settings = new TLRPC.TL_codeSettings();
        AuthTokensHelper.list.add(null);
        AuthTokensHelper.list.add(new TLRPC.TL_auth_loggedOut());
        addLoginTokens(settings);
        assert settings.flags == 0 && settings.logout_tokens.isEmpty();
        for (int i = 0; i < 25; i++) {
            TLRPC.TL_auth_loggedOut token = new TLRPC.TL_auth_loggedOut();
            token.future_auth_token = new byte[]{1};
            AuthTokensHelper.list.add(token);
        }
        addLoginTokens(settings);
        assert settings.flags == 64 && settings.logout_tokens.size() == 20;
    }
}
""")

from pathlib import Path
import unittest
from test_login_snow_410 import run_java

ROOT = Path(__file__).resolve().parents[2]


class Stability501(unittest.TestCase):
    def test_plugin_crashes_must_be_distinct_and_recent(self):
        src = (ROOT / 'plugins/java/TelegyouPlugins.java').read_text()
        method = src[src.index('private static boolean repeatedCrash'):src.index('private static boolean recoverAfterCrashes')]
        run_java('class Test {\n' + method + """
    public static void main(String[] args) {
        assert !repeatedCrash(0, 100, 200, 300);
        assert !repeatedCrash(100, 150, 100, 250);
        assert !repeatedCrash(100, 150, 201, 200);
        assert repeatedCrash(100, 150, 600100, 700000);
        assert !repeatedCrash(100, 150, 600101, 700000);
    }
}""")

    def test_gift_updates_and_stale_positions(self):
        src = (ROOT / 'TMessagesProj/src/main/java/org/telegram/ui/Stars/StarsController.java').read_text()
        methods = ''
        for sig in ('public void reorder(int fromPosition', 'public void set(int index, Object obj)', 'public int findGiftToUpgrade('):
            i = src.index(sig, src.index('class GiftsList'))
            methods += src[i:src.index('\n        }', i)] + '\n}\n'
        run_java("""
import java.util.*;
class Test {
    int currentAccount, dialogId;
    static class StarGiftSheet { static boolean isMineWithActions(int a, int b) { return true; } }
    static class TL_stars { static class SavedStarGift { Object gift; boolean can_upgrade; } }
    final ArrayList<TL_stars.SavedStarGift> gifts = new ArrayList<>();
""" + methods + """
    public static void main(String[] args) {
        Test t = new Test();
        t.reorder(0, 0);
        assert t.findGiftToUpgrade(2) == -1;
        TL_stars.SavedStarGift a = new TL_stars.SavedStarGift(), b = new TL_stars.SavedStarGift();
        a.gift = b.gift = new Object();
        t.gifts.add(a);
        t.reorder(0, 0);
        t.set(0, new TL_stars.SavedStarGift());
        assert t.gifts.get(0) == a;
        t.gifts.add(b);
        t.reorder(0, 1);
        t.reorder(0, 2);
        t.reorder(-1, 1);
        assert t.gifts.equals(Arrays.asList(b, a));
        a.can_upgrade = true;
        assert t.findGiftToUpgrade(Integer.MAX_VALUE) == 1;
    }
}""")

    def test_video_budget_and_eviction(self):
        src = (ROOT / 'mod/java/TelegyouBannerVideo.java').read_text()
        run_java("""
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
class FileLog { static void e(Throwable t) { throw new AssertionError(t); } }
class android { static class os { static class Build { static class VERSION { static int SDK_INT = 27; } } } }
class Bitmap {
    int getAllocationByteCount() { return 400 * 400 * 4; }
    int getHeight() { return 400; }
    int getWidth() { return 400; }
    boolean recycled;
    void recycle() { recycled = true; }
    boolean isRecycled() { return recycled; }
    static Bitmap createScaledBitmap(Bitmap b,int w,int h,boolean filter) { return b; }
}
class LruCache<K,V> extends HashMap<K,V> {
    LruCache(int bytes) {}
    protected int sizeOf(K key, V value) { return 1; }
}
class MediaMetadataRetriever {
    static int METADATA_KEY_DURATION, OPTION_CLOSEST, OPTION_CLOSEST_SYNC;
    void setDataSource(String path) {}
    void release() {}
    String extractMetadata(int key) { return "6000"; }
    Bitmap getFrameAtTime(long t, int mode) { throw new AssertionError(); }
    Bitmap getScaledFrameAtTime(long t, int mode, int w, int h) { return new Bitmap(); }
}
class Test {
""" + src.split('public class TelegyouBannerVideo {', 1)[1].rsplit('}', 1)[0] + """
    public static void main(String[] args) {
        Anim a = decode(new File("."));
        assert a != null && a.frames.length * 640000 <= ANIM_BYTES;
        assert a.frameDelayMs * a.frames.length > 5900;
        put(12, a);
        invalidate(12);
        assert !a.frameFor(1234).isRecycled();
    }
}""")

    def test_recovery_keeps_normal_exits_out_of_crash_count(self):
        src = (ROOT / 'plugins/java/TelegyouPlugins.java').read_text()
        methods = src[src.index('private static boolean checkedPreviousExit'):src.index('private static void reloadNow')]
        run_java("""
import java.util.*;
import java.io.File;
class Test {
    static class android {
        static class os { static class Build { static class VERSION { static int SDK_INT = 31; } } }
        static class app {
            static class ActivityManager {
                List<ApplicationExitInfo> getHistoricalProcessExitReasons(String name, int pid, int limit) {
                    return Arrays.asList(new ApplicationExitInfo());
                }
            }
            static class ApplicationExitInfo {
                static final int REASON_CRASH = 4, REASON_CRASH_NATIVE = 5;
                static int reason;
                static long when;
                String getProcessName() { return "main"; }
                int getReason() { return reason; }
                long getTimestamp() { return when; }
            }
        }
    }
    static class Context {
        static final String ACTIVITY_SERVICE = "activity";
        File getNoBackupFilesDir() { return new File("."); }
        String getPackageName() { return "main"; }
        Object getSystemService(String name) { return new android.app.ActivityManager(); }
    }
    static class ApplicationLoader { static Context applicationContext = new Context(); }
    static class SharedPreferences {
        Map<String,Long> values = new HashMap<>();
        boolean safe;
        long getLong(String k,long fallback) { return values.getOrDefault(k, fallback); }
        Editor edit() { return new Editor(); }
        class Editor {
            Editor remove(String k) { values.remove(k); return this; }
            Editor putLong(String k,long v) { values.put(k,v); return this; }
            Editor putBoolean(String k,boolean v) { assert k.equals("safe_mode"); safe = v; return this; }
            void commit() {}
        }
    }
""" + methods + """
    static boolean simulate(SharedPreferences p, long at, int reason) {
        checkedPreviousExit = false;
        p.edit().putLong("plugins_active_since", at - 1000);
        android.app.ApplicationExitInfo.when = at;
        android.app.ApplicationExitInfo.reason = reason;
        return recoverAfterCrashes(p);
    }
    public static void main(String[] args) {
        SharedPreferences p = new SharedPreferences();
        long now = System.currentTimeMillis();
        assert !simulate(p, now-10000, 4);
        assert !simulate(p, now-8000, 3);
        assert !simulate(p, now-6000, 5);
        assert !p.safe;
        assert simulate(p, now-3000, 4) && p.safe;
        assert p.values.isEmpty();
    }
}""")

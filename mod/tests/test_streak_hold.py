"""Exercise HoldButton callbacks with a deterministic clock and a fake View queue."""
from pathlib import Path
import subprocess
import tempfile
import unittest


class HoldTest(unittest.TestCase):
    def test_continuous_press(self):
        source = (Path(__file__).resolve().parents[1] / "java/TelegyouStreakFragment.java").read_text()
        self.assertNotIn("confirmBreak", source)
        self.assertIn("if (holdButton != null) holdButton.cancelHold();", source)
        hold = source.split("class HoldButton extends TextView {")[1]
        timer = hold[:hold.index("private final Paint")]
        callbacks = hold[hold.index("private final Runnable finish"):hold.index("@Override protected void onDraw")]
        callbacks = callbacks.replace("@Override ", "").replace("super.onDetachedFromWindow();", "")
        callbacks = callbacks.replace("super.onWindowFocusChanged(focused);", "")
        callbacks = callbacks.replace("android.os.SystemClock.uptimeMillis()", "now")
        harness = """
class HoldTest {
    boolean holding;
    int dialogId = 1;
    long now, started, deadline;
    Runnable queued;
    static class MotionEvent {
        static final int ACTION_DOWN=0, ACTION_MOVE=2;
        int action;
        MotionEvent(int a) {action=a;}
        int getActionMasked() {return action;}
        float getX() {return action==2 ? 101 : 1;}
        float getY() {return 1;}
        int getPointerCount() {return action==5 ? 2 : 1;}
    }
    static class TelegyouUi {static void tick(Object v) {}}
    static class TelegyouStreak {
        static int count;
        static int get(int id) {return id;}
        static boolean active(int id) {return true;}
        static boolean endByUser(int id) {count++;return true;}
    }
    void invalidate() {}
    void rebuild() {}
    boolean isShown() {return true;}
    boolean hasWindowFocus() {return true;}
    boolean isAttachedToWindow() {return true;}
    int getWidth() {return 100;}
    int getHeight() {return 50;}
    void postDelayed(Runnable r,long delay) {queued=r;deadline=now+delay;}
    void removeCallbacks(Runnable r) {if(queued==r) queued=null;}
    void advance(int ms) {now+=ms;if(queued!=null && deadline<=now) queued.run();}
    void run() {
        for(int event : new int[]{1,2,3,5,6,7}) {
            onTouchEvent(new MotionEvent(0));
            advance(4999);
            assert TelegyouStreak.count==0;
            if(event==6) onWindowFocusChanged(false);
            else if(event==7) onDetachedFromWindow();
            else onTouchEvent(new MotionEvent(event));
            advance(6000);
            assert TelegyouStreak.count==0;
        }
        onTouchEvent(new MotionEvent(0));
        advance(4999);
        assert TelegyouStreak.count==0;
        advance(1);
        assert TelegyouStreak.count==1;
        advance(5000);
        assert TelegyouStreak.count==1;
    }
    public static void main(String[] args) { new HoldTest().run(); }
"""
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'HoldTest.java'
            path.write_text(harness + timer + callbacks + "}")
            subprocess.run(["java", "-ea", str(path)], check=True)

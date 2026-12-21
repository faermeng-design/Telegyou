"""Exercise the production swipe handler and streak thresholds without an Android device."""
import subprocess
import tempfile
import unittest
from pathlib import Path

SOURCE = Path(__file__).resolve().parents[1] / "java"


class CallsAndStreaks(unittest.TestCase):
    def test_swipes_and_colors(self):
        calls = (SOURCE / "TelegyouCallView.java").read_text()
        streaks = (SOURCE / "TelegyouStreak.java").read_text()
        colors = streaks[streaks.index("public static int planeColor"):streaks.index("public static int badgeDays")]
        swipe = calls[calls.index("private float range()"):calls.index("@Override protected void onDraw(Canvas c)")]
        code = """
class Gestures {
    float origin, offset;
    boolean tracking;
    int result;
    Gestures actions = this;
    int getWidth() { return 316; }
    int getHeight() { return 76; }
    Gestures getParent() { return this; }
    void requestDisallowInterceptTouchEvent(boolean disallow) {}
    void invalidate() {}
    void answer(boolean yes) { result += yes ? 1 : -1; }
    static class MotionEvent {
        static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5;
        final int action; final float x;
        MotionEvent(int action,float x) {this.action=action; this.x=x;}
        int getActionMasked() {return action;}
        float getX() {return x;}
    }
    void check(float start, float delta, int end, int expected) {
        result=0;
        onTouchEvent(new MotionEvent(0,start));
        onTouchEvent(new MotionEvent(2,start+delta));
        onTouchEvent(new MotionEvent(end,start+delta));
        onTouchEvent(new MotionEvent(1,start+delta));
        assert result==expected && !tracking && offset==0;
    }
    public static void main(String[] args) {
        Gestures g=new Gestures();
        for(int sign : new int[]{1,-1}) {
            g.check(158, sign*77, 1, 0);
            g.check(158, sign*78, 1, sign);
            g.check(158, sign*130, 1, sign);
            g.check(158, sign*100, 3, 0);
            g.check(158, sign*100, 5, 0);
            g.check(20, sign*110, 1, 0);
        }
        for (int d=0;d<=365;d++) {
            int expected=d<10?0xffffffff:d<20?0xffffd54f:d<50?0xffff525f:d<100?0xffae80ff:0xff70ccff;
            assert planeColor(d)==expected;
        }
    }
"""
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "Gestures.java"
            path.write_text(code + colors + swipe.replace("@Override ", "") + "}")
            subprocess.run(["java", "-ea", str(path)], check=True)

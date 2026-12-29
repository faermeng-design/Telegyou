from pathlib import Path
import subprocess
import tempfile
import unittest

JAVA = Path(__file__).resolve().parents[1] / 'java'


class RenderingTest(unittest.TestCase):
    def test_frame_pacing_and_message_contrast(self):
        snow = (JAVA / 'TelegyouSnow.java').read_text()
        colors = (JAVA / 'TelegyouColors.java').read_text()
        source = """
class Rendering {
    long nextFrameNs;
    boolean framePending;
    int rate, calls, VISIBLE;
    int snowFps() { return rate; }
    boolean isOn() { return true; }
    boolean isShown() { return true; }
    int getWindowVisibility() { return VISIBLE; }
    void scheduleFrame() {}
    void invalidate() { calls++; }
"""
        source += snow[snow.index('private static int validFps'):snow.index('public static int snowFps')]
        start = snow.index('private void tick(')
        source += snow[start:snow.index('private void stopFrames()', start)]
        source += colors[colors.index('private static final class Linear'):colors.index('private static int on(')]
        source += """
    public static void main(String[] args) {
        assert validFps(-1) == 30;
        for (int hz : new int[]{60,90,120,144}) {
            for (int fps : new int[]{30,60,90,120,144}) {
                Rendering layer = new Rendering();
                layer.rate = validFps(fps);
                for (int i=0; i<hz; i++) layer.tick(1000000000L + i*1000000000L/hz);
                assert layer.calls == Math.min(hz, fps) : hz + "/" + fps + "/" + layer.calls;
            }
        }
        assert readable(0xff9b5cff,0xff9b5cff) == 0xff000000;
        assert readable(0xff111111,0xff121212) == 0xffffffff;
        assert readable(0xff123456,0xffffffff) == 0xff123456;
        assert readable(0x00ffffff,0xffffffff) == 0xff000000;
    }
}
"""
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'Rendering.java'
            path.write_text(source)
            subprocess.run(['java', '-ea', str(path)], check=True)

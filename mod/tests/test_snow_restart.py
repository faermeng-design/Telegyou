from pathlib import Path
import subprocess
import tempfile
import unittest

class SnowRestart(unittest.TestCase):
    def test_restart_clears_stale_frames_and_handles_nonfinite_settings(self):
        source=(Path(__file__).parents[1]/'java/TelegyouSnow.java').read_text()
        methods=source[source.index('    private void stopFrames()'):source.index('    @Override protected void onAttachedToWindow')]
        finite=source[source.index('    private static float finiteSetting'):source.index('    public static float snowSpeed')]
        harness='''class Run {
        static class android {static class view {static class Choreographer {
        static final Choreographer INSTANCE=new Choreographer();int cancelled;
        static Choreographer getInstance(){return INSTANCE;}void removeFrameCallback(Object f){cancelled++;}}}}
        Object frame=new Object();Runnable resumeSnow=()->{};
        boolean framePending=true,delayedFrame=true;long last=123,nextFrameNs=456,nextPowerCheck=999;
        int redraws,removed;void removeCallbacks(Runnable r){removed++;}void invalidate(){redraws++;}
        '''+methods+finite+'''
        public static void main(String[] args){
        Run layer=new Run();layer.stopFrames();
        assert !layer.framePending && !layer.delayedFrame && layer.nextFrameNs==0 && layer.last==0;
        layer.framePending=true;layer.delayedFrame=true;layer.restartFrames();
        assert !layer.framePending && !layer.delayedFrame && layer.nextPowerCheck==0 && layer.redraws==1;
        assert layer.removed==2 && android.view.Choreographer.INSTANCE.cancelled==2;
        layer.frame=null;layer.resumeSnow=null;layer.restartFrames();
        assert layer.redraws==2;
        assert finiteSetting(Float.NaN,.25f,2.5f,1f)==1f;
        assert finiteSetting(Float.POSITIVE_INFINITY,.5f,2.2f,1f)==1f;
        assert finiteSetting(Float.NEGATIVE_INFINITY,.5f,2.2f,1f)==1f;
        assert finiteSetting(-1,.25f,2.5f,1f)==.25f;
        assert finiteSetting(4,.5f,2.2f,1f)==2.2f;
        assert finiteSetting(1.5f,.5f,2.2f,1f)==1.5f;
        }}'''
        with tempfile.TemporaryDirectory() as d:
            file=Path(d)/'Run.java';file.write_text(harness)
            subprocess.run(['java','-ea',str(file)],check=True)

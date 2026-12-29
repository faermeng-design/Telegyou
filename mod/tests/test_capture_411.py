from pathlib import Path
import ast
import subprocess
import tempfile
import unittest

MOD=Path(__file__).parents[1]

class Capture411(unittest.TestCase):
    def test_actual_capture_dimensions_are_bounded_aligned_and_orientation_safe(self):
        source=(MOD/'java/TelegyouCaptureSize.java').read_text()
        source=source.replace('package org.telegram.messenger.voip;','').replace('public final class TelegyouCaptureSize','final class TelegyouCaptureSize')
        harness='''class Test {public static void main(String[] args){
        assert TelegyouCaptureSize.fit(0,100)==null;
        assert TelegyouCaptureSize.fit(100,-1)==null;
        for(int[] input:new int[][]{{1080,2400},{2400,1080},{720,1280},{400,600},{1,1},{Integer.MAX_VALUE,1}}){
            int[] s=TelegyouCaptureSize.fit(input[0],input[1]);
            assert s[0]>0 && s[1]>0 && s[0]%16==0 && s[1]%16==0 && s[0]<=1280 && s[1]<=1280;
            if(input[0]>32&&input[1]>32) assert Math.abs((double)s[0]/s[1]-(double)input[0]/input[1])<.1;
        }
        }}'''
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'Test.java';p.write_text(harness+source)
            subprocess.run(['java','-ea',str(p)],check=True)

    def test_private_projection_stop_is_idempotent_and_does_not_end_audio(self):
        script=(MOD/'119-capture-connect-411.sh').read_text().split("python3 - <<'PY'\n",1)[1].rsplit('\nPY',1)[0]
        module=ast.parse(script)
        insertion=None
        for call in ast.walk(module):
            if isinstance(call,ast.Call) and isinstance(call.func,ast.Name) and call.func.id=='patch' and isinstance(call.args[0],ast.Constant) and call.args[0].value=='messenger/voip/VoIPService':
                insertion=ast.literal_eval(call.args[2]);break
        self.assertIsNotNone(insertion)
        harness='''class Run {
        static class Instance {static int VIDEO_STATE_INACTIVE=0;}
        static class NativeInstance {static int destroyed;static void destroyVideoCapturer(long ptr){destroyed++;}}
        static class VideoCapturerDevice {static Object mediaProjectionPermissionResultData=new Object();}
        static class Engine {int clears;void clearVideoCapturer(){clears++;}}
        interface StateListener {void onMediaStateUpdated(int a,int v);}
        Object groupCall;boolean isPrivateScreencast=true,gotMediaProjection=true,audioActive=true;
        int CAPTURE_DEVICE_CAMERA=0,remoteAudioState=1,remoteVideoState=0,video=1,foregroundUpdates;
        Engine[] tgVoip={new Engine()};long[] captureDevice={123};
        java.util.ArrayList<StateListener> stateListeners=new java.util.ArrayList<>();
        void setVideoState(boolean screen,int value){assert screen;video=value;}
        void updateCurrentForegroundType(){foregroundUpdates++;}
        '''+insertion+'''
        }
        public static void main(String[] args){
            Run service=new Run();int[] updates={0};service.stateListeners.add((a,v)->updates[0]++);
            service.stopScreenCapture();
            assert service.audioActive && !service.isPrivateScreencast && !service.gotMediaProjection && service.video==0;
            assert NativeInstance.destroyed==1 && service.tgVoip[0].clears==1 && updates[0]==1;
            assert VideoCapturerDevice.mediaProjectionPermissionResultData==null;
            service.stopScreenCapture();assert NativeInstance.destroyed==1 && updates[0]==1;
        }}'''
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'Run.java';p.write_text(harness)
            subprocess.run(['java','-ea',str(p)],check=True)

    def test_denied_projection_restores_retry_without_applying_video(self):
        source=(MOD/'java/PrivateVideoPreviewDialogNew.java').read_text()
        method=source[source.index('    public void onScreenCaptureCancelled()'):source.index('    public void dismiss(',source.index('    public void onScreenCaptureCancelled()'))]
        harness='''class Run {
        boolean dismissed,requestingCapture=true;
        static class Label {boolean enabled;String text;void setEnabled(boolean value){enabled=value;}void setText(String value){text=value;}}
        Label positiveButton=new Label(),info=new Label();
        String tr(String text){return text;}
        '''+method+'''
        public static void main(String[] args){
            Run r=new Run();r.onScreenCaptureCancelled();assert !r.requestingCapture && r.positiveButton.enabled;
            String previous=r.info.text;r.dismissed=true;r.positiveButton.enabled=false;
            r.onScreenCaptureCancelled();assert !r.positiveButton.enabled && previous.equals(r.info.text);
        }}'''
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'Run.java';p.write_text(harness)
            subprocess.run(['java','-ea',str(p)],check=True)

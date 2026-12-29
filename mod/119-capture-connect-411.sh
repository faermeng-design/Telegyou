#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0,'mod')
from _ascii import install,to_ascii
root=Path('TMessagesProj/src/main/java/org/telegram')
install('TelegyouConnectPanel.java',str(root/'ui')+'/')
install('PrivateVideoPreviewDialogNew.java',str(root/'ui/Components/voip')+'/')
install('TelegyouCaptureSize.java',str(root/'messenger/voip')+'/')
def patch(file,old,new):
 p=root/(file+'.java');s=p.read_text();new=to_ascii(new)
 if new in s:return
 if s.count(old)!=1:raise ValueError((file,old[:90],s.count(old)))
 p.write_text(s.replace(old,new))
patch('ui/LaunchActivity','    @Override\n    protected void onActivityResult(int requestCode, int resultCode, Intent data) {', '''    public void refreshTelegyouCapturePolicy() {
        if (flagSecureReason != null) flagSecureReason.invalidate();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {''')
patch('ui/LaunchActivity','        super.onResume();','''        super.onResume();
        AndroidUtilities.runOnUIThread(() -> TelegyouConnectPanel.resume(this));''')
patch('ui/VoIPFragment','    public void onScreenCastStart() {','''    public void onScreenCastPermissionDenied() {
        if (previewDialog != null) previewDialog.onScreenCaptureCancelled();
    }

    public void onScreenCastStart() {''')
patch('ui/LaunchActivity','''        if (requestCode == SCREEN_CAPTURE_REQUEST_CODE) {
            if (resultCode == Activity.RESULT_OK) {
                VoIPService service = VoIPService.getSharedInstance();
                if (service != null) {
                    VideoCapturerDevice.mediaProjectionPermissionResultData = data;
                    service.createCaptureDevice(true);
                }
            }
''','''        if (requestCode == SCREEN_CAPTURE_REQUEST_CODE) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                VoIPService service = VoIPService.getSharedInstance();
                if (service != null) {
                    try {
                        VideoCapturerDevice.mediaProjectionPermissionResultData = data;
                        service.createCaptureDevice(true);
                    } catch (RuntimeException failure) {
                        FileLog.e(failure);
                        VideoCapturerDevice.mediaProjectionPermissionResultData = null;
                        if (VoIPFragment.getInstance() != null) VoIPFragment.getInstance().onScreenCastPermissionDenied();
                    }
                }
            } else {
                VideoCapturerDevice.mediaProjectionPermissionResultData = null;
                if (VoIPFragment.getInstance() != null) VoIPFragment.getInstance().onScreenCastPermissionDenied();
            }
''')
patch('ui/VoIPFragment','''                    service.createCaptureDevice(false);
                    if (!service.isFrontFaceCamera()) {
                        service.switchCamera();
                    }
                    windowView.setLockOnScreen(true);''','''                    // The preview creates a camera only after a camera source is selected.
                    windowView.setLockOnScreen(true);''')
patch('ui/VoIPFragment','new PrivateVideoPreviewDialogNew(fragmentView.getContext(), locVideoButton[0], locVideoButton[1])','new PrivateVideoPreviewDialogNew(fragmentView.getContext(), locVideoButton[0], locVideoButton[1], openSharePage)')
# Keep the mod's controls during a private screen share, with an honest local placeholder.
patch('ui/VoIPFragment','''                panelSignal, callKey);
    }

    private void showVideoPanel()''','''                panelSignal, callKey);
        videoPanel.screenSharing(s.isScreencast());
    }

    private void showVideoPanel()''')
patch('ui/VoIPFragment','''        boolean special = rating || callingUser == null || (state != null && state.isConference())
                || (service != null && service.isScreencast());''','''        boolean special = rating || callingUser == null || (state != null && state.isConference());''')
p=root/'messenger/voip/VideoCapturerDevice.java';s=p.read_text()
if 'telegyou:projection-region' not in s:
 s=s.replace('    private int currentWidth;\n    private int currentHeight;', '''    private volatile int currentWidth;
    private volatile int currentHeight;
    private volatile int projectionWidth, projectionHeight; // telegyou:projection-region''')
 old='        Point size = getScreenCaptureSize();\n        if (instance[1].currentWidth'
 assert s.count(old)==1
 s=s.replace(old,'''        Point size = instance[1].projectionWidth > 0 && instance[1].projectionHeight > 0
                ? new Point(instance[1].projectionWidth, instance[1].projectionHeight) : getScreenCaptureSize();
        if (instance[1].currentWidth''')
 old='''                    videoCapturer = new ScreenCapturer(mediaProjectionPermissionResultData, new MediaProjection.Callback() {
                        @Override
                        public void onStop() {
                            AndroidUtilities.runOnUIThread(() -> {
                                if (VoIPService.getSharedInstance() != null) {
                                    VoIPService.getSharedInstance().stopScreenCapture();
                                }
                            });
                        }
                    });'''
 new='''                    final java.lang.ref.WeakReference<VoIPService> captureOwner = new java.lang.ref.WeakReference<>(VoIPService.getSharedInstance());
                    videoCapturer = new ScreenCapturer(mediaProjectionPermissionResultData, new MediaProjection.Callback() {
                        @Override public void onCapturedContentResize(int width, int height) {
                            int[] size = TelegyouCaptureSize.fit(width, height);
                            if (size == null || instance[1] != VideoCapturerDevice.this || captureOwner.get() == null || captureOwner.get() != VoIPService.getSharedInstance()) return;
                            projectionWidth = size[0]; projectionHeight = size[1];
                            AndroidUtilities.runOnUIThread(VideoCapturerDevice::checkScreenCapturerSize);
                        }
                        @Override public void onStop() {
                            AndroidUtilities.runOnUIThread(() -> {
                                VoIPService owner = captureOwner.get();
                                if (instance[1] == VideoCapturerDevice.this && owner != null && owner == VoIPService.getSharedInstance()) owner.stopScreenCapture();
                            });
                        }
                    });'''
 assert s.count(old)==1;s=s.replace(old,new);p.write_text(s)
patch('messenger/voip/VoIPService','\tpublic void stopScreenCapture() {','''\tpublic void stopScreenCapture() {
        if (groupCall == null) {
            if (!isPrivateScreencast) return;
            isPrivateScreencast = false;
            setVideoState(true, Instance.VIDEO_STATE_INACTIVE);
            if (tgVoip[CAPTURE_DEVICE_CAMERA] != null) tgVoip[CAPTURE_DEVICE_CAMERA].clearVideoCapturer();
            if (captureDevice[CAPTURE_DEVICE_CAMERA] != 0) {
                NativeInstance.destroyVideoCapturer(captureDevice[CAPTURE_DEVICE_CAMERA]);
                captureDevice[CAPTURE_DEVICE_CAMERA] = 0;
            }
            gotMediaProjection = false;
            VideoCapturerDevice.mediaProjectionPermissionResultData = null;
            updateCurrentForegroundType();
            for (StateListener listener : new java.util.ArrayList<>(stateListeners)) listener.onMediaStateUpdated(remoteAudioState, remoteVideoState);
            return;
        }''')
PY

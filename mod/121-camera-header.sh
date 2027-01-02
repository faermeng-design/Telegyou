#!/bin/bash
if [ -f TMessagesProj/src/main/java/org/telegram/utils/roundvideo/RoundVideoShapes.java ]; then
    python3 - <<'PY'
import sys
sys.path.insert(0, 'mod')
from _ascii import install
from pathlib import Path
install('TelegyouZoom.java', 'TMessagesProj/src/main/java/org/telegram/ui/')
path = Path('TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java')
source = path.read_text()
if 'telegyouProjectionOwner' not in source:
    anchor = '    public void refreshTelegyouCapturePolicy() {'
    if source.count(anchor) != 1:
        raise ValueError('screen capture policy hook missing')
    source = source.replace(anchor, '    public static java.lang.ref.WeakReference<VoIPService> telegyouProjectionOwner;\n' + anchor, 1)
    anchor = '''        if (requestCode == SCREEN_CAPTURE_REQUEST_CODE) {
            if (resultCode == Activity.RESULT_OK && data != null) {'''
    if source.count(anchor) != 1:
        raise ValueError('screen capture result hook missing')
    source = source.replace(anchor, '''        if (requestCode == SCREEN_CAPTURE_REQUEST_CODE) {
            java.lang.ref.WeakReference<VoIPService> pending = telegyouProjectionOwner;
            telegyouProjectionOwner = null;
            if (pending != null && (pending.get() == null || pending.get() != VoIPService.getSharedInstance())) return;
            if (resultCode == Activity.RESULT_OK && data != null) {''', 1)
    path.write_text(source)
PY
    echo "round video: Telegram 13.5 shapes detected; legacy camera patch skipped"
    exit 0
fi
set -eu
python3 - <<'PY'
from pathlib import Path
import sys,shutil
sys.path.insert(0,'mod')
from _ascii import install,to_ascii
root=Path('TMessagesProj/src/main/java/org/telegram')
install('TelegyouZoom.java',str(root/'ui')+'/')
shutil.copytree('mod/assets/gallery',root.parents[2]/'assets/telegyou/gallery',dirs_exist_ok=True)
def edit(file,old,new):
 p=root/(file+'.java');s=p.read_text();new=to_ascii(new)
 if new in s:return
 if s.count(old)!=1:raise ValueError((file,old[:70],s.count(old)))
 p.write_text(s.replace(old,new))
bar='ui/ActionBar/ActionBar'
edit('ui/ActionBar/ActionBarMenu','''                        mlp.leftMargin = -dp(5);
                        mlp.rightMargin = -dp(5);''','''                        int margin=parentActionBar!=null && parentActionBar.telegyouHeader && !isActionMode ? 0 : -dp(5);
                        mlp.leftMargin = margin;
                        mlp.rightMargin = margin;''')
edit(bar,'        return super.dispatchTouchEvent(ev);','''        if(telegyouHeader)postInvalidateOnAnimation();
        return super.dispatchTouchEvent(ev);''')
edit('ui/ChatActivity','        TelegyouGarland.strip(actionBar, TelegyouGarland.EDGE_BOTTOM, 0, 4, 0.75f); // telegyou:newyear','        // Chat lights are anchored to the panel from the content overlay.')
edit('ui/ChatActivity','        fragmentView = contentView = new ChatActivityFragmentView(context, parentLayout);','''        fragmentView = contentView = new ChatActivityFragmentView(context, parentLayout);
        TelegyouGarland.belowHeader(contentView, actionBar);''')
edit(bar,'    public boolean doNotDrawCenterGlass;', '''    public boolean doNotDrawCenterGlass;
    boolean telegyouHeader;
    private final java.util.WeakHashMap<View,org.telegram.ui.Components.AnimatedFloat> headerPress=new java.util.WeakHashMap<>();
    private android.graphics.drawable.Drawable headerArtwork;
    private final android.graphics.Path artworkClip=new android.graphics.Path();
    private final android.graphics.RectF headerRect=new android.graphics.RectF();
    public void enableTelegyouHeader(){telegyouHeader=true;invalidate();}
    // Future quest rewards supply an already resolved local drawable.
    public void setTelegyouHeaderArtwork(android.graphics.drawable.Drawable artwork){
        headerArtwork=artwork;invalidate();
    }
    private void drawHeaderPart(Canvas c,float x,float y,float w,View button,boolean center){
        if(w<=0)return;
        float press=0;
        if(button!=null){
            org.telegram.ui.Components.AnimatedFloat value=headerPress.get(button);
            if(value==null){
                value=new org.telegram.ui.Components.AnimatedFloat(0f,this,0,180,org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT_QUINT);
                headerPress.put(button,value);
            }
            press=value.set(button.isPressed()?1f:0f);
        }
        int color=center?org.telegram.ui.TelegyouPalette.surface():androidx.core.graphics.ColorUtils.blendARGB(org.telegram.ui.TelegyouPalette.high(),org.telegram.ui.TelegyouPalette.track(),press);
        float radius=dp(16)-dp(6)*press;
        headerRect.set(x,y,x+w,y+dp(46));
        headerRect.inset(dp(1.4f)*press,dp(1.4f)*press);
        c.drawRoundRect(headerRect,radius,radius,Theme.fillingPaint(color));
        if(center && headerArtwork!=null){
            artworkClip.rewind();artworkClip.addRoundRect(headerRect,radius,radius,android.graphics.Path.Direction.CW);
            c.save();c.clipPath(artworkClip);
            int iw=Math.max(1,headerArtwork.getIntrinsicWidth()), ih=Math.max(1,headerArtwork.getIntrinsicHeight());
            float scale=Math.max(w/iw,headerRect.height()/ih);
            int dx=(int)(scale*iw/2),dy=(int)(scale*ih/2),cx=(int)headerRect.centerX(),cy=(int)headerRect.centerY();
            headerArtwork.setBounds(cx-dx,cy-dy,cx+dx,cy+dy);headerArtwork.draw(c);
            c.drawColor(Theme.multAlpha(color,.54f));c.restore();
        }
    }''')
edit('ui/ChatActivity','        avatarContainer.setGlassMode();','''        avatarContainer.setGlassMode();
        if (!inPreviewMode && !inBubbleMode) actionBar.enableTelegyouHeader();''')
edit(bar,'        if (menu != null && menu.getVisibility() != GONE) {\n            int menuWidth;', '''        if (menu != null && menu.getVisibility() != GONE) {
            if(telegyouHeader && !menu.searchFieldVisible()){
                for(int i=0;i<menu.getChildCount();i++){
                    View child=menu.getChildAt(i);
                    if(child instanceof ActionBarMenuItem && ((ActionBarMenuItem)child).iconView!=null && child.getLayoutParams().width>0)
                        child.getLayoutParams().width=dp(52);
                }
            }
            int menuWidth;''')
edit(bar,'        final int b = t + s + p * 2;', '''        final int b = t + s + p * 2;
        final boolean flat=telegyouHeader && searchFactor==0 && actionModeFactor==0 && !glassOnlyBack;
        if(flat){
            float edge=dp(8), y=t+p;
            if(hasBackButton)drawHeaderPart(canvas,backButtonImageView.getX()+(backButtonImageView.getWidth()-s)/2f,y,s,backButtonImageView,false);
            float end=getWidth()-edge;
            if(menu!=null && !doNotDrawGlassMenu && !isMenuPillInOverlay() && menuWidth>0){
                for(int i=menu.getChildCount()-1;i>=0;i--){
                    View item=menu.getChildAt(i);
                    if(item.getVisibility()!=VISIBLE || item.getWidth()<=0 || item.getAlpha()==0)continue;
                    float x=menu.getX()+item.getX()+(item.getWidth()-s)/2f;

                    drawHeaderPart(canvas,x,y,s,item,false);end=Math.min(end,x-p);
                }
            }
            float start=hasBackButton?edge+s+p:edge;
            if(drawGlassTitle&&!doNotDrawCenterGlass)drawHeaderPart(canvas,start,y,end-start,null,true);
        }''')
for drawable in ['glassDrawableBack','glassDrawableMenu']:
 edit(bar,'            '+drawable+'.draw(canvas);','            if(!flat) '+drawable+'.draw(canvas);')
p=root/(bar+'.java');s=p.read_text();assert s.count('                    glassDrawable.draw(canvas);')==2 or 'if(!flat) glassDrawable.draw' in s
p.write_text(s.replace('                    glassDrawable.draw(canvas);','                    if(!flat) glassDrawable.draw(canvas);'))
edit(bar,'if (item.getParent() == menu && glassDrawableMenu != null','if (!telegyouHeader && item.getParent() == menu && glassDrawableMenu != null')
avatar='ui/Components/ChatAvatarContainer'
edit(avatar,'        final int subtitleTop = viewTop + dp(glassMode ? 23.66f : 24);','''        final int subtitleTop = viewTop + dp(glassMode ? 23.66f : 24);
        if(glassMode && parentFragment!=null){
            int side=avatarImageView.getMeasuredWidth();
            avatarImageView.setRoundRadius(side/2);
            float scale=Math.min(1f,Math.max(0,Math.min(dp(36),actionBarHeight-dp(8)))/(float)Math.max(1,side));
            avatarImageView.setScaleX(scale);
            avatarImageView.setScaleY(scale);
        }''')
p=root/(avatar+'.java');s=p.read_text().replace('ChatObject.isForum(chat) ? dp(ChatObject.hasStories(chat) ? 11 : 16) : dp(21)', 'dp(24)').replace('chat.forum ? dp(ChatObject.hasStories(chat) ? 11 : 16) : dp(21)', 'dp(24)').replace('dp(17.5f)','dp(16f)').replace('dp(13.5f)','dp(12f)')
p.write_text(s)
launch='ui/LaunchActivity'
edit(launch,'    public void refreshTelegyouCapturePolicy() {','''    public static java.lang.ref.WeakReference<VoIPService> telegyouProjectionOwner;
    public void refreshTelegyouCapturePolicy() {''')
edit(launch,'''        if (requestCode == SCREEN_CAPTURE_REQUEST_CODE) {
            if (resultCode == Activity.RESULT_OK && data != null) {''','''        if (requestCode == SCREEN_CAPTURE_REQUEST_CODE) {
            java.lang.ref.WeakReference<VoIPService> pending = telegyouProjectionOwner;
            telegyouProjectionOwner=null;
            if(pending!=null && (pending.get()==null || pending.get()!=VoIPService.getSharedInstance()))return;
            if (resultCode == Activity.RESULT_OK && data != null) {''')
dev='messenger/voip/VideoCapturerDevice'
edit(dev,'''                        videoCapturer.startCapture(size.x, size.y, CAPTURE_FPS);
                        WebRtcAudioRecord audioRecord = WebRtcAudioRecord.Instance;
                        if (audioRecord != null) {
                            audioRecord.initDeviceAudioRecord(((ScreenCapturerAndroid) videoCapturer).getMediaProjection());
                        }''','''                        if (!(videoCapturer instanceof ScreenCapturerAndroid)) return;
                        ScreenCapturerAndroid screen=(ScreenCapturerAndroid)videoCapturer;
                        screen.startCapture(size.x, size.y, CAPTURE_FPS);
                        MediaProjection projection=screen.getMediaProjection();
                        WebRtcAudioRecord audioRecord = WebRtcAudioRecord.Instance;
                        if (audioRecord != null && projection!=null && instance[1]==this) {
                            try {audioRecord.initDeviceAudioRecord(projection);}
                            catch(RuntimeException failure){FileLog.e(failure);}
                        }''')
voip='ui/VoIPFragment'
edit(voip,'                    openSharePage = share;\n                    if (Build.VERSION.SDK_INT >= 23 && activity.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {','''                    openSharePage = share;
                    if (!share && Build.VERSION.SDK_INT >= 23 && activity.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {''')
edit(voip,'                    windowView.setLockOnScreen(true);\n                    int[] locVideoButton = new int[2];\n                    bottomVideoBtn.getLocationOnScreen(locVideoButton); // asdf','''                    if (activity==null || activity.isFinishing() || windowView==null || fragmentView==null || !fragmentView.isAttachedToWindow()) return;
                    try {
                    windowView.setLockOnScreen(true);
                    int[] locVideoButton = new int[2];''')
edit(voip,'                    fragmentView.addView(previewDialog);\n                    if (openSharePage) previewDialog.showScreenPage();\n                    openSharePage = false;', '''                    fragmentView.addView(previewDialog,new FrameLayout.LayoutParams(-1,-1));
                    } catch (RuntimeException failure) {
                        org.telegram.messenger.FileLog.e(failure);
                        PrivateVideoPreviewDialogNew failed=previewDialog;
                        previewDialog=null;
                        windowView.setLockOnScreen(false);
                        if(failed!=null && failed.getParent()==fragmentView)fragmentView.removeView(failed);
                        android.widget.Toast.makeText(activity,org.telegram.messenger.TelegyouLang.t("Предпросмотр недоступен"),0).show();
                    } finally {openSharePage=false;}''')
edit(dev,'        return ((ScreenCapturerAndroid) instance[1].videoCapturer).getMediaProjection();','''        VideoCapturerDevice activeScreen=instance[1];
        if(activeScreen==null || !(activeScreen.videoCapturer instanceof ScreenCapturerAndroid))return null;
        return ((ScreenCapturerAndroid) activeScreen.videoCapturer).getMediaProjection();''')
edit(dev,'                    device.videoCapturer.changeCaptureFormat(size.x, size.y, CAPTURE_FPS);','''                    if(instance[1]!=device || device.nativePtr==0)return;
                    try {device.videoCapturer.changeCaptureFormat(size.x, size.y, CAPTURE_FPS);}
                    catch(RuntimeException stopped){FileLog.e(stopped);}''')
round='utils/recorder/round/'
edit(round+'RoundVideoCameraController','    boolean setZoom(float progress) {','''    private Range<Integer> liveRange(int fps){
        if(characteristics==null || recordingSize==null || captureSession==null || repeatingBuilder==null)return null;
        try{
            StreamConfigurationMap map=characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if(map==null || !supportsFrameDuration(map,recordingSize,fps))return null;
            Range<Integer>[] ranges=characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
            if(ranges!=null)for(Range<Integer> range:ranges)
                if(range.getUpper()==fps && range.getLower()==fps)return range;
            if(ranges!=null)for(Range<Integer> range:ranges)if(range.getUpper()==fps)return range;
        }catch(RuntimeException ignored){}
        return null;
    }
    void liveRates(int fps,java.util.function.Consumer<int[]> callback){
        Handler h=cameraHandler;
        if(!active||h==null)return;
        h.post(()->{
            int[] values={0,30,60};
            for(int i=1;i<values.length;i++)if(liveRange(values[i])==null)values[i]=0;
            Range<Integer> next=(fps==30||fps==60)?liveRange(fps):null;
            if(fps!=0 && next!=null && active){
                Range<Integer> old=activeFpsRange;
                try{
                    repeatingBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,next);
                    submitRepeatingRequest();activeFpsRange=next;
                }catch(CameraAccessException|RuntimeException failed){
                    try{repeatingBuilder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,old);}catch(RuntimeException ignored){}
                }
            }
            values[0]=activeFpsRange==null?0:activeFpsRange.getUpper();
            new Handler(android.os.Looper.getMainLooper()).post(()->callback.accept(values));
        });
    }
    boolean setZoom(float progress) {''')
edit(round+'RoundVideoSession','    public boolean setZoom(float progress) {','''    public void liveRates(int fps,java.util.function.Consumer<int[]> callback){
        if(state==State.RECORDING&&!cameraSwitching)cameraController.liveRates(fps,callback);
    }
    public boolean setZoom(float progress) {''')
cam='ui/Components/InstantCameraView2'
edit(cam,'    private float zoomProgress;', '    private float zoomProgress;\n'+Path('mod/java/RoundDock.java.inc').read_text())
edit(cam,'        buttonsLayout.setOrientation(LinearLayout.HORIZONTAL);','''        buttonsLayout.setOrientation(LinearLayout.VERTICAL);
        buttonsLayout.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout tools=new LinearLayout(context);
        tools.setGravity(Gravity.CENTER);
        buttonsLayout.addView(tools,new LinearLayout.LayoutParams(-1,dp(48)));''')
edit(cam,'        buttonsLayout.setPadding(dp(6), dp(6), dp(6), dp(6));','        buttonsLayout.setPadding(0,0,0,0);')
edit(cam,'                56,\n                Gravity.LEFT | Gravity.BOTTOM,\n                1,','''                116,
                Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM,
                0,''')
for button in ['switchCameraButton','flashButton']:
 edit(cam,f'        buttonsLayout.addView({button}, LayoutHelper.createLinear(44, 44));',f'        dockAdd(tools,{button},48,48,5);')
edit(cam,'        textureView.setOnTouchListener(this::handleZoomTouch);','''        textureView.setOnTouchListener(this::handleZoomTouch);
        installDock(context,tools);''')
edit(cam,'        BlurredBackgroundDrawable drawable = factory.create(buttonsLayout, colorProvider);\n        drawable.setPadding(dp(6));\n        drawable.setRadius(dp(21));\n        buttonsLayout.setBackground(drawable);','        buttonsLayout.setBackground(null);')
edit(cam,'        dispatchAnimationState(open, fromPaused);','''        if(!open&&ratePopup!=null)ratePopup.dismiss();
        dispatchAnimationState(open, fromPaused);''')
edit(cam,'        setVisibility(VISIBLE);','''        setVisibility(VISIBLE);
        buttonsLayout.setAlpha(1f);
        timerTick=-1;updateClock(0);
        rateButton.setText("FPS");
        zoomButton.setText("1.0×");
        pausedLabel.setVisibility(GONE);
        cameraLabel.setVisibility(INVISIBLE);
        sendRound.setEnabled(false);sendRound.setAlpha(.45f);''')
edit(cam,'            stateInfo = info;', '''            stateInfo = info;
            boolean recording=info.getState()==RoundVideoSession.State.RECORDING;
            boolean paused=info.getState()==RoundVideoSession.State.PREVIEWING;
            pausedLabel.setVisibility(paused?VISIBLE:GONE);
            sendRound.setEnabled(recording||paused);sendRound.setAlpha(recording||paused?1f:.45f);
            if(!recording)updateClock(info.getRecordedDurationMs());
            if(recording&&previous!=info.getState())rateMenu(false,0);''')
edit(cam,'            capabilities = cameraCapabilities;', '''            capabilities = cameraCapabilities;
            cameraLabel.setText(cameraCapabilities.getActiveFacing()==RoundVideoSession.CameraFacing.FRONT?"Front":"Back");
            cameraLabel.setVisibility(VISIBLE);
            zoomButton.setText("1.0×");
            rateMenu(false,0);''')
edit(cam,'        lastVisibleDurationMs = duration;', '''        lastVisibleDurationMs = duration;
        updateClock(duration);''')
edit(cam,'        if (textureViewSize != newSize) {','''        newSize=Math.max(dp(48),Math.min(Math.min(dp(300),(int)(MeasureSpec.getSize(widthMeasureSpec)*.84f)-dp(28)),
                MeasureSpec.getSize(heightMeasureSpec)-getPaddingBottom()-dp(172)));
        if (textureViewSize != newSize) {''')
edit(cam,'        cameraContainer.setTranslationY(animationTranslationY + panTranslationY);','        cameraContainer.setTranslationY(animationTranslationY + panTranslationY - dp(62));')
edit(cam,'        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {\n            if (zoomResetAnimator', '''        tapDetector.onTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (zoomResetAnimator''')
edit(cam,'''            if (stateInfo.getState() == RoundVideoSession.State.PREVIEWING) {
                togglePreviewMuted();
            }''','            // Single tap toggles recording. Long press toggles playback sound.')
edit(cam,'        flashButton.setEnabled(cameraControls','''        if(zoomButton!=null){
            zoomButton.setEnabled(cameraControls);
            boolean lit=stateInfo!=null&&stateInfo.isFlashEnabled();
            if(flashTint!=lit){
                flashTint=lit;
                flashButton.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(16),lit?0xff382f4e:0xff24212e,0xff3b354a));
            }
        }
        flashButton.setEnabled(cameraControls''')
edit('ui/ChatActivity','        instantCameraView.setClipToPadding(false);','''        instantCameraView.setClipToPadding(false);
        if(instantCameraView instanceof org.telegram.ui.Components.InstantCameraView2){
            ((org.telegram.ui.Components.InstantCameraView2)instantCameraView).roundAction=send->{
                if(chatActivityEnterView!=null)chatActivityEnterView.roundDockAction(send,instantCameraView.isPaused());
            };
        }''')
edit('ui/Components/ChatActivityEnterView','    public void cancelRecordingAudioVideo() {','''    public void roundDockAction(boolean send,boolean paused){
        if(paused){
            if(videoToSendMessageObject==null)return;
            if(send)sendMessage();
            else if(recordDeleteImageView!=null)recordDeleteImageView.performClick();
            return;
        }
        if(!hasRecordVideo||!isInVideoMode()||delegate==null)return;
        if(!send){cancelRecordingAudioVideo();return;}
        if(!recordingAudioVideo)return;
        if(AlertsCreator.needsPaidMessageAlert(currentAccount,dialog_id)||isInScheduleMode()){
            delegate.toggleVideoRecordingPause();
            return;
        }
        delegate.needStartRecordVideo(1,true,0,0,voiceOnce?0x7FFFFFFF:0,effectId,0);
        sendButton.setEffect(effectId=0);
        recordingAudioVideo=false;
        messageTransitionIsRunning=false;
        AndroidUtilities.runOnUIThread(moveToSendStateRunnable=()->{
            moveToSendStateRunnable=null;
            updateRecordInterface(RECORD_STATE_SENDING,true);
        },200);
    }

    public void cancelRecordingAudioVideo() {''')
ring='ui/Components/RoundVideoProgressView'
edit(ring,'        canvas.drawOval(arcBounds, backgroundPaint);','''        float sweep=progress*360;
        float gap=progress>0?7:0;
        if(sweep+2*gap<360)canvas.drawArc(arcBounds,-90+sweep+gap,360-sweep-2*gap,false,backgroundPaint);''')
edit(ring,'        configureStroke(progressPaint, 1f);','''        configureStroke(progressPaint, 1f);
        backgroundPaint.setColor(0xff2d2938);
        progressPaint.setColor(0xffd0bcff);''')
p=root/(ring+'.java')
p.write_text(p.read_text().replace('AndroidUtilities.dp(3)','AndroidUtilities.dp(8)').replace('alpha * 0.20f','alpha * 1f'))
PY

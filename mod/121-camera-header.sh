#!/bin/bash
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
edit(bar,'    public boolean doNotDrawCenterGlass;', '''    public boolean doNotDrawCenterGlass;
    private boolean telegyouHeader;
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
        boolean pressed=button!=null && button.isPressed();
        int color=center?org.telegram.ui.TelegyouPalette.surface():pressed?org.telegram.ui.TelegyouPalette.track():org.telegram.ui.TelegyouPalette.high();
        float radius=dp(pressed?10:16);
        headerRect.set(x,y,x+w,y+dp(46));
        if(pressed)headerRect.inset(dp(1.4f),dp(1.4f));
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
edit(bar,'        final int b = t + s + p * 2;', '''        final int b = t + s + p * 2;
        final boolean flat=telegyouHeader && searchFactor==0 && actionModeFactor==0 && !glassOnlyBack;
        if(flat){
            float edge=dp(8), y=t+p;
            if(hasBackButton)drawHeaderPart(canvas,edge,y,s,backButtonImageView,false);
            float end=getWidth()-edge;
            if(menu!=null && !doNotDrawGlassMenu && !isMenuPillInOverlay() && menuWidth>0){
                for(int i=menu.getChildCount()-1;i>=0;i--){
                    View item=menu.getChildAt(i);
                    if(item.getVisibility()!=VISIBLE || item.getWidth()<=0 || item.getAlpha()==0)continue;
                    float x=menu.getX()+item.getX()+(item.getWidth()-s)/2f;
                    x=Math.min(x,end-s);
                    drawHeaderPart(canvas,x,y,s,item,false);end=x-p;
                }
            }
            float start=hasBackButton?edge+s+p:edge;
            if(drawGlassTitle&&!doNotDrawCenterGlass)drawHeaderPart(canvas,start,y,end-start,null,true);
        }''')
for drawable in ['glassDrawableBack','glassDrawableMenu']:
 edit(bar,'            '+drawable+'.draw(canvas);','            if(!flat) '+drawable+'.draw(canvas);')
p=root/(bar+'.java');s=p.read_text();assert s.count('                    glassDrawable.draw(canvas);')==2 or 'if(!flat) glassDrawable.draw' in s
p.write_text(s.replace('                    glassDrawable.draw(canvas);','                    if(!flat) glassDrawable.draw(canvas);'))
avatar='ui/Components/ChatAvatarContainer'
edit(avatar,'        final int subtitleTop = viewTop + dp(glassMode ? 23.66f : 24);','''        final int subtitleTop = viewTop + dp(glassMode ? 23.66f : 24);
        if(glassMode && parentFragment!=null)avatarImageView.setRoundRadius(dp(12));''')
p=root/(avatar+'.java');s=p.read_text().replace('dp(17.5f)','dp(16f)').replace('dp(13.5f)','dp(12f)')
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
            int[] values={0,30,60,90,120,144};
            for(int i=1;i<values.length;i++)if(liveRange(values[i])==null)values[i]=0;
            Range<Integer> next=liveRange(fps);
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
edit(cam,'    private float zoomProgress;', '''    private float zoomProgress;
    private org.telegram.ui.TelegyouZoom lens;
    private android.widget.TextView rateButton;
    private void rateMenu(boolean show,int fps){
        RoundVideoSession current=session;
        if(current==null)return;
        current.liveRates(fps,rates->{
            if(current!=session || !isAttachedToWindow() || rateButton.getVisibility()!=VISIBLE)return;
            rateButton.setText(rates[0]>0?rates[0]+" FPS":"FPS");
            if(!show)return;
            android.widget.PopupMenu popup=new android.widget.PopupMenu(getContext(),rateButton);
            int i=1;
            for(int choice:new int[]{30,60,90,120,144}){
                popup.getMenu().add(0,choice,i,choice+" FPS").setEnabled(rates[i++]!=0).setCheckable(true).setChecked(choice==rates[0]);
            }
            popup.setOnMenuItemClickListener(item->{rateMenu(false,item.getItemId());return true;});
            popup.show();
        });
    }''')
edit(cam,'        textureView.setOnTouchListener(this::handleZoomTouch);','''        textureView.setOnTouchListener(this::handleZoomTouch);
        lens=new org.telegram.ui.TelegyouZoom(context,f->{
            if(session==null||capabilities==null)return;
            float max=capabilities.getMaximumZoomRatio();
            zoomProgress=max<=1?0:clamp((f-1)/(max-1),0,1);
            session.setZoom(zoomProgress);
        });
        lens.range(1,1);lens.setVisibility(GONE);
        addView(lens,LayoutHelper.createFrame(-2,-2,Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM,0,0,0,64));
        rateButton=new android.widget.TextView(context);rateButton.setText("FPS");rateButton.setGravity(17);
        rateButton.setTypeface(AndroidUtilities.bold());rateButton.setTextSize(14);
        rateButton.setTextColor(org.telegram.ui.TelegyouPalette.onTonal());
        rateButton.setBackground(org.telegram.ui.ActionBar.Theme.createSimpleSelectorRoundRectDrawable(dp(22),org.telegram.ui.TelegyouPalette.tonal(),org.telegram.ui.TelegyouPalette.track()));
        rateButton.setOnClickListener(v->rateMenu(true,0));rateButton.setVisibility(GONE);
        addView(rateButton,LayoutHelper.createFrame(88,44,Gravity.RIGHT|Gravity.BOTTOM,0,0,10,6));''')
edit(cam,'            stateInfo = info;', '''            stateInfo = info;
            boolean recording=info.getState()==RoundVideoSession.State.RECORDING;
            rateButton.setVisibility(recording?VISIBLE:GONE);lens.setVisibility(recording?VISIBLE:GONE);
            if(recording&&previous!=info.getState()){lens.sync(1);rateMenu(false,0);}''')
edit(cam,'            capabilities = cameraCapabilities;', '''            capabilities = cameraCapabilities;
            lens.range(1,Math.min(5,cameraCapabilities.getMaximumZoomRatio()));lens.sync(1);
            rateMenu(false,0);''')
PY

package org.telegram.ui.Components.voip;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import org.telegram.ui.TelegyouZoom;
import android.widget.ScrollView;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.voip.VideoCapturerDevice;
import org.telegram.messenger.voip.VoIPService;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.LaunchActivity;
import org.telegram.messenger.TelegyouLang;
import org.telegram.ui.TelegyouPalette;
import org.webrtc.RendererCommon;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Native Material 3 capture preview. Uses the existing WebRTC camera and Android consent flow. */
public abstract class PrivateVideoPreviewDialogNew extends FrameLayout implements VoIPService.StateListener {
    private final LinearLayout content;
    private final FrameLayout stage;
    private VoIPTextureView camera;
    private final Grid grid;
    private final LinearLayout screenStub;
    private final TextView title,info,permission,positiveButton,gridToggle;
    private final TextView[] modes=new TextView[3];
    private final TelegyouZoom cameraOptions;
    private boolean dismissed,rendererReady,cameraCreated,cameraReady,requestingCapture,opened,gridEnabled;
    private int page=1,pendingCamera=-1,bottomPadding;
    private final VoIPService owner;

    public PrivateVideoPreviewDialogNew(Context context,float x,float y){this(context,x,y,false);}
    public PrivateVideoPreviewDialogNew(Context context,float x,float y,boolean screenFirst){
        super(context);owner=VoIPService.getSharedInstance();setClickable(true);setFocusableInTouchMode(true);setBackgroundColor(TelegyouPalette.background());
        content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(16),AndroidUtilities.statusBarHeight+dp(8),dp(16),dp(12));
        ScrollView scroll=new ScrollView(context);scroll.setFillViewport(true);scroll.addView(content,new ScrollView.LayoutParams(-1,-2));addView(scroll,new LayoutParams(-1,-1));
        content.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->post(this::fitPreview));
        LinearLayout header=new LinearLayout(context);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back=button("‹");back.setTextSize(30);back.setContentDescription(tr("Закрыть предпросмотр"));back.setOnClickListener(v->dismiss(false,false));header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView heading=text("Предпросмотр трансляции",18);heading.setTypeface(AndroidUtilities.bold());header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        heading.setSingleLine(true);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);heading.setTextSize(16);
        TextView ready=button("●  Готово");ready.setTextSize(12);ready.setTextColor(TelegyouPalette.onSage());ready.setBackground(round(TelegyouPalette.sage(),18));header.addView(ready,new LinearLayout.LayoutParams(-2,dp(36)));
        content.addView(header,new LinearLayout.LayoutParams(-1,dp(54)));
        title=text("Трансляция экрана",22);title.setTypeface(AndroidUtilities.bold());title.setGravity(17);title.setPadding(0,dp(18),0,dp(8));
        info=text("",14);info.setGravity(17);info.setMaxWidth(dp(280));info.setTextColor(TelegyouPalette.muted());
        permission=button("Разрешить захват Telegyou");permission.setOnClickListener(v->showCapturePolicy());
        stage=new FrameLayout(context);stage.setBackground(round(TelegyouPalette.high(),28));stage.setClipToOutline(true);stage.setClipChildren(true);
        LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,dp(240));vp.topMargin=dp(12);vp.bottomMargin=dp(12);content.addView(stage,vp);
        screenStub=new LinearLayout(context);screenStub.setOrientation(LinearLayout.VERTICAL);screenStub.setGravity(Gravity.CENTER);screenStub.setPadding(dp(24),dp(16),dp(24),dp(16));screenStub.setBackgroundColor(TelegyouPalette.high());
        FrameLayout hero=new FrameLayout(context);
        ImageView symbol=logo(context);symbol.setBackground(round(TelegyouPalette.tonal(),32));symbol.setPadding(dp(21),dp(21),dp(21),dp(21));
        hero.addView(symbol,new LayoutParams(dp(98),dp(98),17));
        TextView cast=button("▣");cast.setTextSize(20);cast.setPadding(0,0,0,0);cast.setBackground(round(TelegyouPalette.primary(),12));cast.setTextColor(TelegyouPalette.onPrimary());
        hero.addView(cast,new LayoutParams(dp(34),dp(34),Gravity.BOTTOM|Gravity.END));
        screenStub.addView(hero,new LinearLayout.LayoutParams(dp(110),dp(110)));
        screenStub.addView(title);screenStub.addView(info);screenStub.addView(permission);stage.addView(screenStub,new LayoutParams(-1,-1));
        grid=new Grid(context);grid.setVisibility(GONE);stage.addView(grid,new LayoutParams(-1,-1));
        gridToggle=button("Сетка");gridToggle.setBackground(round(0xaa19171e,18));gridToggle.setTextColor(0xffffffff);
        gridToggle.setOnClickListener(v->{gridEnabled=!gridEnabled;grid.setVisibility(gridEnabled?VISIBLE:GONE);gridToggle.setBackground(round(gridEnabled?TelegyouPalette.primary():0xaa19171e,18));gridToggle.setTextColor(gridEnabled?TelegyouPalette.onPrimary():0xffffffff);});
        LayoutParams gt=new LayoutParams(-2,dp(36),Gravity.TOP|Gravity.END);gt.setMargins(0,dp(12),dp(14),0);stage.addView(gridToggle,gt);
        cameraOptions=new TelegyouZoom(context,f->{if(camera!=null)camera.renderer.animate().scaleX(f).scaleY(f).setDuration(160).start();});
        LayoutParams zp=new LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);zp.bottomMargin=dp(16);stage.addView(cameraOptions,zp);
        LinearLayout segments=new LinearLayout(context);segments.setPadding(dp(4),dp(4),dp(4),dp(4));segments.setBackground(round(TelegyouPalette.surface(),26));
        String[] labels={"Экран","Фронтальная","Основная"};for(int i=0;i<3;i++){final int index=i;modes[i]=button(labels[i]);modes[i].setSingleLine(true);modes[i].setTextSize(12);modes[i].setOnClickListener(v->select(index,true));segments.addView(modes[i],new LinearLayout.LayoutParams(0,dp(48),1));}
        positiveButton=button("Включить трансляцию");positiveButton.setTypeface(AndroidUtilities.bold());positiveButton.setTextColor(TelegyouPalette.onPrimary());positiveButton.setBackground(round(TelegyouPalette.primary(),28));positiveButton.setOnClickListener(v->apply());LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(52));content.addView(positiveButton,pp);
        LinearLayout.LayoutParams dock=new LinearLayout.LayoutParams(-1,dp(52));dock.topMargin=dp(10);content.addView(segments,dock);
        select(screenFirst?0:1,false);
    }
    private void fitPreview(){
        if(stage==null||getHeight()<=0)return;
        int chrome=content.getPaddingTop()+content.getPaddingBottom();
        for(int i=0;i<content.getChildCount();i++){
            View child=content.getChildAt(i);if(child==stage||child.getVisibility()==GONE)continue;
            LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)child.getLayoutParams();chrome+=child.getMeasuredHeight()+p.topMargin+p.bottomMargin;
        }
        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)stage.getLayoutParams();
        int height=Math.max(dp(page==0?310:180),getHeight()-chrome-p.topMargin-p.bottomMargin);
        if(p.height!=height){p.height=height;stage.setLayoutParams(p);}
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);post(this::fitPreview);}
    private static String tr(String text){return TelegyouLang.t(text);}
    private TextView text(String value,int size){TextView t=new TextView(getContext());t.setText(tr(value));t.setTextSize(size);t.setTextColor(TelegyouPalette.ink());return t;}
    private TextView button(String value){TextView t=text(value,14);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));t.setPadding(dp(10),0,dp(10),0);t.setBackground(org.telegram.ui.ActionBar.Theme.createSimpleSelectorRoundRectDrawable(dp(24),android.graphics.Color.TRANSPARENT,TelegyouPalette.tonal()));return t;}
    private static GradientDrawable round(int color,int radius){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(radius));return b;}
    private ImageView logo(Context c){ImageView v=new ImageView(c);v.setImageResource(R.drawable.telegyou_notify);v.setColorFilter(TelegyouPalette.primary(),PorterDuff.Mode.SRC_IN);return v;}
    private Activity activity(){Context c=getContext();while(c instanceof android.content.ContextWrapper){if(c instanceof Activity)return(Activity)c;c=((android.content.ContextWrapper)c).getBaseContext();}return null;}
    private boolean captureBlocked(){return SharedConfig.passcodeHash.length()>0&&!SharedConfig.allowScreenCapture;}
    private void showCapturePolicy(){
        Activity a=activity();if(a==null||SharedConfig.appLocked||AndroidUtilities.needShowPasscode(false))return;
        new AlertDialog.Builder(a).setTitle(tr("Разрешить захват обычных экранов?"))
            .setMessage(tr("Это разрешит снимки и запись обычных экранов Telegyou. Секретные и защищённые экраны останутся скрыты. Изменить разрешение можно в настройках код-пароля."))
            .setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Разрешить"),(d,w)->{
                if(SharedConfig.appLocked||AndroidUtilities.needShowPasscode(false))return;
                SharedConfig.allowScreenCapture=true;SharedConfig.saveConfig();
                if(LaunchActivity.instance!=null)LaunchActivity.instance.refreshTelegyouCapturePolicy();
                select(page,false);
            }).show();
    }
    public void showScreenPage(){select(0,false);}
    private void select(int selected,boolean animate){
        if(dismissed||requestingCapture||owner==null||owner!=VoIPService.getSharedInstance())return;
        page=selected;
        for(int i=0;i<3;i++){modes[i].setSelected(i==page);modes[i].setTextColor(i==page?TelegyouPalette.onTonal():TelegyouPalette.muted());modes[i].setBackground(round(i==page?TelegyouPalette.tonal():android.graphics.Color.TRANSPARENT,22));}
        boolean screen=page==0;title.setText(tr(screen?"Трансляция экрана":"Предпросмотр камеры"));
        info.setText(tr(screen?(captureBlocked()?"Защита экрана включена. Содержимое Telegyou может быть скрыто при записи.":"Будет передаваться содержимое выбранного экрана или приложения, включая уведомления."):"Изображение камеры передаётся только после подтверждения."));
        permission.setVisibility(screen&&captureBlocked()?VISIBLE:GONE);screenStub.setVisibility(screen?VISIBLE:GONE);if(camera!=null)camera.setVisibility(screen?INVISIBLE:VISIBLE);cameraOptions.setVisibility(screen?GONE:VISIBLE);gridToggle.setVisibility(page==1?VISIBLE:GONE);grid.setVisibility(page==1&&gridEnabled?VISIBLE:GONE);
        if(camera!=null&&camera.blurRenderer!=null)camera.blurRenderer.setVisibility(page==2?VISIBLE:GONE);
        positiveButton.setText(tr(screen?"Включить трансляцию":"Включить камеру"));positiveButton.setEnabled(screen||cameraReady);
        if(!screen)post(this::prepareCamera);else pendingCamera=-1;
        if(animate){stage.animate().cancel();stage.setAlpha(.65f);stage.animate().alpha(1).setDuration(180).start();}
    }
    private void prepareCamera(){
        if(dismissed||page==0||!isAttachedToWindow())return;
        try { startCamera(); } catch(RuntimeException error) {
            org.telegram.messenger.FileLog.e(error);
            if(!dismissed){
                select(0,false);
                info.setText(tr("Камера недоступна"));
            }
        }
    }
    private void startCamera(){
        Activity a=activity();if(a==null||owner==null||owner!=VoIPService.getSharedInstance())return;
        if(Build.VERSION.SDK_INT>=23&&a.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            pendingCamera=page;positiveButton.setText(tr("Разрешить камеру"));positiveButton.setEnabled(true);return;
        }
        pendingCamera=-1;
        if(page!=0)positiveButton.setText(tr("Включить камеру"));
        if(camera==null){
            Context context=getContext();
        camera=new VoIPTextureView(context,false,false,true,false);camera.scaleType=VoIPTextureView.SCALE_TYPE_FIT;camera.renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT);camera.renderer.setRotateTextureWithScreen(true);camera.renderer.setUseCameraRotation(true);camera.clipToTexture=true;stage.addView(camera,0,new LayoutParams(-1,-1));
        }
        if(!rendererReady){
            camera.renderer.init(VideoCapturerDevice.getEglBase().getEglBaseContext(),new RendererCommon.RendererEvents(){
                public void onFirstFrameRendered(){AndroidUtilities.runOnUIThread(()->{if(!dismissed && page!=0 && owner.isFrontFaceCamera()==(page==1) && !owner.isSwitchingCamera()){cameraReady=true;positiveButton.setEnabled(true);}});}
                public void onFrameResolutionChanged(int w,int h,int rotation){}
            });rendererReady=true;
            if(camera!=null&&camera.blurRenderer!=null)camera.renderer.setBackgroundRenderer(camera.blurRenderer);
        }
        if(!cameraCreated){owner.createCaptureDevice(false);cameraCreated=true;}
        owner.setLocalSink(camera.renderer,false);
        boolean front=page==1;
        if(owner.isFrontFaceCamera()!=front&&!owner.isSwitchingCamera()){cameraReady=false;positiveButton.setEnabled(false);owner.switchCamera();}
        camera.renderer.setMirror(front);
    }
    private void apply(){
        if(dismissed||requestingCapture||owner==null||owner!=VoIPService.getSharedInstance())return;
        if(page!=0){
            Activity a=activity();if(a==null)return;
            if(Build.VERSION.SDK_INT>=23&&a.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){pendingCamera=page;a.requestPermissions(new String[]{Manifest.permission.CAMERA},102);return;}
            if(cameraReady)dismiss(false,true);return;
        }
        Activity a=activity();if(a==null)return;
        MediaProjectionManager manager=(MediaProjectionManager)a.getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if(manager==null)return;
        requestingCapture=true;positiveButton.setEnabled(false);positiveButton.setText(tr("Разрешите доступ к экрану"));
        try{LaunchActivity.telegyouProjectionOwner=new java.lang.ref.WeakReference<>(owner);a.startActivityForResult(manager.createScreenCaptureIntent(),LaunchActivity.SCREEN_CAPTURE_REQUEST_CODE);}
        catch(RuntimeException failure){onScreenCaptureCancelled();}
    }
    public void onScreenCaptureCancelled(){if(dismissed)return;requestingCapture=false;positiveButton.setEnabled(true);positiveButton.setText(tr("Включить трансляцию"));info.setText(tr("Трансляция не начата. Можно повторить разрешение или закрыть предпросмотр."));}
    public void dismiss(boolean screencast,boolean apply){
        if(dismissed)return;if(requestingCapture&&!apply)LaunchActivity.telegyouProjectionOwner=new java.lang.ref.WeakReference<>(null);dismissed=true;requestingCapture=false;beforeClosed();
        onDismiss(screencast,apply);
        animate().cancel();animate().alpha(0).translationY(dp(14)).setDuration(180).withEndAction(()->{ViewGroup p=(ViewGroup)getParent();if(p!=null)p.removeView(this);}).start();
    }
    public void setBottomPadding(int padding){bottomPadding=padding;content.setPadding(dp(16),AndroidUtilities.statusBarHeight+dp(8),dp(16),bottomPadding+dp(12));}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();if(owner!=null)owner.registerStateListener(this);if(!opened){opened=true;setAlpha(0);setTranslationY(dp(18));animate().alpha(1).translationY(0).setDuration(260).withEndAction(this::afterOpened).start();}}
    @Override protected void onDetachedFromWindow(){if(owner!=null)owner.unregisterStateListener(this);animate().cancel();if(rendererReady)camera.renderer.release();super.onDetachedFromWindow();}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&pendingCamera>0&&!dismissed)prepareCamera();}
    @Override public void onCameraFirstFrameAvailable(){if(!dismissed && page!=0 && owner!=null && owner.isFrontFaceCamera()==(page==1) && !owner.isSwitchingCamera()){cameraReady=true;positiveButton.setEnabled(true);}}
    @Override public void onCameraSwitch(boolean front){if(!dismissed&&camera!=null){camera.renderer.setMirror(front);if(page!=0){if(front==(page==1)){cameraReady=true;positiveButton.setEnabled(true);}else prepareCamera();}}}
    @Override public void onStateChanged(int state){if(state==VoIPService.STATE_ENDED||state==VoIPService.STATE_FAILED)dismiss(false,false);}
    public void update(){if(owner!=null&&camera!=null)camera.renderer.setMirror(owner.isFrontFaceCamera());}
    protected void onDismiss(boolean screencast,boolean apply){}
    protected int[] getFloatingViewLocation(){return new int[]{0,0,0};}
    protected boolean isHasVideoOnMainScreen(){return false;}
    protected void afterOpened(){}
    protected void beforeClosed(){}
    private static class Grid extends View{
        private final Paint lines=new Paint(Paint.ANTI_ALIAS_FLAG);
        Grid(Context c){super(c);setClickable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);lines.setColor(0x88FFFFFF);lines.setStrokeWidth(dp(1));}
        @Override protected void onDraw(Canvas c){for(int i=1;i<3;i++){float x=getWidth()*i/3f,y=getHeight()*i/3f;c.drawLine(x,0,x,getHeight(),lines);c.drawLine(0,y,getWidth(),y,lines);}}
    }
}

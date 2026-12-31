package org.telegram.ui;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.voip.Instance;
import org.telegram.messenger.voip.VoIPService;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Controls sit above Telegram's own WebRTC textures. No copying frames to bitmaps. */
final class TelegyouVideoView extends LinearLayout {
    // SVG paths from the supplied video-call design.
    static final String MINIMIZE = "M4 14 10 14 10 20M20 10 14 10 14 4M14 10L21 3M3 21L10 14";
    static final String ADDPEER = "M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2M4.5 7.0a4.0 4.0 0 1 1 8.0 0a4.0 4.0 0 1 1 -8.0 0ZM20 8L20 14M23 11L17 11";
    static final String FLIP = "M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2zM8.0 13.0a4.0 4.0 0 1 1 8.0 0a4.0 4.0 0 1 1 -8.0 0Z";
    static final String VIDEO = "M23 7 16 12 23 17 23 7ZM3 5h11q2 0 2 2v10q0 2 -2 2h-11q-2 0 -2 -2v-10q0 -2 2 -2Z";
    static final String MIC = "M12 1a3 3 0 0 0-3 3v8a3 3 0 0 0 6 0V4a3 3 0 0 0-3-3zM19 10v2a7 7 0 0 1-14 0v-2M12 19L12 23M8 23L16 23";
    static final String END = "M10.68 13.31a16 16 0 0 0 3.41 2.6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7 2 2 0 0 1 1.72 2v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91M23 1L1 23";
    interface Actions {
        void minimize();
        void key();
        void invite();
        void flip();
        void camera();
        void mute();
        void end();
    }
    private final boolean dark = Theme.isCurrentThemeDark();
    private final int bg = dark ? 0xff151218 : 0xfffcf9fe;
    private final int surface = dark ? 0xff1f1b25 : 0xfff2ecf6;
    private final int button = dark ? 0xff2c2536 : 0xffe7dfee;
    private final int ink = dark ? 0xffe8e1ee : 0xff3a3342;
    private final int primary = dark ? 0xffd4c1ef : 0xff6d5a88;
    private final int onPrimary = dark ? 0xff2b1f3d : Color.WHITE;
    private final int coral = dark ? 0xff362426 : 0xfff6e4e4;
    private final int onCoral = dark ? 0xffd9a7a7 : 0xff8c5353;
    private final FrameLayout stage;
    private final TextView badge, clock, key, placeholder, muted;
    private final ImageView invite;
    private final Control flip, camera, mic;
    private final boolean preview;
    private final long started = SystemClock.elapsedRealtime();
    private boolean local, remote, front=true, microphoneOff;
    private final RectF large = new RectF(), small = new RectF();
    private final Matrix inverse = new Matrix();
    private final Path crop = new Path();
    private final boolean compact;
    private final Bars bars;


    TelegyouVideoView(Context c, TLRPC.User user, Actions actions, boolean preview) {
        super(c);

        this.preview=preview;
        compact = getResources().getConfiguration().screenHeightDp < 510;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setClickable(true);
        String name=UserObject.getUserName(user);
        LinearLayout top = line(compact ? 40 : 48);
        top.addView(icon(MINIMIZE, "Свернуть", actions::minimize), new LayoutParams(dp(46),-1));
        key = text(preview ? "Предпросмотр" : "Ключ",15);
        key.setBackground(TelegyouUi.round(surface,22));
        key.setContentDescription("Проверить ключ шифрования");
        key.setOnClickListener(v -> actions.key());
        LayoutParams k = new LayoutParams(dp(132),dp(36));
        top.addView(new View(c),new LayoutParams(0,1,1));
        top.addView(key,k);
        top.addView(new View(c),new LayoutParams(0,1,1));
        invite = icon(ADDPEER,"Добавить участника",actions::invite);
        top.addView(invite,new LayoutParams(dp(46),-1));
        if (!compact) {
            TextView title=text(name,24);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            addView(title,new LayoutParams(-1,dp(34)));
        }
        LinearLayout meta = line(22);
        bars=new Bars(c);
        meta.addView(bars,new LayoutParams(dp(20),dp(14)));
        clock=text("00:00",13);
        meta.addView(clock);
        stage=new FrameLayout(c);
        LayoutParams stageLp=new LayoutParams(-1,0,1);
        stageLp.setMargins(0,dp(compact?4:12),0,dp(compact?6:14));
        addView(stage,stageLp);
        placeholder=text(name.isEmpty()?"?":name.substring(0,name.offsetByCodePoints(0,1)),34);
        placeholder.setTypeface(Typeface.DEFAULT_BOLD);
        placeholder.setBackground(TelegyouUi.round(surface,34));
        stage.addView(placeholder,new FrameLayout.LayoutParams(dp(88),dp(88),Gravity.CENTER));
        badge=text("",11);
        badge.setGravity(Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
        badge.setPadding(0,0,0,dp(8));
        badge.setTextColor(Color.WHITE);
        badge.setShadowLayer(5,0,1,Color.BLACK);
        badge.setContentDescription("Повернуть камеру");
        badge.setOnClickListener(v -> actions.flip());
        FrameLayout.LayoutParams pip=new FrameLayout.LayoutParams(dp(compact?62:92),dp(compact?84:126),Gravity.RIGHT|Gravity.TOP);
        pip.setMargins(0,dp(12),dp(12),0);
        stage.addView(badge,pip);
        muted=text("Микрофон собеседника отключён",12);
        muted.setPadding(dp(14),dp(7),dp(14),dp(7));
        muted.setBackground(TelegyouUi.round(surface,22));
        FrameLayout.LayoutParams note=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        note.bottomMargin=dp(14);
        stage.addView(muted,note);
        stage.addView(TelegyouSharePrivacy.button(c,false),new FrameLayout.LayoutParams(-2,dp(44),Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        LinearLayout dock=line(compact?72:100);
        dock.setPadding(dp(6),dp(compact?4:10),dp(6),dp(compact?4:10));
        dock.setBackground(TelegyouUi.round(surface,34));
        flip=new Control(FLIP,"Повернуть",actions::flip);
        camera=new Control(VIDEO,"Выкл. видео",actions::camera);
        mic=new Control(MIC,"Выкл. звук",actions::mute);
        Control end=new Control(END,"Завершить",actions::end);
        end.color(coral,onCoral,30);
        for (Control control : new Control[]{flip,camera,mic,end})
            dock.addView(control,new LayoutParams(0,-1,1));
        if (preview) {
            stage.setBackground(TelegyouUi.round(button,28));
            badge.setBackground(TelegyouUi.round(primary,20));
            update(true,false,true,false,false,true,4,null);
        }
    }

    private LinearLayout line(int height) {
        LinearLayout row=new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER);
        addView(row,new LayoutParams(-1,dp(height)));
        return row;
    }
    private TextView text(String value,int size) {
        TextView t=new TextView(getContext());
        t.setGravity(Gravity.CENTER);
        t.setTextColor(ink);
        t.setTextSize(size);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setText(value);
        return t;
    }
    private ImageView icon(String svg,String hint,Runnable click) {
        ImageView v=new ImageView(getContext());
        TelegyouCallView.Symbol glyph=new TelegyouCallView.Symbol(svg);
        glyph.color=ink;
        v.setImageDrawable(glyph);
        v.setContentDescription(hint);
        v.setBackground(TelegyouUi.round(surface,24));
        v.setOnClickListener(b -> click.run());
        TelegyouUi.press(v);
        return v;
    }
    private final class Control extends LinearLayout {
        final ImageView image;
        final TextView label;
        final GradientDrawable shape;
        float radius=30;
        Control(String svg,String title,Runnable action) {
            super(TelegyouVideoView.this.getContext());
            setGravity(Gravity.CENTER);
            setOrientation(VERTICAL);
            image=icon(svg,title,action);
            image.setClickable(false);
            image.setOnTouchListener(null);
            shape=TelegyouUi.round(button,30);
            image.setBackground(shape);
            addView(image,new LayoutParams(dp(compact?44:64),dp(compact?38:58)));
            label=text(title,10);
            label.setTextSize(10.5f);
            label.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            label.setPadding(0,dp(compact?3:6),0,0);
            addView(label,new LayoutParams(-1,-2));
            setOnClickListener(v -> action.run());
            TelegyouCallView.press(this,image);
        }
        void color(int background,int foreground,int next) {
            image.setSelected(next==19);
            shape.setColor(background);
            TelegyouCallView.Symbol glyph=(TelegyouCallView.Symbol)image.getDrawable();
            glyph.color=foreground;
            image.invalidate();
            if(radius!=next) {
                android.animation.ValueAnimator anim=android.animation.ValueAnimator.ofFloat(radius,next);
                anim.setDuration(240);
                anim.addUpdateListener(a -> {
                    radius=(float)a.getAnimatedValue();
                    shape.setCornerRadius(dp(radius));
                });
                anim.start();
            }
        }
    }

    void insets(WindowInsets w) {
        setPadding(dp(16)+(w==null?0:w.getSystemWindowInsetLeft()),dp(compact?4:14)+(w==null?0:w.getSystemWindowInsetTop()),
                dp(16)+(w==null?0:w.getSystemWindowInsetRight()),dp(compact?4:16)+(w==null?0:w.getSystemWindowInsetBottom()));
    }

    private boolean initialized;
    private boolean previousPeerMute, previousInvite;
    void signal(int count) {
        if (bars.level != count) { bars.level=count; bars.invalidate(); }
    }

    void update(boolean local,boolean remote,boolean front,boolean mutedHere,boolean peerMuted,
                boolean canInvite,int signal,String emojis) {
        signal(signal);
        if (emojis!=null && !TextUtils.equals(key.getText(), emojis)) key.setText(emojis);
        if (!preview && initialized && this.local==local && this.remote==remote &&
                this.front==front && microphoneOff==mutedHere && previousPeerMute==peerMuted &&
                previousInvite==canInvite) return;
        if (preview || this.front!=front) flip.image.animate().rotation(front?0:180).setDuration(280).start();
        initialized=true;
        previousPeerMute=peerMuted;
        previousInvite=canInvite;
        this.local=local;
        this.remote=remote;
        this.front=front;
        microphoneOff=mutedHere;
        badge.setVisibility(local && (remote || preview) ? VISIBLE : INVISIBLE);
        badge.setText(front?"Фронт":"Тыл");
        placeholder.setVisibility(!remote && (!local || preview) ? VISIBLE : INVISIBLE);
        muted.setVisibility(peerMuted ? VISIBLE : GONE);
        invite.setVisibility(canInvite ? VISIBLE : INVISIBLE);
        flip.setEnabled(local);
        flip.setAlpha(local?1f:.45f);
        camera.label.setText(local?"Выкл. видео":"Вкл. видео");
        camera.color(local?primary:button,local?onPrimary:ink,local?19:30);
        mic.label.setText(mutedHere?"Вкл. звук":"Выкл. звук");
        mic.color(mutedHere?coral:button,mutedHere?onCoral:ink,mutedHere?19:30);
        invalidate();
    }
    private final class Bars extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        int level;
        Bars(Context c){super(c);}
        @Override protected void onDraw(Canvas c) {
            for(int i=0;i<4;i++){
                paint.setColor(dark?0xff9ec4ab:0xff4a6b57);
                paint.setAlpha(i<level?255:62);
                c.drawRoundRect(dp(i*4),getHeight()-dp(3+3*i),dp(i*4+2.5f),getHeight(),dp(1),dp(1),paint);
            }
        }
    }
    private final Runnable timer=new Runnable(){
        public void run(){
            if (!isShown()) return;
            VoIPService s=preview?null:VoIPService.getSharedInstance();
            if (preview || s!=null) clock.setText(android.text.format.DateUtils.formatElapsedTime(
                    (preview?SystemClock.elapsedRealtime()-started:s.getCallDuration())/1000));
            postDelayed(this,1000);
        }
    };
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();removeCallbacks(timer);post(timer);}
    @Override protected void onDetachedFromWindow(){removeCallbacks(timer);super.onDetachedFromWindow();}
    @Override protected void onVisibilityChanged(View v,int visibility){
        super.onVisibilityChanged(v,visibility);
        if(timer!=null){removeCallbacks(timer);if(isShown())post(timer);}
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        super.onLayout(changed,l,t,r,b);
        large.set(stage.getLeft(),stage.getTop(),stage.getRight(),stage.getBottom());
        small.set(badge.getLeft(),badge.getTop(),badge.getRight(),badge.getBottom());
        small.offset(large.left,large.top);
    }

    // Parent draws the original texture into the matching slot, keeping its aspect ratio.
    private boolean screenSharing;
    private CharSequence cameraPlaceholder;
    void screenSharing(boolean value){
        if(value){
            if(!screenSharing)cameraPlaceholder=placeholder.getText();
            placeholder.setText("Трансляция экрана идёт");placeholder.setVisibility(remote?INVISIBLE:VISIBLE);badge.setText("Экран");flip.setEnabled(false);flip.setAlpha(.45f);
        }else if(screenSharing){
            if(cameraPlaceholder!=null)placeholder.setText(cameraPlaceholder);
            placeholder.setVisibility(!remote&&(!local||preview)?VISIBLE:INVISIBLE);
            badge.setText(front?"Фронт":"Тыл");flip.setEnabled(local);flip.setAlpha(local?1f:.45f);
        }
        screenSharing=value;
    }

    boolean place(Canvas c,View stream,boolean self){
        if(self && screenSharing)return false;
        if (self?!local:!remote) return false;
        boolean mini=self && remote;
        RectF target=mini?small:large;
        if(target.isEmpty() || stream.getWidth()==0 || stream.getHeight()==0 ||
                !stream.getMatrix().invert(inverse)) return false;
        float scale=Math.max(target.width()/stream.getWidth(),target.height()/stream.getHeight());
        float radius=dp(mini?20:28);
        crop.rewind();
        crop.addRoundRect(target,radius,radius,Path.Direction.CW);
        c.clipPath(crop);
        c.translate(target.centerX(),target.centerY());
        c.scale(scale,scale);
        c.translate(-stream.getWidth()*.5f,-stream.getHeight()*.5f);
        c.concat(inverse);
        c.translate(-stream.getLeft(),-stream.getTop());
        return true;
    }

    static void summary(android.app.Activity host, boolean video, long duration, Runnable close, Runnable recall) {
        if (host == null || host.isFinishing() || host.isDestroyed() ||
                ((android.app.KeyguardManager)host.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked()) return;
        boolean night = Theme.isCurrentThemeDark();
        android.app.Dialog dialog = new android.app.Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(20), dp(24), dp(20), dp(18));
        card.setBackground(TelegyouUi.round(night ? 0xff2c2536 : 0xfffcf9fe, 32));
        int ink = night ? 0xffe8e1ee : 0xff3a3342;
        TextView title = summaryText(host, video ? "Видеозвонок завершён" : "Звонок завершён", 21, ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title, new LayoutParams(-1,-2));
        TextView time = summaryText(host, "Длительность: " +
                android.text.format.DateUtils.formatElapsedTime(Math.max(0L, duration)/1000), 14, ink);
        time.setPadding(0,dp(8),0,dp(22));
        card.addView(time, new LayoutParams(-1,-2));
        LinearLayout buttons = new LinearLayout(host);
        card.addView(buttons, new LayoutParams(-1,-2));
        TextView cancel = summaryText(host, "Закрыть", 14, ink);
        cancel.setBackground(TelegyouUi.round(night ? 0xff40374c : 0xffe7dfee, 24));
        cancel.setOnClickListener(v -> dialog.cancel());
        if (close != null) dialog.setOnCancelListener(d -> close.run());
        TextView again = summaryText(host, "Перезвонить", 14, night ? 0xff2b1f3d : Color.WHITE);
        again.setBackground(TelegyouUi.round(night ? 0xffd4c1ef : 0xff6d5a88, 24));
        again.setOnClickListener(v -> {
            dialog.dismiss();
            recall.run();
        });
        TelegyouUi.press(cancel);
        TelegyouUi.press(again);
        buttons.addView(cancel, new LayoutParams(0,dp(48),1));
        buttons.addView(new View(host), new LayoutParams(dp(8),1));
        buttons.addView(again, new LayoutParams(0,dp(48),1.35f));
        dialog.setContentView(card);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.setLayout(Math.min(dp(376),host.getResources().getDisplayMetrics().widthPixels-dp(32)), -2);
        dialog.show();
    }

    private static TextView summaryText(Context c, String value, int size, int color) {
        TextView t = new TextView(c);
        t.setGravity(Gravity.CENTER);
        t.setText(value);
        t.setTextColor(color);
        t.setTextSize(size);
        return t;
    }

    static void preview(TelegyouDesignFragment host) {
        android.app.Activity activity=host.getParentActivity();
        if(activity==null || activity.isFinishing())return;
        android.app.Dialog dialog=new android.app.Dialog(activity,android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        TLRPC.TL_user demo=new TLRPC.TL_user();
        demo.first_name="Павлик";
        class Demo implements Actions {
            TelegyouVideoView view;
            public void minimize(){dialog.dismiss();}
            public void end(){
                summary(activity,true,SystemClock.elapsedRealtime()-view.started,dialog::dismiss,() -> {
                    dialog.dismiss();
                    TelegyouVideoView.preview(host);
                });
            }
            public void key(){hint();}
            public void invite(){hint();}
            void hint(){Toast.makeText(activity,"Предпросмотр без звонка",Toast.LENGTH_SHORT).show();}
            public void flip(){view.front=!view.front;refresh();}
            public void camera(){view.local=!view.local;refresh();}
            public void mute(){view.microphoneOff=!view.microphoneOff;refresh();}
            void refresh(){view.update(view.local,false,view.front,view.microphoneOff,false,true,4,null);}
        }
        Demo demoActions=new Demo();
        demoActions.view=new TelegyouVideoView(activity,demo,demoActions,true);
        demoActions.view.insets(null);
        demoActions.view.setBackgroundColor(demoActions.view.bg);
        dialog.setContentView(demoActions.view);
        host.showDialog(dialog);
    }

    int backgroundColor(){return bg;}
}

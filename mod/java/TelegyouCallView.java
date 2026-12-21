package org.telegram.ui;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import androidx.core.graphics.PathParser;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.voip.VoIPService;
import org.telegram.messenger.voip.VoIPServiceState;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Adaptive layout for private audio calls. VoIPFragment owns the call and permissions. */
final class TelegyouCallView extends LinearLayout {
    // Paths from Telegyou M3 Expressive Incoming Call and Active Call.
    static final String MESSAGE = "M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z";
    static final String MUTERING = "M13.73 21a2 2 0 0 1-3.46 0M18.63 13A17.89 17.89 0 0 1 18 8M6.26 6.26A5.86 5.86 0 0 0 6 8c0 7-3 9-3 9h14M18 8a6 6 0 0 0-9.33-5M1 1L23 23";
    static final String DECLINE = "M10.68 13.31a16 16 0 0 0 3.41 2.6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7 2 2 0 0 1 1.72 2v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91M23 1L1 23";
    static final String ACCEPT = "M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7A2 2 0 0 1 22 16.92z";
    static final String MINIMIZE = "M6 9 12 15 18 9";
    static final String MIC = "M12 1a3 3 0 0 0-3 3v8a3 3 0 0 0 6 0V4a3 3 0 0 0-3-3zM19 10v2a7 7 0 0 1-14 0v-2M12 19L12 23M8 23L16 23";
    static final String SPEAKER = "M11 5 6 9 2 9 2 15 6 15 11 19 11 5ZM15.54 8.46a5 5 0 0 1 0 7.07M19.07 4.93a10 10 0 0 1 0 14.14";
    static final String VIDEO = "M23 7 16 12 23 17 23 7ZM3 5h11q2 0 2 2v10q0 2 -2 2h-11q-2 0 -2 -2v-10q0 -2 2 -2Z";
    static final String SHARE = "M4 3h16q2 0 2 2v10q0 2 -2 2h-16q-2 0 -2 -2v-10q0 -2 2 -2ZM8 21L16 21M12 17L12 21";
    static final String ENDCALL = "M10.68 13.31a16 16 0 0 0 3.41 2.6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7 2 2 0 0 1 1.72 2v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91M23 1L1 23";
    interface Actions {
        default boolean preview() { return false; }
        void answer(boolean accept);
        void openChat();
        void camera(boolean share);
        void minimize();
        void key();
        void hangUp();
        void speaker();
    }

    private final boolean night = Theme.isCurrentThemeDark();
    private final int ink = night ? 0xffe8e1ee : 0xff3a3342;
    private final int surface = night ? 0xff2f283b : 0xfff2ecf6;
    private final int accent = night ? 0xffd4c1ef : 0xff6d5a88;
    private final int onAccent = night ? 0xff2b1f3d : Color.WHITE;
    private final int red = night ? 0xffdf747e : 0xffc85662;
    private final int green = night ? 0xff8cc9a7 : 0xff4f8a6b;
    private final Actions actions;
    final boolean incoming, retry;
    private final Orb orb;
    private final TextView status;
    private TextView timer, key, mic, speaker, video, share;
    private long lastVoice;
    private boolean talking;
    private boolean silent;
    void setVideoInvitation(boolean video) {
        if (retry) status.setText(LocaleController.getString(R.string.VoipBusy));
        else if (incoming) status.setText(video ? "Видеозвонок Telegyou" : "Аудиозвонок Telegyou");
    }

    private int phase = -1;
    private final boolean preview;
    private final long previewStart = SystemClock.uptimeMillis();

    void setPhase(int next) {
        if (incoming || next == phase) return;
        phase = next;
        talking = false;
        lastVoice = 0;
        boolean connected = phase == VoIPService.STATE_ESTABLISHED;
        key.setEnabled(connected && !preview);
        key.setAlpha(connected ? 1 : .45f);
        if (connected) {
            status.setText("●  Тишина");
        } else {
            int message;
            switch (phase) {
                case VoIPService.STATE_RINGING: message = R.string.VoipRinging; break;
                case VoIPService.STATE_WAITING: message = R.string.VoipWaiting; break;
                case VoIPService.STATE_REQUESTING: message = R.string.VoipRequesting; break;
                case VoIPService.STATE_EXCHANGING_KEYS: message = R.string.VoipExchangingKeys; break;
                default: message = R.string.VoipConnecting;
            }
            status.setText(LocaleController.getString(message));
            timer.setText("•••");
        }
        restart();
    }


    static boolean buttons(Context c) {
        return c.getSharedPreferences("telegyou_calls", 0).getBoolean("buttons", false);
    }

    TelegyouCallView(Context c, TLRPC.User user, boolean incoming, boolean locked, boolean retry, Actions actions) {
        super(c);
        this.actions = actions;
        preview = actions.preview();
        this.incoming = incoming;
        this.retry = retry;
        setClickable(true);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setBackgroundColor(night ? 0xff141118 : incoming ? 0xfffbf8fd : 0xfffaf7fc);
        boolean compact = getResources().getConfiguration().screenHeightDp < 640;
        boolean shortScreen = getResources().getConfiguration().screenHeightDp < 440;
        if (incoming) {
            TextView badge = label(preview ? "Предпросмотр · Входящий звонок" : "●  Входящий звонок…", 13, ink);
            badge.setBackground(TelegyouUi.round(surface, 26));
            badge.setPadding(dp(18),0,dp(18),0);
            addView(badge, new LayoutParams(-2, dp(44)));
        } else {
            LinearLayout top = row(50);
            top.addView(chip("", MINIMIZE, "Свернуть", actions::minimize), new LayoutParams(dp(50), -1));
            timer = label("00:00", 13, ink);
            timer.setTypeface(Typeface.DEFAULT_BOLD);
            timer.setBackground(TelegyouUi.round(surface, 26));
            top.addView(new View(c),weighted());
            top.addView(timer,new LayoutParams(dp(86),dp(36)));
            top.addView(new View(c),weighted());
            key = chip("Ключ", null, "Проверить ключ шифрования", actions::key);
            top.addView(key, new LayoutParams(dp(106), dp(36)));
        }
        LinearLayout center = new LinearLayout(c);
        center.setOrientation(VERTICAL);
        center.setGravity(Gravity.CENTER);
        addView(center, new LayoutParams(-1,0,1));
        orb = new Orb(c,user);
        int maxOrb = getResources().getConfiguration().screenHeightDp - (compact ? 345 : 420);
        int side = Math.min(incoming ? 224 : 220,Math.max(0,maxOrb));
        center.addView(orb, new LayoutParams(dp(side),dp(side)));
        TextView name = label(UserObject.getUserName(user), shortScreen ? 19 : compact ? 24 : incoming ? 28 : 27, ink);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setPadding(0,dp(compact ? 4 : 16),0,0);
        center.addView(name, new LayoutParams(-1,-2));
        String username = UserObject.getPublicUsername(user);
        if (incoming && !TextUtils.isEmpty(username) && !compact)
            center.addView(label("@" + username, 15, accent));
        status = label(incoming ? "Аудиозвонок Telegyou" : "●  Тишина", 14, accent);
        status.setPadding(0,dp(6),0,dp(shortScreen ? 2 : compact ? 14 : 32));
        center.addView(status);
        if (incoming) {
            LinearLayout quick = row(44);
            if (retry) quick.setVisibility(GONE);
            ((LayoutParams)quick.getLayoutParams()).width = Math.min(dp(284),getResources().getDisplayMetrics().widthPixels-dp(40));
            if (!locked) quick.addView(chip("Сообщение", MESSAGE, "Сообщение", actions::openChat),weighted());
            TextView mute = chip("Без звука", MUTERING, "Выключить звонок", null);
            mute.setOnClickListener(v -> {
                if (preview) {
                    silent = !silent;
                    mute.setText(silent ? "Звук выкл." : "Без звука");
                    mark(mute, silent);
                    return;
                }
                VoIPServiceState state = VoIPService.getSharedState();
                if (state == null || silent) return;
                state.stopRinging();
                silent = true;
                mute.setText("Звук выкл.");
                mark(mute, true);
            });
            quick.addView(mute,weighted());
            space(shortScreen ? 5 : 14);
            android.view.accessibility.AccessibilityManager am =
                    (android.view.accessibility.AccessibilityManager)c.getSystemService(Context.ACCESSIBILITY_SERVICE);
            boolean accessible = am != null && am.isTouchExplorationEnabled();
            boolean showButtons = retry || buttons(c) || accessible;
            LinearLayout replies = row(66);
            Slide slider = new Slide(c);
            addView(slider, new LayoutParams(-1,dp(76)));
            slider.setVisibility(showButtons ? GONE : VISIBLE);
            replies.setVisibility(showButtons ? VISIBLE : GONE);
            if (!retry && !accessible && !compact) {
                LinearLayout modes = new LinearLayout(c);
                modes.setBackground(TelegyouUi.round(surface,22));
                modes.setPadding(dp(4),dp(4),dp(4),dp(4));
                TextView slideMode=label("Слайдер",13,ink);
                TextView buttonMode=label("Кнопки",13,ink);
                modes.addView(slideMode,new LayoutParams(dp(86),dp(34)));
                modes.addView(buttonMode,new LayoutParams(dp(86),dp(34)));
                center.addView(modes);
                Runnable paintMode=()->{
                    boolean enabled=replies.getVisibility()==VISIBLE;
                    int fill=night?0xff433756:0xffebe1f7;
                    slideMode.setBackground(enabled?null:TelegyouUi.round(fill,18));
                    buttonMode.setBackground(enabled?TelegyouUi.round(fill,18):null);
                    buttonMode.setSelected(enabled);
                    slideMode.setSelected(!enabled);
                };
                paintMode.run();
                slideMode.setOnClickListener(v->{replies.setVisibility(GONE);slider.setVisibility(VISIBLE);paintMode.run();});
                buttonMode.setOnClickListener(v->{slider.setVisibility(GONE);replies.setVisibility(VISIBLE);paintMode.run();});
            }
            {

                TextView no = chip(retry ? "Закрыть" : "Отклонить", DECLINE, retry ? "Закрыть" : "Отклонить", () -> actions.answer(false));
                TextView yes = chip(retry ? "Повторить" : "Ответить", ACCEPT, retry ? "Повторить" : "Ответить", () -> actions.answer(true));
                tint(no,red,night ? 0xff2d0b10 : Color.WHITE);
                tint(yes,green,night ? 0xff122e20 : Color.WHITE);
                replies.addView(no,weighted());
                replies.addView(yes,weighted());
            }
        } else {
            LinearLayout dock = row(shortScreen ? 58 : 82);
            dock.setBackground(TelegyouUi.round(night ? 0xff1f1b26 : 0xfff2ecf6, 36));
            dock.setPadding(dp(6),dp(shortScreen ? 4:10),dp(6),dp(shortScreen ? 4:10));
            mic = chip("", MIC, "Микрофон", () -> {
                if (preview) { mark(mic, !mic.isSelected()); return; }
                VoIPService s = VoIPService.getSharedInstance();
                if (s != null) { s.setMicMute(!s.isMicMute(), false, true); refresh(); }
            });
            speaker = chip("", SPEAKER, "Динамик", () -> {
                if (preview) mark(speaker, !speaker.isSelected());
                else actions.speaker();
            });
            video = chip("", VIDEO, "Камера", () -> actions.camera(false));
            share = chip("", SHARE, "Экран", () -> actions.camera(true));
            for (TextView b : new TextView[]{mic,speaker,video,share}) {
                Symbol sym=(Symbol)b.getBackground();
                b.setBackground(null);
                sym.setBounds(0,0,dp(22),dp(22));
                b.setCompoundDrawables(null,sym,null,null);
                b.setCompoundDrawablePadding(dp(4));
                b.setText(b.getContentDescription());
                b.setTextSize(10.5f);
                mark(b,false);
                dock.addView(b,weighted());
            }
            space(shortScreen ? 5 : 14);
            TextView end = chip("Завершить звонок", ENDCALL, "Завершить звонок", actions::hangUp);
            tint(end,red,night ? 0xff2d0b10 : Color.WHITE);
            addView(end,new LayoutParams(-1,dp(shortScreen ? 48 : 60)));
        }
    }

    void insets(WindowInsets insets) {
        int side = Math.max(dp(16), (getResources().getDisplayMetrics().widthPixels-dp(480))/2);
        int gap = getResources().getConfiguration().screenHeightDp < 440 ? 4 : 16;
        setPadding(side,dp(gap)+(insets == null ? 0 : insets.getSystemWindowInsetTop()),
                side,dp(gap)+(insets == null ? 0 : insets.getSystemWindowInsetBottom()));
    }

    void setKey(String value) { if (key != null && value != null) key.setText(value); }

    void voice(float value) {
        if (incoming || phase!=VoIPService.STATE_ESTABLISHED || getVisibility()!=VISIBLE) return;
        if (value > .09f) {
            lastVoice = SystemClock.uptimeMillis();
            if (!talking) { talking = true; status.setText("●  Говорит"); }
        }
    }

    private void mark(TextView v, boolean on) {
        if (v.getTag()!=null && v.isSelected()==on) return;
        if (v.getTag()==null) v.setTag(Boolean.TRUE);
        v.setSelected(on);
        int neutral = night ? 0xff312a3d : 0xffe6dcee;
        int color = on ? (v==mic ? (night ? 0xff4a2227 : 0xfffbe6e9) :
                (night ? 0xffd8c6f2 : 0xff725f8e)) : neutral;
        int fg = on ? (v==mic ? (night ? 0xffffdadf : 0xff6e222b) : onAccent) : ink;
        if (v==mic) v.setText(on?"Вкл. звук":"Микрофон");
        if (v.getTag() instanceof android.animation.ValueAnimator)
            ((android.animation.ValueAnimator)v.getTag()).cancel();
        android.graphics.drawable.GradientDrawable shape=TelegyouUi.round(color,on?19:32);
        v.setBackground(shape);
        v.setTextColor(fg);
        for (Drawable drawable : v.getCompoundDrawables()) {
            if (drawable instanceof Symbol) ((Symbol)drawable).color=fg;
        }
        if (v.isLaidOut()) {
            android.animation.ValueAnimator transition=android.animation.ValueAnimator.ofFloat(on?32:19,on?19:32);
            transition.setDuration(260);
            transition.addUpdateListener(a -> shape.setCornerRadius(dp((float)a.getAnimatedValue())));
            v.setTag(transition);
            transition.start();
        }
    }

    void refresh() {
        if (incoming || preview) return;
        VoIPService s = VoIPService.getSharedInstance();
        if (s == null) return;
        mark(mic,s.isMicMute());
        mark(speaker,s.isSpeakerphoneOn());
        boolean available = phase == VoIPService.STATE_ESTABLISHED && s.isVideoAvailable();
        video.setEnabled(available);
        share.setEnabled(available);
        video.setAlpha(available ? 1f : .38f);
        share.setAlpha(available ? 1f : .38f);
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            if (!isShown() || incoming || phase != VoIPService.STATE_ESTABLISHED) return;
            VoIPService s = preview ? null : VoIPService.getSharedInstance();
            if (!preview && s == null) return;
            long seconds = (preview ? SystemClock.uptimeMillis() - previewStart : s.getCallDuration())/1000;
            timer.setText("●  " + android.text.format.DateUtils.formatElapsedTime(seconds));
            if (talking && SystemClock.uptimeMillis()-lastVoice>550) {
                talking=false;
                status.setText("●  Тишина");
            }
            postDelayed(this,1000);
        }
    };
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); restart(); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }
    @Override protected void onVisibilityChanged(View view,int visibility) {
        super.onVisibilityChanged(view,visibility);
        if (tick != null) restart();
    }
    private void restart() {
        removeCallbacks(tick);
        if (isShown()) { refresh(); if (!incoming) post(tick); if (orb!=null) orb.invalidate(); }
    }

    // Exercise the same layouts and swipe logic locally, without touching a live call.
    static void showPreview(TelegyouDesignFragment host) {
        android.app.Activity activity = host.getParentActivity();
        if (activity == null || activity.isFinishing()) return;
        android.app.Dialog dialog = new android.app.Dialog(activity,
                android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        TLRPC.TL_user demo = new TLRPC.TL_user();
        demo.first_name = "Алиса";
        demo.username = "alice_dev";
        Actions previewActions = new Actions() {
            public boolean preview() { return true; }
            public void answer(boolean accepted) {
                if (!accepted) { dialog.dismiss(); return; }
                TelegyouCallView connected = new TelegyouCallView(activity, demo, false, false, false, this);
                connectedAt = android.os.SystemClock.elapsedRealtime();
                connected.insets(null);
                connected.setPhase(VoIPService.STATE_ESTABLISHED);
                connected.setKey("Демо");
                dialog.setContentView(connected);
            }
            public void minimize() { dialog.dismiss(); }
            private long connectedAt;
            public void hangUp() {
                TelegyouVideoView.summary(activity,false,android.os.SystemClock.elapsedRealtime()-connectedAt,
                        dialog::dismiss,() -> answer(true));
            }
            public void key() {}
            public void speaker() {}
            public void openChat() { hint(); }
            public void camera(boolean share) { hint(); }
            private void hint() {
                Toast.makeText(activity, "Предпросмотр без звонка", Toast.LENGTH_SHORT).show();
            }
        };
        TelegyouCallView ringing = new TelegyouCallView(activity, demo, true, false, false, previewActions);
        ringing.insets(null);
        dialog.setContentView(ringing);
        host.showDialog(dialog);
    }

    private LinearLayout row(int height) {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER);
        addView(row,new LayoutParams(-1,dp(height)));
        return row;
    }
    private void space(int h) { addView(new View(getContext()),new LayoutParams(1,dp(h))); }
    private LayoutParams weighted() {
        LayoutParams p=new LayoutParams(0,-1,1);
        p.leftMargin=p.rightMargin=dp(4);
        return p;
    }
    private TextView label(String text,int size,int color) {
        TextView v=new TextView(getContext());
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine();
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }
    private TextView chip(String title,String svg,String hint,Runnable action) {
        TextView v=label(title,14,ink);
        v.setContentDescription(hint);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        if (svg!=null) {
            Symbol icon=new Symbol(svg);
            icon.color=ink;
            if (title.isEmpty()) v.setBackground(icon);
            else {
                icon.setBounds(0,0,dp(21),dp(21));
                v.setCompoundDrawables(icon,null,null,null);
                v.setCompoundDrawablePadding(dp(svg==ENDCALL ? 10 : incoming && (svg==ACCEPT || svg==DECLINE) ? 9 : 4));
                if (svg==ENDCALL || svg==DECLINE || svg==ACCEPT) v.setTextSize(15);
                int pad = svg==ENDCALL ? Math.max(dp(12), (Math.min(dp(480),getResources().getDisplayMetrics().widthPixels-dp(32))-dp(198))/2) : dp(9);
                v.setPadding(pad,0,pad,0);
            }
        }
        if (!(v.getBackground() instanceof Symbol)) v.setBackground(TelegyouUi.round(surface,36));
        if (action!=null) v.setOnClickListener(ignored -> action.run());
        press(v,v);
        return v;
    }
    static void press(View target, View face) {
        target.setOnTouchListener((v,e) -> {
            int event=e.getActionMasked();
            boolean down=event==MotionEvent.ACTION_DOWN;
            if (!down && event!=MotionEvent.ACTION_UP && event!=MotionEvent.ACTION_CANCEL) return false;
            float scale=down ? .94f : 1f;
            face.animate().scaleX(scale).scaleY(scale).setDuration(down ? 110 : 260)
                    .setInterpolator(down ? new android.view.animation.DecelerateInterpolator() :
                            new android.view.animation.OvershootInterpolator(1.5f)).start();
            if (face.getBackground() instanceof android.graphics.drawable.GradientDrawable) {
                android.graphics.drawable.GradientDrawable shape=(android.graphics.drawable.GradientDrawable)face.getBackground();
                float rest=face.isSelected() ? 19 : 34;
                android.animation.ValueAnimator a=android.animation.ValueAnimator.ofFloat(down ? rest : 16, down ? 16 : rest);
                a.setDuration(down ? 110 : 250);
                a.addUpdateListener(frame -> shape.setCornerRadius(dp((float)frame.getAnimatedValue())));
                a.start();
            }
            return false;
        });
    }

    private void tint(TextView v,int bg,int fg) {
        v.setTextColor(fg);
        if (v.getBackground() instanceof Symbol) {
            Symbol icon=(Symbol)v.getBackground();
            icon.bg=bg; icon.color=fg; icon.invalidateSelf();
        } else {
            v.setBackground(TelegyouUi.round(bg,36));
            Drawable d=v.getCompoundDrawables()[0];
            if (d instanceof Symbol) ((Symbol)d).color=fg;
        }
    }
    static final class Symbol extends Drawable {
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path;
        int bg, color=Color.WHITE;
        Symbol(String svg) { path=PathParser.createPathFromPathData(svg); }
        @Override public void draw(Canvas c) {
            Rect b=getBounds();
            int size=Math.min(dp(22),Math.min(b.width(),b.height()));
            c.save();
            c.translate(b.exactCenterX(), b.exactCenterY());
            if (bg!=0) {
                pen.setStyle(Paint.Style.FILL);
                pen.setColor(bg);
                c.drawCircle(0,0,Math.min(b.width(),b.height())*.5f,pen);
            }
            c.scale(size/24f,size/24f);
            c.translate(-12,-12);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(1.9f);
            pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setColor(color);
            c.drawPath(path,pen);
            c.restore();
        }
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public void setAlpha(int a){pen.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter f){pen.setColorFilter(f);}
    }

    private final class Slide extends View {
        private float offset, origin;
        private boolean tracking;
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Symbol icon=new Symbol(ACCEPT);
        Slide(Context c) {
            super(c);
            setBackground(TelegyouUi.round(surface,38));
            setContentDescription("Вправо — ответить, влево — отклонить");
            pen.setTextAlign(Paint.Align.CENTER);
            pen.setTextSize(dp(13));
            pen.setTypeface(Typeface.DEFAULT_BOLD);
        }
        private float range(){return Math.max(1,(getWidth()-getHeight())*.5f);}
        @Override public boolean onTouchEvent(MotionEvent e) {
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    origin=e.getX();
                    tracking=Math.abs(origin-getWidth()*.5f)<=getHeight()*.5f;
                    if (tracking) getParent().requestDisallowInterceptTouchEvent(true);
                    return tracking;
                case MotionEvent.ACTION_MOVE:
                    if (!tracking) return false;
                    offset=Math.max(-1f,Math.min(1f,(e.getX()-origin)/range()));
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (tracking && Math.abs(offset)>=.65f) actions.answer(offset>0);
                    // fall through to reset
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_CANCEL:
                    tracking=false;
                    offset=0;
                    invalidate();
            }
            return true;
        }
        @Override protected void onDraw(Canvas c) {
            float x=getWidth()*.5f,y=getHeight()*.5f,r=y-dp(6);
            float amount=Math.abs(offset);
            pen.setColor(offset<0?red:green);
            pen.setAlpha((int)(amount*55));
            c.drawRoundRect(offset<0?0:x-r,0,offset<0?x+r:getWidth(),getHeight(),y,y,pen);
            float wave=(float)Math.sin(SystemClock.uptimeMillis()*.003927);
            pen.setColor(red);
            pen.setAlpha((int)(220*(1-amount)));
            pen.setStrokeWidth(dp(2));
            pen.setStrokeCap(Paint.Cap.ROUND);
            for(int sign=-1;sign<=1;sign+=2) {
                pen.setColor(sign<0?red:green);
                pen.setAlpha((int)((175+65*wave)*(1-amount)));
                float tip=x+sign*(x-dp(22)+dp(3)*wave);
                c.drawLine(tip-sign*dp(4),y-dp(5),tip,y,pen);
                c.drawLine(tip-sign*dp(4),y+dp(5),tip,y,pen);
            }
            if (isShown() && !tracking) postInvalidateDelayed(48);
            float base=y-(pen.ascent()+pen.descent())/2;
            if (getWidth()>=dp(320)) {
                pen.setColor(red);
                pen.setAlpha((int)(255*(1-amount)));
                c.drawText("Отклонить",(x-r)/2+dp(12),base,pen);
                pen.setColor(green);
                pen.setAlpha((int)(255*(1-amount)));
                c.drawText("Ответить",x+(x+r)/2-dp(12),base,pen);
            }
            x+=offset*range();
            pen.setColor(androidx.core.graphics.ColorUtils.blendARGB(accent,offset<0?red:green,Math.abs(offset)));
            float corner=r*(1-.45f*amount);
            c.drawRoundRect(x-r,y-r,x+r,y+r,corner,corner,pen);
            icon.color=onAccent;
            icon.setBounds((int)(x-r),(int)(y-r),(int)(x+r),(int)(y+r));
            c.save();
            c.rotate(offset*35f,x,y);
            icon.draw(c);
            c.restore();
        }
    }

    // Sample the HTML polar shapes once. Interpolate radii without allocating per frame.
    private final class Orb extends BackupImageView {
        private static final int N=96;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path shape=new Path();
        final float[] cos=new float[N],sin=new float[N],x=new float[N],y=new float[N];
        final float[] start=new float[N], radius=new float[N];
        final float[][] presets=new float[6][N];
        final long epoch=SystemClock.uptimeMillis();
        long next=1800, morph;
        int target;
        boolean spoke;
        final String initial;
        LinearGradient gradient;
        Orb(Context c,TLRPC.User user) {
            super(c);
            String name=UserObject.getUserName(user);
            initial=name.isEmpty()?"?":name.substring(0,name.offsetByCodePoints(0,1));
            if (!preview) {
                AvatarDrawable avatar=new AvatarDrawable();
                avatar.setInfo(user);
                setForUserOrChat(user,avatar);
            }
            for(int i=0;i<N;i++) {
                double a=2*Math.PI*i/N;
                cos[i]=(float)Math.cos(a);
                sin[i]=(float)Math.sin(a);
                start[i]=radius[i]=presets[0][i]=1;
                presets[1][i]=(float)(.96*Math.pow(Math.pow(Math.abs(cos[i]),3.4)+Math.pow(Math.abs(sin[i]),3.4),-1/3.4));
                presets[2][i]=(float)(incoming?.94+.11*Math.cos(4*a):.93+.14*Math.cos(4*a));
                presets[3][i]=(float)(.97+(incoming?.065:.08)*Math.cos(6*a));
                presets[4][i]=(float)(.96+(incoming?.08:.1)*Math.sin(3*a+.4)+(incoming?.045:.06)*Math.cos(5*a-.8));
                presets[5][i]=(float)(.95+.13*Math.cos(2*(a-.65))+.03*Math.sin(3*a));
            }
        }
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
            super.onSizeChanged(w,h,oldw,oldh);
            gradient=new LinearGradient(0,0,w,h,night?0xff56436c:0xffefe6fa,night?0xff423853:0xfff2dce8,Shader.TileMode.CLAMP);
        }
        private void contour(Canvas c,float scale,float angle,int opacity) {
            c.save();
            c.rotate(angle);
            c.scale(scale,scale);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(accent);
            paint.setAlpha(opacity);
            c.drawPath(shape,paint);
            c.restore();
        }
        @Override protected void onDraw(Canvas c) {
            float mid=Math.min(getWidth(),getHeight())*.5f;
            if (mid<=0) return;
            long now=SystemClock.uptimeMillis()-epoch;
            boolean speaking=!incoming && talking;
            if (spoke!=speaking || (incoming || speaking) && now>=next) {
                System.arraycopy(radius,0,start,0,N);
                target=incoming?(target+1)%5:speaking?target%5+1:0;
                spoke=speaking;
                morph=now;
                next=now+(incoming?1900:1040);
            }
            float f=Math.min(1,(now-morph)/(incoming?950f:speaking?860f:1050f));
            f=1-(1-f)*(1-f)*(1-f);
            float pulse=incoming?.025f*(float)Math.pow(.5+.5*Math.sin(now*.0024),2):0;
            double phase=now*(incoming?.0022:speaking?.0042:.0014);
            // Use addition identities instead of trigonometry at each vertex.
            float a=(float)Math.sin(phase),b=(float)Math.cos(phase);
            float u=(float)Math.sin(.7*phase),v=(float)Math.cos(.7*phase);
            for (int i=0;i<N;i++) {
                radius[i]=start[i]+f*(presets[target][i]-start[i]);
                int j=2*i%N,k=3*i%N;
                float wave=(a*cos[j]+b*sin[j])*(speaking?.032f:.016f)+(v*cos[k]+u*sin[k])*(speaking?.02f:.01f);
                float r=mid*(incoming?.64f:.6f)*(radius[i]+wave+pulse);
                x[i]=cos[i]*r;
                y[i]=sin[i]*r;
            }
            shape.rewind();
            shape.moveTo((x[N-1]+x[0])/2,(y[N-1]+y[0])/2);
            for(int i=0;i<N;i++) {
                int j=(i+1)%N;
                shape.quadTo(x[i],y[i],(x[i]+x[j])/2,(y[i]+y[j])/2);
            }
            shape.close();
            float rotation=(float)Math.toDegrees(now*(incoming?.00018:speaking?.00055:.00016));
            c.save();
            c.translate(mid,mid);
            if(incoming) {
                paint.setStyle(Paint.Style.FILL);
                for(int i=0;i<3;i++) {
                    float t=(now/2600f+i/3f)%1;
                    paint.setColor(accent);
                    paint.setAlpha((int)(32*(1-t)));
                    c.drawCircle(0,0,mid*(.62f+.37f*t),paint);
                }
            } else {
                contour(c,speaking?1.55f:1.425f,rotation+16,speaking?47:17);
                contour(c,speaking?1.30f:1.225f,rotation-10,speaking?66:24);
            }
            c.rotate(rotation);
            c.save();
            c.clipPath(shape);
            c.rotate(-rotation);
            if (preview) {
                paint.setStyle(Paint.Style.FILL);
                paint.setAlpha(255);
                paint.setShader(gradient);
                c.drawRect(-mid,-mid,mid,mid,paint);
                paint.setShader(null);
                paint.setColor(ink);
                paint.setTextSize(mid*.44f);
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextAlign(Paint.Align.CENTER);
                c.drawText(initial,0,-(paint.ascent()+paint.descent())/2,paint);
            } else {
                c.scale(.8f,.8f);
                c.translate(-mid,-mid);
                super.onDraw(c);
            }
            c.restore();
            paint.setColor(0xddffffff);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            c.drawPath(shape,paint);
            c.restore();
            if(isShown() && (android.os.Build.VERSION.SDK_INT<26 || android.animation.ValueAnimator.areAnimatorsEnabled()))
                postInvalidateDelayed(incoming || speaking ? 32 : 64);
        }
    }
}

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
import org.telegram.messenger.voip.VoIPService;
import org.telegram.messenger.voip.VoIPServiceState;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Portrait layout for private audio calls. VoIPFragment owns the call and permissions. */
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
    final boolean incoming;
    private final Orb orb;
    private final TextView status;
    private TextView timer, key, mic, speaker, video, share;
    private long lastVoice;
    private boolean talking;
    private boolean silent;

    static boolean buttons(Context c) {
        return c.getSharedPreferences("telegyou_calls", 0).getBoolean("buttons", false);
    }

    TelegyouCallView(Context c, TLRPC.User user, boolean incoming, boolean locked, Actions actions) {
        super(c);
        this.actions = actions;
        this.incoming = incoming;
        setClickable(true);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setBackgroundColor(night ? 0xff141118 : incoming ? 0xfffbf8fd : 0xfffaf7fc);
        boolean compact = getResources().getConfiguration().screenHeightDp < 640;
        if (incoming) {
            TextView badge = label("●  Входящий звонок…", 15, accent);
            badge.setBackground(TelegyouUi.round(surface, 26));
            badge.setPadding(dp(18),0,dp(18),0);
            addView(badge, new LayoutParams(-2, dp(44)));
        } else {
            LinearLayout top = row(50);
            top.addView(chip("", MINIMIZE, "Свернуть", actions::minimize), new LayoutParams(dp(50), -1));
            timer = label("00:00", 16, ink);
            timer.setTypeface(Typeface.DEFAULT_BOLD);
            timer.setBackground(TelegyouUi.round(surface, 26));
            top.addView(timer, weighted());
            key = chip("Ключ", null, "Проверить ключ шифрования", actions::key);
            top.addView(key, new LayoutParams(dp(112), -1));
        }
        LinearLayout center = new LinearLayout(c);
        center.setOrientation(VERTICAL);
        center.setGravity(Gravity.CENTER);
        addView(center, new LayoutParams(-1,0,1));
        orb = new Orb(c,user);
        center.addView(orb, new LayoutParams(-1,0,1));
        TextView name = label(UserObject.getUserName(user), compact ? 26 : 32, ink);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        center.addView(name, new LayoutParams(-1,-2));
        String username = UserObject.getPublicUsername(user);
        if (incoming && !TextUtils.isEmpty(username) && !compact)
            center.addView(label("@" + username, 15, accent));
        status = label(incoming ? "Аудиозвонок Telegyou" : "Тишина", 15, accent);
        status.setPadding(0,dp(6),0,dp(compact ? 14 : 32));
        center.addView(status);
        if (incoming) {
            LinearLayout quick = row(48);
            if (!locked) quick.addView(chip("Сообщение", MESSAGE, "Сообщение", actions::openChat),weighted());
            TextView mute = chip("Без звука", MUTERING, "Выключить звонок", null);
            mute.setOnClickListener(v -> {
                VoIPServiceState state = VoIPService.getSharedState();
                if (state == null || silent) return;
                state.stopRinging();
                silent = true;
                mute.setText("Звук выкл.");
                mark(mute, true);
            });
            quick.addView(mute,weighted());
            space(14);
            android.view.accessibility.AccessibilityManager am =
                    (android.view.accessibility.AccessibilityManager)c.getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (buttons(c) || am != null && am.isTouchExplorationEnabled()) {
                LinearLayout replies = row(66);
                TextView no = chip("Отклонить", DECLINE, "Отклонить", () -> actions.answer(false));
                TextView yes = chip("Ответить", ACCEPT, "Ответить", () -> actions.answer(true));
                tint(no,red,night ? 0xff370b17 : Color.WHITE);
                tint(yes,green,night ? 0xff122e20 : Color.WHITE);
                replies.addView(no,weighted());
                replies.addView(yes,weighted());
            } else addView(new Slide(c), new LayoutParams(-1,dp(76)));
        } else {
            LinearLayout dock = row(72);
            dock.setBackground(TelegyouUi.round(surface, 36));
            dock.setPadding(dp(4),dp(6),dp(4),dp(6));
            mic = chip("", MIC, "Микрофон", () -> {
                VoIPService s = VoIPService.getSharedInstance();
                if (s != null) { s.setMicMute(!s.isMicMute(), false, true); refresh(); }
            });
            speaker = chip("", SPEAKER, "Динамик", actions::speaker);
            video = chip("", VIDEO, "Камера", () -> actions.camera(false));
            share = chip("", SHARE, "Экран", () -> actions.camera(true));
            for (TextView button : new TextView[]{mic,speaker,video,share}) dock.addView(button,weighted());
            space(14);
            TextView end = chip("Завершить", ENDCALL, "Завершить звонок", actions::hangUp);
            tint(end,red,night ? 0xff370b17 : Color.WHITE);
            addView(end,new LayoutParams(-1,dp(64)));
        }
    }

    void insets(WindowInsets insets) {
        setPadding(dp(16),dp(14)+(insets == null ? 0 : insets.getSystemWindowInsetTop()),
                dp(16),dp(22)+(insets == null ? 0 : insets.getSystemWindowInsetBottom()));
    }

    void setKey(String value) { if (key != null && value != null) key.setText(value); }

    void voice(float value) {
        if (incoming || getVisibility()!=VISIBLE) return;
        if (value > .09f) {
            lastVoice = SystemClock.uptimeMillis();
            if (!talking) { talking = true; status.setText("Говорит"); }
        }
    }

    private void mark(TextView v, boolean on) {
        if (v.getTag()!=null && v.isSelected()==on) return;
        v.setTag(Boolean.TRUE);
        v.setSelected(on);
        tint(v,on ? accent : surface, on ? onAccent : ink);
    }

    void refresh() {
        VoIPService s = VoIPService.getSharedInstance();
        if (incoming || s == null) return;
        mark(mic,s.isMicMute());
        mark(speaker,s.isSpeakerphoneOn());
        for (TextView v : new TextView[]{video, share}) {
            v.setEnabled(s.isVideoAvailable());
            v.setAlpha(v.isEnabled()?1f:.38f);
        }
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            if (!isShown() || incoming) return;
            VoIPService s = VoIPService.getSharedInstance();
            if (s == null) return;
            long seconds = s.getCallDuration()/1000;
            timer.setText("●  " + android.text.format.DateUtils.formatElapsedTime(seconds));
            if (talking && SystemClock.uptimeMillis()-lastVoice>550) {
                talking=false;
                status.setText("Тишина");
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
            if (title.isEmpty()) v.setBackground(icon);
            else {
                icon.setBounds(0,0,dp(21),dp(21));
                v.setCompoundDrawables(icon,null,null,null);
                v.setCompoundDrawablePadding(dp(3));
                v.setPadding(dp(12),0,dp(9),0);
            }
        }
        if (!(v.getBackground() instanceof Symbol)) v.setBackground(TelegyouUi.round(surface,36));
        if (action!=null) v.setOnClickListener(ignored -> action.run());
        TelegyouUi.press(v);
        return v;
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
    private final class Symbol extends Drawable {
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path;
        int bg, color=ink;
        Symbol(String svg) { path=PathParser.createPathFromPathData(svg); }
        @Override public void draw(Canvas c) {
            Rect b=getBounds();
            int size=Math.min(dp(26),Math.min(b.width(),b.height()));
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
            pen.setColor(ink);
            pen.setAlpha((int)(255*(1-Math.abs(offset))));
            float base=y-(pen.ascent()+pen.descent())/2;
            c.drawText("Отклонить",(x-r)/2,base,pen);
            c.drawText("Ответить",x+(x+r)/2,base,pen);
            x+=offset*range();
            pen.setColor(androidx.core.graphics.ColorUtils.blendARGB(accent,offset<0?red:green,Math.abs(offset)));
            c.drawCircle(x,y,r,pen);
            icon.color=onAccent;
            icon.setBounds((int)(x-r),(int)(y-r),(int)(x+r),(int)(y+r));
            icon.draw(c);
        }
    }

    private final class Orb extends BackupImageView {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path shape=new Path();
        Orb(Context c,TLRPC.User user) {
            super(c);
            AvatarDrawable avatar=new AvatarDrawable();
            avatar.setInfo(user);
            setForUserOrChat(user,avatar);
        }
        @Override protected void onMeasure(int w,int h) {
            int side=Math.min(dp(258),Math.min(MeasureSpec.getSize(w),MeasureSpec.getSize(h)));
            setMeasuredDimension(side,side);
        }
        @Override protected void onDraw(Canvas c) {
            float mid=getWidth()*.5f;
            if(mid<=0) return;
            float t=SystemClock.uptimeMillis()*.002f;
            float power=incoming ? .65f : talking ? 1f : .18f;
            paint.setColor(accent);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            for(int i=0;i<3;i++) {
                float f=(t*.28f+i/3f)%1f;
                paint.setAlpha((int)((1-f)*130*power));
                c.drawCircle(mid,mid,mid*(.71f+.28f*f),paint);
            }
            shape.rewind();
            for(int i=0;i<96;i++) {
                double a=i*Math.PI/48;
                float r=mid*(.68f+.042f*(float)Math.cos(8*a+t)+.026f*power*(float)Math.sin(5*a-t));
                float x=mid+r*(float)Math.cos(a),y=mid+r*(float)Math.sin(a);
                if(i==0)shape.moveTo(x,y);else shape.lineTo(x,y);
            }
            shape.close();
            c.save();
            c.clipPath(shape);
            c.scale(.77f,.77f,mid,mid);
            super.onDraw(c);
            c.restore();
            if(isShown() && (android.os.Build.VERSION.SDK_INT<26 || android.animation.ValueAnimator.areAnimatorsEnabled()))
                postInvalidateDelayed(incoming || talking ? 40 : 100);
        }
    }
}

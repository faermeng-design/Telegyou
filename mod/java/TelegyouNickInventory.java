package org.telegram.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import org.json.JSONException;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.UserObject;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

/** One private inventory read when the Nick tab opens. Only Save writes a style. */
final class TelegyouNickInventory extends LinearLayout {
    static final class Tab extends TextView {
        private final boolean first;
        private float fraction;
        private ValueAnimator motion;

        Tab(Context c, String title, boolean left) {
            super(c);
            first = left;
            setText(title);
            setTextSize(16);
            setTypeface(org.telegram.messenger.AndroidUtilities.bold());
            setGravity(Gravity.CENTER);
            setSelected(left);
            paintSelection(left ? 1f : 0f);
        }

        void activate(boolean active) {
            if (active == isSelected()) return;
            setSelected(active);
            if (motion != null) motion.cancel();
            motion = ValueAnimator.ofFloat(fraction,active ? 1f : 0f);
            motion.setDuration(220);
            motion.addUpdateListener(a -> paintSelection((float)a.getAnimatedValue()));
            motion.start();
        }

        private void paintSelection(float f) {
            fraction = f;
            setTextColor(TelegyouExpressive.segmentInk(f));
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            TelegyouExpressive.segment(canvas,0,0,getWidth(),getHeight(),first,!first,fraction);
            super.onDraw(canvas);
        }
    }

    private final TelegyouInventoryFragment host;
    private final String account;
    private final TextView status;
    private final float[] hsv = new float[3];
    private final TextView[] choices = new TextView[TelegyouNick.IDS.length];
    private String current="", draft="";
    private TelegyouNick.Sample sample;
    private ImageView badgeIcon;
    private TextView badgeText;
    private JSONObject badge;
    private boolean badgeKnown;
    private TextView save, plain;
    private EditText hex;
    private Picker picker;
    private SeekBar hue;
    private boolean busy, disposed;
    private long fetched;

    TelegyouNickInventory(Context c, TelegyouInventoryFragment owner) {
        super(c);
        host = owner;
        account = TelegyouAccountSession.accountId(owner.getCurrentAccount());
        setOrientation(VERTICAL);
        status = label(this,"",14);
    }

    void dispose() { disposed=true; }

    void refresh() {
        if (busy || disposed || !account.equals(TelegyouAccountSession.currentAccountId())) return;
        if (sample!=null && (!draft.equals(current) || android.os.SystemClock.elapsedRealtime()-fetched<45000)) return;
        request(false);
    }

    private void request(boolean apply) {
        if (disposed || busy || !account.equals(TelegyouAccountSession.currentAccountId())) return;
        JSONObject body=new JSONObject();
        try {
            body.put("op",apply ? "equip" : "inventory");
            if (apply && !draft.isEmpty()) body.put("style_id",draft);
        } catch (JSONException e) { throw new IllegalStateException(e); }
        busy=true;
        status.setOnClickListener(null);
        status.setText(apply ? "Сохраняю…" : "Загружаю дизайны…");
        if (save!=null) save.setEnabled(false);
        TelegyouTestQuest.appearance(body,(result,error) -> {
            busy=false;
            boolean ok=result!=null && account.equals(result.optString("uid"));
            if (ok && apply) {
                TelegyouNick.saved(account,result.optJSONObject("active"));
                TelegyouEdgeClient.invalidateAndRefreshBadges();
            }
            if (disposed) return;
            if (!ok) {
                status.setText("Не удалось выполнить запрос. Нажмите, чтобы повторить.");
                status.setOnClickListener(v -> request(apply));
                if (save!=null) save.setEnabled(true);
                return;
            }
            fetched=android.os.SystemClock.elapsedRealtime();
            JSONObject active=result.optJSONObject("active");
            current=active==null ? "" : active.optString("s","");
            if (!apply) render(result.optJSONObject("designs"));
            select(current);
        });
    }

    private TextView label(LinearLayout parent,String title,int size) {
        TextView t=TelegyouUi.textRaw(getContext(),title,size,TelegyouPalette.ink(),size>=16);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(12),dp(8),dp(12),dp(8));
        parent.addView(t,new LayoutParams(-1,-2));
        return t;
    }

    private TextView option(LinearLayout parent,String text) {
        TextView t=label(parent,text,16);
        t.setMinHeight(dp(48));
        t.setBackground(TelegyouPalette.card(true,true,false));
        ((LayoutParams)t.getLayoutParams()).topMargin=dp(4);
        return t;
    }

    private TextView design(LinearLayout parent, int index, boolean owned) {
        TextView t=new TelegyouNick.Sample(getContext(),index,owned);
        t.setAlpha(owned ? 1f : .68f);
        t.setText(TelegyouNick.label(index));
        t.setTextSize(17);
        t.setTypeface(org.telegram.messenger.AndroidUtilities.bold());
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(48));
        t.setPadding(dp(14),dp(8),dp(14),dp(8));
        t.setBackground(TelegyouPalette.card(true,true,false));
        LayoutParams params=new LayoutParams(-1,-2);
        params.topMargin=dp(6);
        parent.addView(t,params);
        return t;
    }

    void setBadge(JSONObject active) {
        badgeKnown=true;
        badge=active;
        if (badgeIcon==null) return;
        badgeIcon.setVisibility(GONE);
        badgeText.setVisibility(GONE);
        if (badge==null) return;
        String key=badge.optString("name"), url=badge.optString("icon_url");
        if (url.startsWith("https://") || TelegyouBadgeImage.bundled(key)!=0) {
            badgeIcon.setVisibility(VISIBLE);
            badgeIcon.setContentDescription(badge.optString("display_name",key));
            TelegyouBadgeImage.load(getContext(),key,url,badgeIcon,dp(128));
        } else {
            badgeText.setText(badge.optString("icon_emoji",org.telegram.messenger.BadgeManager.iconOf(key)));
            badgeText.setVisibility(VISIBLE);
        }
    }

    private void render(JSONObject designs) {
        removeViews(1,getChildCount()-1);
        java.util.Arrays.fill(choices,null);
        Context c=getContext();
        LinearLayout preview=new LinearLayout(c);
        preview.setGravity(Gravity.CENTER);
        preview.setPadding(dp(12),0,dp(12),0);
        preview.setBackground(Theme.createRoundRectDrawable(dp(24),TelegyouPalette.high()));
        addView(preview,new LayoutParams(-1,dp(58)));
        badgeIcon=new ImageView(c);
        badgeText=TelegyouUi.textRaw(c,"",18,TelegyouPalette.ink(),false);
        sample=new TelegyouNick.Sample(c,-1,false);
        sample.setText(UserObject.getUserName(host.getUserConfig().getCurrentUser()));
        sample.setTextSize(23);
        sample.setGravity(Gravity.CENTER);
        sample.setPadding(dp(6),0,dp(6),0);
        preview.addView(sample,new LayoutParams(-2,-1));
        preview.addView(badgeIcon,new LayoutParams(dp(28),dp(28)));
        preview.addView(badgeText,new LayoutParams(-2,-2));
        if (!badgeKnown) {
            String key=org.telegram.messenger.BadgeManager.badgeOf(host.getUserConfig().getClientUserId());
            if (key!=null) {
                try {
                    badge=new JSONObject().put("name",key).put("icon_url",
                            TelegyouBadgeModelConfig.resolveStaticIconUrl(key,-1L,null));
                } catch (JSONException ignored) {}
            }
        }
        setBadge(badge);
        preview.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            int limit=Math.max(1,r-l-dp(24)-(badge==null ? 0 : dp(36)));
            if (sample.getMaxWidth()!=limit) sample.setMaxWidth(limit);
        });
        ScrollView scroll=new ScrollView(c);
        addView(scroll,new LayoutParams(-1,0,1));
        LinearLayout list=new LinearLayout(c);
        list.setOrientation(VERTICAL);
        list.setPadding(0,dp(6),0,dp(12));
        scroll.addView(list,new ScrollView.LayoutParams(-1,-2));
        plain=option(list,"Цвет темы");
        plain.setOnClickListener(v -> select(""));
        label(list,"Свой цвет",20);
        int rgb=current.startsWith("#") ? Color.parseColor(current) : TelegyouPalette.primary();
        Color.colorToHSV(rgb,hsv);
        picker=new Picker(c);
        list.addView(picker,new LayoutParams(-1,dp(136)));
        hue=new SeekBar(c);
        hue.setMax(359);
        hue.setProgress(Math.round(hsv[0]));
        hue.setContentDescription("Оттенок");
        android.graphics.drawable.GradientDrawable spectrum=new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.RED,Color.YELLOW,Color.GREEN,Color.CYAN,Color.BLUE,Color.MAGENTA,Color.RED});
        spectrum.setCornerRadius(dp(16));
        hue.setProgressDrawable(spectrum);
        hue.setProgressTintList(null);
        list.addView(hue,new LayoutParams(-1,dp(48)));
        hue.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar v) {}
            public void onStopTrackingTouch(SeekBar v) {}
            public void onProgressChanged(SeekBar v,int value,boolean user) {
                if (user && !busy) { hsv[0]=value; colorChanged(); }
            }
        });
        LinearLayout input=new LinearLayout(c);
        list.addView(input,new LayoutParams(-1,-2));
        hex=new EditText(c);
        hex.setSingleLine();
        hex.setHint("#RRGGBB");
        hex.setContentDescription("Цвет ника в формате HEX");
        hex.setTextColor(TelegyouPalette.ink());
        hex.setHintTextColor(TelegyouPalette.muted());
        hex.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        hex.setText(format(rgb));
        hex.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.addView(hex,new LayoutParams(0,dp(52),1));
        TextView use=option(input,"Выбрать цвет");
        use.setLayoutParams(new LayoutParams(-2,dp(48)));
        use.setOnClickListener(v -> useHex());
        hex.setOnEditorActionListener((v,id,event) -> { useHex(); return true; });
        label(list,"Мои дизайны",20);
        int unlocked=0;
        for (int pass=0;pass<2;pass++) {
            if (pass==1) {
                if (unlocked==0) label(list,"Завершите квест, и дизайн появится здесь.",14);
                if (unlocked<TelegyouNick.IDS.length) label(list,"Открыть за квесты",20);
            }
            for (int i=0;i<TelegyouNick.IDS.length;i++) {
                String id=TelegyouNick.IDS[i];
                JSONObject q=designs==null ? null : designs.optJSONObject(id);
                if (q==null || q.optBoolean("owned")!=(pass==0)) continue;
                if (pass==0) {
                    unlocked++;
                    TextView choice=design(list,i,true);
                    choices[i]=choice;
                    choice.setOnClickListener(v -> select(id));
                } else {
                    choices[i]=null;
                    TextView card=design(list,i,false);
                    card.setOnClickListener(v -> host.presentFragment(new TelegyouQuestsFragment()));
                    label(list,q.optString("title")+"  ·  "+q.optInt("progress")+" / "+q.optInt("target")
                            +"\n"+q.optString("description"),14);
                }
            }
        }
        TextView effects=option(list,effectsTitle());
        effects.setOnClickListener(v -> {
            TelegyouNick.enable(!TelegyouNick.enabled());
            effects.setText(effectsTitle());
        });
        option(list,"Обновить награды").setOnClickListener(v -> {
            if (!draft.equals(current)) status.setText("Сначала сохраните выбор или верните текущий дизайн");
            else request(false);
        });
        save=option(this,"Сохранить");
        save.setGravity(Gravity.CENTER);
        save.setTextColor(TelegyouPalette.onPrimary());
        save.setBackground(Theme.createRoundRectDrawable(dp(26),TelegyouPalette.primary()));
        save.setOnClickListener(v -> request(true));
    }

    private String effectsTitle() {
        return "Чужие эффекты  ·  "+(TelegyouNick.enabled() ? "Включены" : "Выключены");
    }

    private void useHex() {
        if (busy) return;
        String input=hex.getText().toString().trim();
        if (!input.matches("#?[0-9a-fA-F]{6}")) { hex.setError("Введите шесть цифр HEX"); return; }
        int rgb=Color.parseColor(input.startsWith("#") ? input : "#"+input);
        Color.colorToHSV(rgb,hsv);
        hue.setProgress(Math.round(hsv[0]));
        colorChanged();
        org.telegram.messenger.AndroidUtilities.hideKeyboard(hex);
    }

    private String format(int rgb) { return String.format(java.util.Locale.ROOT,"#%06X",rgb&0xffffff); }

    private void colorChanged() {
        picker.invalidate();
        String code=format(Color.HSVToColor(hsv));
        hex.setText(code);
        select(code);
    }

    private void select(String value) {
        if (busy) return;
        boolean onlyColor=draft.startsWith("#") && value.startsWith("#");
        draft=value;
        int style=TelegyouNick.index(value);
        sample.preset=style;
        sample.invalidate();
        String name=value.isEmpty() ? "Цвет темы" : value.startsWith("#") || style<0 ? value : TelegyouNick.label(style);
        boolean changed=!current.equals(draft);
        status.setText((changed ? "Предпросмотр  ·  " : "Установлено  ·  ")+name);
        status.setOnClickListener(null);
        save.setEnabled(changed);
        save.setAlpha(changed ? 1f : .5f);
        if (onlyColor) return;
        plain.setBackground(TelegyouPalette.card(true,true,value.isEmpty()));
        for (int i=0;i<choices.length;i++) if (choices[i]!=null) {
            choices[i].setSelected(i==style);
            choices[i].setBackground(TelegyouPalette.card(true,true,i==style));
            choices[i].setText((i==style ? "✓  " : "")+TelegyouNick.label(i));
        }
    }

    private final class Picker extends View {
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds=new RectF();
        private float lastHue=-1;
        Picker(Context c) { super(c); setContentDescription("Насыщенность и яркость"); }
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
            bounds.set(dp(8),dp(8),w-dp(8),h-dp(8));
            lastHue=-1;
        }
        @Override protected void onDraw(Canvas canvas) {
            if (bounds.isEmpty()) return;
            if (lastHue!=hsv[0]) {
                lastHue=hsv[0];
                int color=Color.HSVToColor(new float[]{lastHue,1,1});
                brush.setShader(new ComposeShader(
                    new LinearGradient(bounds.left,0,bounds.right,0,Color.WHITE,color,Shader.TileMode.CLAMP),
                    new LinearGradient(0,bounds.top,0,bounds.bottom,Color.TRANSPARENT,Color.BLACK,Shader.TileMode.CLAMP),
                    PorterDuff.Mode.SRC_OVER));
            }
            canvas.drawRoundRect(bounds,dp(16),dp(16),brush);
            float x=bounds.left+hsv[1]*bounds.width(), y=bounds.bottom-hsv[2]*bounds.height();
            canvas.drawCircle(x,y,dp(8),outer);
            canvas.drawCircle(x,y,dp(6),inner);
        }
        private final Paint outer=ring(Color.BLACK), inner=ring(Color.WHITE);
        private Paint ring(int color) {
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            return p;
        }
        @Override public boolean onTouchEvent(MotionEvent event) {
            if (busy || bounds.isEmpty()) return false;
            if (event.getActionMasked()==MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            if (event.getActionMasked()==MotionEvent.ACTION_DOWN || event.getActionMasked()==MotionEvent.ACTION_MOVE) {
                hsv[1]=Math.max(0,Math.min(1,(event.getX()-bounds.left)/bounds.width()));
                hsv[2]=Math.max(0,Math.min(1,(bounds.bottom-event.getY())/bounds.height()));
                colorChanged();
            }
            return true;
        }
    }
}

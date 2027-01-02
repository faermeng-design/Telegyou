package org.telegram.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.TelegyouLang;
import org.telegram.ui.ActionBar.AlertDialog;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Non-blocking code island above the real bot. No new connection entry button. */
public final class TelegyouConnectPanel extends FrameLayout {
    private static java.lang.ref.WeakReference<TelegyouConnectPanel> current=new java.lang.ref.WeakReference<>(null);
    private final Activity activity;
    private final String account,challenge;
    private final EditText code;
    private final TextView error,submit,title,paste,renew;
    private TextView help;
    private int insetTop;
    private final ProgressBar progress;
    private boolean busy,closed;
    private final Runnable expire = () -> {
        if (!closed && !busy) expired();
    };

    private boolean ownsRequest() {
        return account.equals(TelegyouAccountSession.currentAccountId())
                && challenge.equals(TelegyouAccountSession.sessionPrefs(activity,account).getString("challenge",""));
    }

    private void expired() {
        if (!ownsRequest()) { close(false); return; }
        error.setText("Время запроса истекло. Получите новый код.");
        error.setVisibility(VISIBLE);
        renew.setVisibility(VISIBLE);
        code.setEnabled(false);
        paste.setEnabled(false);
        submit.setEnabled(false);
    }

    public static void show(Activity activity,String account) {
        if(activity.isFinishing()||activity.isDestroyed())return;
        String nonce=TelegyouAccountSession.sessionPrefs(activity,account).getString("challenge","");
        if(!TelegyouTestQuest.validChallenge(nonce)){
            TelegyouTestQuest.cancelLogin(activity,account,nonce);
            android.widget.Toast.makeText(activity,"Запрос устарел. Откройте бота заново.",1).show();
            return;
        }
        TelegyouConnectPanel old=current.get();
        if(old!=null){
            if(old.account.equals(account)&&old.challenge.equals(nonce)){
                if(old.activity==activity&&!old.closed&&old.getParent()==activity.getWindow().getDecorView()){old.bringToFront();return;}
                old.close(false);
            }else old.cancel();
        }
        TelegyouConnectPanel panel=new TelegyouConnectPanel(activity,account,nonce);
        ViewGroup root=(ViewGroup)activity.getWindow().getDecorView();
        root.addView(panel,new ViewGroup.LayoutParams(-1,-1));
        current=new java.lang.ref.WeakReference<>(panel);
        panel.setAlpha(0);panel.setTranslationY(-dp(18));
        panel.animate().alpha(1).translationY(0).setDuration(260).start();
        panel.postDelayed(panel.expire,Math.max(1,600000L-(TelegyouTestQuest.loginTimeMillis()-nonceTime(nonce))));
    }
    private static long nonceTime(String nonce){try{return Long.parseLong(nonce.split("_")[1])*1000L;}catch(Exception invalid){return 0;}}
    public static void resume(Activity activity){
        TelegyouConnectPanel panel=current.get();
        String account=TelegyouAccountSession.currentAccountId();
        if(panel!=null&&!panel.account.equals(account))panel.cancel();
        if(org.telegram.messenger.SharedConfig.isWaitingForPasscodeEnter || org.telegram.messenger.SharedConfig.appLocked || AndroidUtilities.needShowPasscode(false)){
            if(panel!=null)panel.close(false);
            return;
        }
        if(account==null||account.isEmpty()||activity.isFinishing()||activity.isDestroyed())return;
        String nonce=TelegyouAccountSession.sessionPrefs(activity,account).getString("challenge","");
        if(TelegyouTestQuest.validChallenge(nonce))show(activity,account);
    }
    private TelegyouConnectPanel(Activity activity,String account,String challenge){
        super(activity);this.activity=activity;this.account=account;this.challenge=challenge;
        setClickable(false);setFocusable(false);
        LinearLayout card=new LinearLayout(activity);card.setOrientation(LinearLayout.VERTICAL);card.setClickable(true);card.setPadding(dp(18),dp(14),dp(18),dp(12));
        GradientDrawable background=new GradientDrawable();background.setColor(TelegyouPalette.high());background.setCornerRadius(dp(28));background.setStroke(dp(1),TelegyouPalette.outline());card.setBackground(background);card.setElevation(dp(12));
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);cp.leftMargin=cp.rightMargin=dp(12);cp.topMargin=dp(70);addView(card,cp);
        setOnApplyWindowInsetsListener((v,insets)->{
            int top=Build.VERSION.SDK_INT>=30?insets.getInsets(WindowInsets.Type.statusBars()).top:insets.getSystemWindowInsetTop();
            insetTop=top;fitPanel();return insets;
        });
        LinearLayout heading=new LinearLayout(activity);heading.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(activity);logo.setImageResource(R.drawable.telegyou_notify);logo.setColorFilter(TelegyouPalette.primary(),PorterDuff.Mode.SRC_IN);heading.addView(logo,new LinearLayout.LayoutParams(dp(26),dp(26)));
        title=text("Введите код от бота",17);title.setTypeface(AndroidUtilities.bold());title.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,-2,1);hp.leftMargin=dp(10);heading.addView(title,hp);
        TextView close=button("✕");close.setContentDescription("Отменить подключение");close.setOnClickListener(v->cancel());heading.addView(close,new LinearLayout.LayoutParams(dp(44),dp(44)));card.addView(heading);
        TextView hint=text("Нажмите Start в этом чате и вставьте последний код. Запрос действует 10 минут с открытия бота через приложение.",13);help=hint;hint.setTextColor(TelegyouPalette.muted());hint.setPadding(0,dp(2),0,dp(10));card.addView(hint);
        LinearLayout field=new LinearLayout(activity);field.setGravity(Gravity.CENTER_VERTICAL);field.setBackground(round(TelegyouPalette.background(),20));
        code=new EditText(activity);code.setTextSize(17);code.setSingleLine(true);code.setSaveEnabled(false);code.setSelectAllOnFocus(false);code.setBackgroundColor(android.graphics.Color.TRANSPARENT);code.setTextColor(TelegyouPalette.ink());code.setHintTextColor(TelegyouPalette.muted());code.setHint("Код от бота");code.setContentDescription("Одноразовый код подключения к серверу");code.setPadding(dp(14),dp(12),dp(8),dp(12));
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);code.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE|android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);code.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});
        // Fit the full 20-character code on narrow displays without changing the input.
        code.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            float space = r - l - code.getPaddingLeft() - code.getPaddingRight() - dp(4);
            if (space <= 0 || r-l == or-ol) return;
            float scale = getResources().getDisplayMetrics().scaledDensity;
            float nominal = 17f * scale;
            float width = code.getPaint().measureText("00000000000000000000");
            if (width > 0) code.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                    Math.max(12f * scale, Math.min(nominal, code.getTextSize() * space / width)));
        });
        field.addView(code,new LinearLayout.LayoutParams(0,dp(56),1));
        paste=button("Вставить");paste.setOnClickListener(v->{
            ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);ClipData clip=clipboard==null?null:clipboard.getPrimaryClip();
            if(clip!=null&&clip.getItemCount()>0){CharSequence value=clip.getItemAt(0).coerceToText(activity);if(value!=null){String extracted=extractCode(value);code.setText(extracted.isEmpty()?value:extracted);code.setSelection(code.length());}}
        });field.addView(paste,new LinearLayout.LayoutParams(-2,dp(48)));card.addView(field);
        error=text("",12);error.setTextColor(TelegyouPalette.onWarning());error.setVisibility(GONE);error.setPadding(dp(4),dp(7),dp(4),0);error.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);card.addView(error);
        renew=button("Новый код");
        renew.setVisibility(GONE);
        renew.setOnClickListener(v -> {
            if (closed || busy) return;
            if (!ownsRequest()) { close(false); return; }
            cancel();
            TelegyouDataConsent.start(activity);
        });
        card.addView(renew,new LinearLayout.LayoutParams(-1,dp(44)));
        TextView diagnostics=button("Диагностика подключения");
        diagnostics.setOnClickListener(v -> TelegyouCrash.show(activity));
        card.addView(diagnostics,new LinearLayout.LayoutParams(-1,dp(44)));
        LinearLayout actions=new LinearLayout(activity);actions.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,-2);ap.topMargin=dp(10);card.addView(actions,ap);
        TextView cancel=button("Отмена");cancel.setOnClickListener(v->cancel());actions.addView(cancel,new LinearLayout.LayoutParams(0,dp(46),1));
        progress=new ProgressBar(activity);progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(TelegyouPalette.primary()));progress.setVisibility(GONE);actions.addView(progress,new LinearLayout.LayoutParams(dp(24),dp(24)));
        submit=button("Подключить");submit.setBackground(round(TelegyouPalette.primary(),24));submit.setTextColor(TelegyouPalette.onPrimary());submit.setOnClickListener(v->send());LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,dp(46),1);sp.leftMargin=dp(10);actions.addView(submit,sp);
        code.setOnEditorActionListener((v,id,event)->{if(id==android.view.inputmethod.EditorInfo.IME_ACTION_DONE){send();return true;}return false;});
        code.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){error.setVisibility(GONE);}public void afterTextChanged(Editable e){}});
    }
    private void fitPanel(){
        if(getChildCount()==0)return;
        boolean compact=getHeight()>0&&getHeight()<dp(480);
        if(help!=null)help.setVisibility(compact?GONE:VISIBLE);
        View card=getChildAt(0);FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)card.getLayoutParams();
        int top=insetTop+dp(compact?8:58);int width=Math.max(dp(160),Math.min(dp(560),getWidth()-dp(24)));
        if(p.topMargin!=top||p.width!=width){p.topMargin=top;p.width=width;card.setLayoutParams(p);}
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);fitPanel();}
    private TextView text(String value,int size){TextView t=new TextView(activity);t.setText(TelegyouLang.t(value));t.setTextSize(size);t.setTextColor(TelegyouPalette.ink());return t;}
    private TextView button(String value){TextView t=text(value,14);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),0,dp(12),0);t.setMinHeight(dp(44));t.setBackground(org.telegram.ui.ActionBar.Theme.createSimpleSelectorRoundRectDrawable(dp(22),android.graphics.Color.TRANSPARENT,TelegyouPalette.tonal()));return t;}
    private static GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    static String extractCode(CharSequence raw){
        String text=raw.toString().replaceAll("[\\p{Cf}]","").toLowerCase(java.util.Locale.ROOT);
        String compact=text.replaceAll("[\\s\\p{Zs}]","");
        if(compact.matches("[0-9a-f]{20}"))return compact;
        String grouped=compact.replaceAll("[-‐‑–—]","");
        if(grouped.matches("[0-9a-f]{20}"))return grouped;
        java.util.regex.Matcher match=java.util.regex.Pattern.compile("(?<![0-9a-f])[0-9a-f]{20}(?![0-9a-f])").matcher(text);
        if(!match.find())return "";
        String code=match.group();
        return match.find()?"":code;
    }
    private void send(){
        if(closed||busy)return;
        if (!ownsRequest()) { close(false); return; }
        if (!TelegyouTestQuest.validChallenge(challenge)) { expired(); return; }
        String value=extractCode(code.getText());
        if(!value.matches("[a-f0-9]{20}")){error.setText("Нужен полный код из бота длиной 20 символов.");error.setVisibility(VISIBLE);return;}
        renew.setVisibility(GONE);
        busy=true;code.setEnabled(false);paste.setEnabled(false);submit.setEnabled(false);progress.setVisibility(VISIBLE);title.setText("Подключение…");
        InputMethodManager keyboard=(InputMethodManager)activity.getSystemService(Context.INPUT_METHOD_SERVICE);if(keyboard!=null)keyboard.hideSoftInputFromWindow(code.getWindowToken(),0);
        TelegyouTestQuest.redeem(account,challenge,value,(result,failure)->{
            if (closed) {
                TelegyouConnectPanel restored = current.get();
                if (failure == null && restored != null && restored != this
                        && account.equals(restored.account) && challenge.equals(restored.challenge)) {
                    restored.close(false);
                    org.telegram.messenger.TelegyouQuests.reportWelcome();
                    restored.success();
                }
                return;
            }
            busy=false;code.setEnabled(true);paste.setEnabled(true);submit.setEnabled(true);progress.setVisibility(GONE);
            if(failure!=null){
                if (!ownsRequest()) { close(false); return; }
                title.setText("Введите код от бота");
                if (!TelegyouTestQuest.validChallenge(challenge)) { expired(); return; }
                int status = failure instanceof TelegyouTestQuest.LoginHttpError
                        ? ((TelegyouTestQuest.LoginHttpError) failure).status : 0;
                if (status == 429) {
                    error.setText("Слишком много попыток. Подождите перед повтором.");
                } else if (status == 403) {
                    String reason = ((TelegyouTestQuest.LoginHttpError) failure).reason;
                    if ("non_json".equals(reason) || "html_response".equals(reason)) {
                        error.setText("Сервер вернул нестандартный ответ 403. Проверьте сеть или VPN и повторите попытку позже.");
                    } else if (reason.contains("expired") || reason.contains("code") || reason.contains("proof")) {
                        error.setText("Код отклонён сервером. Откройте бота из приложения заново и вставьте новый код.");
                        renew.setVisibility(VISIBLE);
                    } else {
                        error.setText("Сервер отклонил подключение. Скопируйте диагностику входа и отправьте её в тему багов.");
                    }
                } else if (status == 400 || status == 401 || status == 409 || status == 410 || status == 422) {
                    error.setText("Сервер отклонил запрос. Вставьте последний код из этого чата или нажмите «Новый код».");
                    renew.setVisibility(VISIBLE);
                } else if (status != 0) {
                    error.setText("Сервер временно недоступен. Повторите попытку позже.");
                } else if ("Login failed".equals(failure.getMessage())) {
                    error.setText("Телефон не смог сохранить вход. Разблокируйте устройство и запросите новый код.");
                    renew.setVisibility(VISIBLE);
                } else {
                    error.setText("Не удалось подключиться к серверу. Проверьте сеть и повторите попытку.");
                }
                if (status > 0) error.append(" (HTTP " + status + ")");
                error.setVisibility(VISIBLE);
                return;
            }
            close(false);org.telegram.messenger.TelegyouQuests.reportWelcome();success();
        });
    }
    private void success(){
        if(activity.isFinishing()||activity.isDestroyed())return;
        LinearLayout content=new LinearLayout(activity);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(24),dp(12),dp(24),dp(14));
        ImageView logo=new ImageView(activity);logo.setImageResource(R.drawable.telegyou_notify);logo.setColorFilter(TelegyouPalette.primary(),PorterDuff.Mode.SRC_IN);content.addView(logo,new LinearLayout.LayoutParams(dp(52),dp(52)));
        TextView heading=text("Вы подключены к серверу Telegyou",22);heading.setTypeface(AndroidUtilities.bold());heading.setPadding(0,dp(16),0,dp(12));content.addView(heading);
        for(String label:new String[]{"Квесты","Инвентарь","Бейджи","Баннеры","Редактор профиля"}){TextView item=text("✓  "+TelegyouLang.t(label),15);item.setPadding(dp(12),dp(10),dp(12),dp(10));item.setBackground(round(TelegyouPalette.tonal(),16));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(5);content.addView(item,p);}
        content.setAlpha(0);content.setScaleX(.96f);content.setScaleY(.96f);content.animate().alpha(1).scaleX(1).scaleY(1).setDuration(280).start();
        android.widget.ScrollView scroll=new android.widget.ScrollView(activity);scroll.addView(content,new android.widget.ScrollView.LayoutParams(-1,-2));
        new AlertDialog.Builder(activity).setView(scroll).setPositiveButton("Понятно",null).show();
    }
    private void cancel(){close(true);}
    private void close(boolean cancel){
        if(closed)return;closed=true;removeCallbacks(expire);animate().cancel();
        if(cancel)TelegyouTestQuest.cancelLogin(activity,account,challenge);
        ViewGroup parent=(ViewGroup)getParent();if(parent!=null)parent.removeView(this);
        if(current.get()==this)current.clear();
    }
    @Override protected void onDetachedFromWindow(){super.onDetachedFromWindow();removeCallbacks(expire);if(!closed){closed=true;if(current.get()==this)current.clear();}}
}

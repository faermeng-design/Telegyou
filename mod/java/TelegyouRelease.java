package org.telegram.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.telegram.messenger.TelegyouPluginOpen;
import org.telegram.messenger.browser.Browser;
import static org.telegram.messenger.AndroidUtilities.dp;

public final class TelegyouRelease {
    static final int BUILD = 0; // filled by 098-release
    static final String VERSION = "5.0.1";
    private static final int PANEL = 0xff24212e, CARD = 0xff1d1a22, HIGH = 0xff2e2a3a;
    private static final int FG = 0xffe6e1e5, DIM = 0xffb6b0c4, PRIMARY = 0xffd0bcff, DARK = 0xff381e72;
    private static final int[] FILLS = {CARD, 0xff1f3626, 0xff4f378b, 0xff3a2f1b};
    private static final int[] INKS = {DIM, 0xff8ce0a4, 0xffeaddff, 0xfff5c874};
    private static final String SPARK = "M12 1L15 9L23 12L15 15L12 23L9 15L1 12L9 9Z";
    private static final PathInterpolator SPRING = new PathInterpolator(.18f,1.35f,.35f,1);
    private static java.lang.ref.WeakReference<Dialog> visible = new java.lang.ref.WeakReference<>(null);

    static boolean pending(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed()
                && a.getSharedPreferences("telegyou_release", 0).getInt("seen_500", 0) < BUILD;
    }

    static void show(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed() || a.getWindow() == null
                || !a.getWindow().getDecorView().isAttachedToWindow()) return;
        Dialog previous = visible.get();
        if (previous != null && previous.isShowing() && previous.getOwnerActivity() == a) return;
        try {
            new TelegyouRelease(a).open();
        } catch (WindowManager.BadTokenException closing) {
            // The activity closed between the delayed check and attaching the window.
        }
    }

    private final Activity activity;
    private final Dialog dialog;
    private final LinearLayout sheet, rows;
    private final ScrollView scroll;
    private final String[] labels = {"Все", "Новое", "Улучшения", "Исправления"};
    private final TextView[] tabs = new TextView[labels.length];
    private int selected;
    private boolean closing;

    private TelegyouRelease(Activity a) {
        activity = a;
        dialog = new Dialog(a);
        dialog.setOwnerActivity(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        sheet = new LinearLayout(a) {
            @Override protected void onMeasure(int w, int h) {
                int max = Math.round(MeasureSpec.getSize(h) * .88f);
                super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(dp(560),MeasureSpec.getSize(w)),MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(max,MeasureSpec.EXACTLY));
            }
        };
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = shape(PANEL,0);
        float r = dp(28);
        background.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
        sheet.setBackground(background);
        rows = box(false);
        scroll = new ScrollView(a);
    }

    private LinearLayout box(boolean horizontal) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        return box;
    }

    private GradientDrawable shape(int color,int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView text(String value,int size,int color,boolean bold) {
        TextView t = new TextView(activity);
        t.setText(value);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(2),1);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView button(String label, int bg, int ink, Runnable click) {
        TextView t = text(label,14,ink,true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(46));
        t.setPadding(dp(12),dp(8),dp(12),dp(8));
        t.setBackground(shape(bg,14));
        t.setOnClickListener(v -> click.run());
        TelegyouUi.press(t);
        return t;
    }

    private FrameLayout icon(int size,String path,int kind) {
        FrameLayout frame = new FrameLayout(activity);
        frame.setBackground(shape(FILLS[kind],size/3));
        frame.addView(new TelegyouUi.Icon(activity,path,INKS[kind]),
                new FrameLayout.LayoutParams(dp(size/2),dp(size/2),Gravity.CENTER));
        return frame;
    }

    private void add(LinearLayout parent,View v,int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = dp(gap);
        parent.addView(v,lp);
    }

    private void change(int kind,String title,String detail) {
        LinearLayout card = box(true);
        card.setTag(kind);
        card.setBackground(shape(CARD,20));
        card.setPadding(dp(14),dp(13),dp(14),dp(13));
        String path = kind == 1 ? SPARK : kind == 2 ? "M13 2L3 14H12L11 22L21 10H12Z" : TelegyouUi.CHECK;
        card.addView(icon(36,path,kind),dp(36),dp(36));
        LinearLayout body = box(false);
        body.setPadding(dp(12),0,0,0);
        TextView badge = text(labels[kind],11,INKS[kind],true);
        badge.setBackground(shape(FILLS[kind],16));
        badge.setPadding(dp(8),dp(3),dp(8),dp(3));
        body.addView(badge,-2,-2);
        add(body,text(title,14,FG,true),5);
        add(body,text(detail,13,DIM,false),4);
        card.addView(body,new LinearLayout.LayoutParams(0,-2,1));
        add(rows,card,9);
    }

    private void select(int index) {
        if (selected == index) return;
        int old = selected;
        selected = index;
        styleTab(old,true);
        styleTab(index,true);
        for (int i=0;i<rows.getChildCount();i++) {
            View row = rows.getChildAt(i);
            if (row.getTag() instanceof Integer) row.setVisibility(index==0 || (int)row.getTag()==index ? View.VISIBLE : View.GONE);
        }
        scroll.scrollTo(0,0);
        rows.animate().cancel();
        rows.setAlpha(0f);
        rows.setTranslationY(dp(14));
        rows.setScaleX(.97f);
        rows.setScaleY(.97f);
        rows.animate().alpha(1).translationY(0).scaleX(1).scaleY(1).setInterpolator(SPRING).setDuration(380).start();
    }

    private void styleTab(int i,boolean animate) {
        TextView tab = tabs[i];
        boolean active = i==selected;
        tab.setSelected(active);
        tab.setText(active ? "✓  "+labels[i] : labels[i]);
        tab.setTextColor(active ? DARK : DIM);
        GradientDrawable d = (GradientDrawable)tab.getBackground();
        if (tab.getTag() instanceof ValueAnimator) ((ValueAnimator)tab.getTag()).cancel();
        float start = active ? 0 : 1;
        if (tab.getTag() instanceof ValueAnimator) start = (float)((ValueAnimator)tab.getTag()).getAnimatedValue();
        float end = active ? 1 : 0;
        ValueAnimator v = ValueAnimator.ofFloat(animate ? start : end,end);
        tab.setTag(v);
        v.setDuration(animate ? 280 : 0);
        v.addUpdateListener(anim -> {
            float f = (float)anim.getAnimatedValue();
            d.setColor(androidx.core.graphics.ColorUtils.blendARGB(CARD,PRIMARY,f));
            float inner = dp(8)+dp(14)*f;
            float left = i==0 ? dp(22) : inner, right = i==tabs.length-1 ? dp(22) : inner;
            d.setCornerRadii(new float[]{left,left,right,right,right,right,left,left});
        });
        v.start();
    }

    private void open() {
        LinearLayout header = box(false);
        header.setPadding(dp(18),dp(12),dp(18),dp(10));
        View handle = new View(activity);
        handle.setBackground(shape(0xff494556,2));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(40),dp(4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        header.addView(handle,hp);
        LinearLayout line = box(true);
        line.addView(icon(48,SPARK,2),dp(48),dp(48));
        LinearLayout meta = box(false);
        meta.setPadding(dp(13),0,0,0);
        TextView version = text("v"+VERSION+" · "+BUILD,11,PRIMARY,true);
        version.setPadding(dp(10),dp(3),dp(10),dp(3));
        version.setBackground(shape(HIGH,16));
        meta.addView(version,-2,-2);
        add(meta,text("Что нового в Telegyou",20,FG,true),6);
        add(meta,text("Новые функции и исправления",13,DIM,false),3);
        line.addView(meta,new LinearLayout.LayoutParams(0,-2,1));
        add(header,line,14);
        HorizontalScrollView strip = new HorizontalScrollView(activity);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setFillViewport(true);
        LinearLayout group = box(true);
        for (int i=0;i<tabs.length;i++) {
            final int index = i;
            TextView t = tabs[i] = button(labels[i],CARD,DIM,() -> select(index));
            t.setSingleLine();
            t.setTextSize(13);
            t.setMinHeight(dp(40));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2,-2,1);
            lp.leftMargin = i==0 ? 0 : dp(3);
            group.addView(t,lp);
            styleTab(i,false);
        }
        strip.addView(group);
        add(header,strip,14);
        rows.setPadding(dp(18),dp(3),dp(18),dp(12));
        change(1,"Диагностика вылетов","На Android 11 и новее кнопка «Диагностика» показывает до трёх последних сбоев и причины, которые записала система.");
        change(1,"Диагностика подключения","В отчёте видны подтверждение номера, запрос к Telegram и этапы подключения к серверу без номера, кодов и токенов.");
        change(3,"Диагностика до входа","Кнопка диагностики доступна прямо на экране ввода номера, даже если перейти к вводу кода не удалось.");
        change(2,"Фоновые уведомления","Подготовлена сборка со своим Firebase. Питомец помогает поддерживать соединение на устройствах с задержкой уведомлений.");
        change(3,"Вход в Telegram","После подтверждения номера виден ход запроса. Если Telegram не ответит, можно повторить попытку.");
        change(3,"Код от бота","Каждое новое подключение создаёт отдельный запрос на 10 минут. Если код отклонён или время истекло, нажмите «Новый код» прямо в окне подключения.");
        change(2,"Плавность","Снизили нагрузку при отрисовке стриков и повторных попытках подключения. Шифрование данных входа выполняется в фоне.");
        change(3,"Видеозвонки","Исправили ошибку масштаба видео при изменении размера окна звонка.");
        change(3,"Прокси","При смене прокси приложение игнорирует запоздалые ответы DNS от закрытых соединений.");
        change(3,"Инвентарь","Кнопка «Повторить» обновляет список и закреплённые бейджи. Если сессия недействительна, можно подключиться заново.");
        change(3,"Подарки в профиле","Если Telegram вернул неполные данные, профиль пропустит подарок. При перестановке последний подарок больше не теряется.");
        change(2,"Баннеры профиля","Для видеобаннеров ограничен расход памяти. При кадрировании фото приложение больше не создаёт новую картинку на каждое движение.");
        change(2,"Фоновые запросы","Запросы квестов и профиля теперь используют до четырёх рабочих потоков, даже если сервер отвечает медленно.");
        if (TelegyouPluginOpen.available()) {
            change(3,"Безопасный запуск","После двух сбоев за 10 минут при активных плагинах Telegyou запустится без них. Включить их снова можно в меню плагинов.");
            add(rows,button("На основе exteraGram · exteraSquad · GPLv3+ ↗",CARD,PRIMARY,
                    () -> Browser.openUrl(activity,"https://github.com/exteraSquad/exteraGram")),9);
        }
        add(rows,button("Диагностика",CARD,PRIMARY,() -> TelegyouCrash.show(activity)),9);
        LinearLayout footer = box(true);
        footer.setPadding(dp(18),dp(12),dp(18),dp(22));
        footer.addView(button("Позже",HIGH,FG,() -> close(false)),new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams ok = new LinearLayout.LayoutParams(0,-2,1);
        ok.leftMargin = dp(8);
        footer.addView(button("Отлично!",PRIMARY,DARK,() -> close(true)),ok);
        // Keep the title scrollable when the available height is small.
        if (activity.getResources().getConfiguration().screenHeightDp < 430 || activity.getResources().getConfiguration().fontScale > 1.35f) {
            LinearLayout content = box(false);
            add(content,header,0);
            add(content,rows,0);
            scroll.addView(content);
        } else {
            add(sheet,header,0);
            scroll.addView(rows);
        }
        sheet.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        add(sheet,footer,0);
        dialog.setContentView(sheet);
        Window w = dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        w.setDimAmount(.65f);
        w.setWindowAnimations(0);
        w.setLayout(-2,-2);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        visible = new java.lang.ref.WeakReference<>(dialog);
        sheet.setTranslationY(activity.getResources().getDisplayMetrics().heightPixels);
        sheet.animate().translationY(0).setInterpolator(SPRING).setDuration(440).start();
    }

    private void close(boolean seen) {
        if (closing) return;
        closing = true;
        if (seen) activity.getSharedPreferences("telegyou_release",0).edit().putInt("seen_500",BUILD).apply();
        sheet.animate().translationY(sheet.getHeight()).setDuration(200)
                .setInterpolator(new PathInterpolator(.3f,0,.8f,.15f)).withEndAction(dialog::dismiss).start();
    }
}

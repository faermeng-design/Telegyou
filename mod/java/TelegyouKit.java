package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouTheme;

/** Telegyou: общие детали новых страниц. */
public class TelegyouKit {

    private static volatile android.graphics.Bitmap cachedAvatar;

    private static android.graphics.Bitmap avatarBitmap(Context context) {
        android.graphics.Bitmap bitmap = cachedAvatar;
        if (bitmap != null && !bitmap.isRecycled()) return bitmap;
        synchronized (TelegyouKit.class) {
            bitmap = cachedAvatar;
            if (bitmap == null || bitmap.isRecycled()) {
                try (java.io.InputStream in = context.getAssets().open("telegyou/avatar.jpg")) {
                    bitmap = android.graphics.BitmapFactory.decodeStream(in);
                    cachedAvatar = bitmap;
                } catch (Throwable error) {
                    FileLog.e(error);
                }
            }
        }
        return bitmap;
    }

    /** Круглая аватарка Telegyou; нажатие — поворот. */
    public static View avatar(Context c) {
        final android.widget.ImageView v = new android.widget.ImageView(c);
        v.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        android.graphics.Bitmap avatar = avatarBitmap(c);
        if (avatar != null) v.setImageBitmap(avatar);
        v.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        v.setClipToOutline(true);
        v.setElevation(TelegyouUi.dp(8));
        v.setContentDescription("Telegyou");
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View x) {
                TelegyouUi.tick(x);
                x.animate().rotationBy(360).setDuration(700).start();
            }
        });
        return v;
    }

    /** Кружок с первой буквой имени. */
    public static View letter(Context c, String name, long seed) {
        String l = "?";
        if (name != null && name.trim().length() > 0) {
            String s = name.trim();
            l = s.substring(0, s.offsetByCodePoints(0, 1)).toUpperCase();
        }
        TextView t = new TextView(c);
        t.setText(l);
        t.setTextSize(17);
        t.setTextColor(Color.WHITE);
        t.setTypeface(AndroidUtilities.bold());
        t.setGravity(Gravity.CENTER);
        int[] colors = {0xFF7E57C2, 0xFF26A69A, 0xFF42A5F5, 0xFFEF6C00, 0xFFEC407A, 0xFF66BB6A};
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(colors[(int) (Math.abs(seed) % colors.length)]);
        t.setBackground(g);
        return t;
    }

    public static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** Добавить на страницу, сохранив боковые отступы самой карточки. */
    public static void add(LinearLayout list, View v, int topDp) {
        ViewGroup.LayoutParams old = v.getLayoutParams();
        LinearLayout.LayoutParams p = old instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) old : TelegyouUi.matchWrap();
        p.topMargin = TelegyouUi.dp(topDp);
        list.addView(v, p);
    }

    /** Кнопка во всю ширину с боковыми отступами. */
    public static TextView button(Context c, String label, boolean danger, final TelegyouUi.OnClick click) {
        TextView t = TelegyouUi.text(c, label, 17, danger ? Color.WHITE : TelegyouTheme.onAccent(), true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(16), TelegyouUi.dp(16), TelegyouUi.dp(16));
        t.setBackground(danger ? TelegyouUi.round(0xFFD32F2F, 22) : TelegyouUi.accentGrad(22));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                click.run();
            }
        });
        TelegyouUi.press(t);
        LinearLayout.LayoutParams p = TelegyouUi.matchWrap();
        p.leftMargin = TelegyouUi.dp(16);
        p.rightMargin = TelegyouUi.dp(16);
        t.setLayoutParams(p);
        return t;
    }

    /** Пустое состояние: большой значок, заголовок и пояснение. */
    public static View empty(Context c, String icon, String title, String sub) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(TelegyouUi.dp(28), TelegyouUi.dp(38), TelegyouUi.dp(28), TelegyouUi.dp(38));
        box.setBackground(TelegyouUi.glass(26));
        box.addView(TelegyouUi.iconBox(c, icon, 64));
        TextView t = TelegyouUi.text(c, title, 19, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = TelegyouUi.matchWrap();
        tp.topMargin = TelegyouUi.dp(18);
        box.addView(t, tp);
        TextView s = TelegyouUi.text(c, sub, 14, 0x99FFFFFF, false);
        s.setGravity(Gravity.CENTER);
        s.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams sp = TelegyouUi.matchWrap();
        sp.topMargin = TelegyouUi.dp(8);
        box.addView(s, sp);
        LinearLayout.LayoutParams p = TelegyouUi.matchWrap();
        p.leftMargin = TelegyouUi.dp(16);
        p.rightMargin = TelegyouUi.dp(16);
        box.setLayoutParams(p);
        return box;
    }

    /** Кнопка «три точки» справа вверху, напротив стрелки «назад». */
    public static View dots(FrameLayout root, final TelegyouUi.OnClick click) {
        Context c = root.getContext();
        FrameLayout b = new FrameLayout(c);
        b.setBackground(TelegyouUi.glass(22));
        TextView d = new TextView(c);
        d.setText("⋮");
        d.setTextSize(26);
        d.setTextColor(Color.WHITE);
        d.setTypeface(AndroidUtilities.bold());
        d.setGravity(Gravity.CENTER);
        d.setIncludeFontPadding(false);
        b.addView(d, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(TelegyouUi.dp(48), TelegyouUi.dp(48), Gravity.TOP | Gravity.RIGHT);
        l.rightMargin = TelegyouUi.dp(14);
        l.topMargin = AndroidUtilities.statusBarHeight + TelegyouUi.dp(10);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                click.run();
            }
        });
        TelegyouUi.press(b);
        root.addView(b, l);
        return b;
    }

    public static void confirm(final org.telegram.ui.ActionBar.BaseFragment f, String title, String message, String ok, final Runnable run) {
        try {
            org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(f.getParentActivity());
            b.setTitle(TelegyouLang.t(title));
            b.setMessage(TelegyouLang.t(message));
            b.setPositiveButton(TelegyouLang.t(ok), new org.telegram.ui.ActionBar.AlertDialog.OnButtonClickListener() {
                @Override
                public void onClick(org.telegram.ui.ActionBar.AlertDialog dialog, int which) {
                    run.run();
                }
            });
            b.setNegativeButton(TelegyouLang.t("Отмена"), null);
            f.showDialog(b.create());
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    /** Свайп влево по строке: уехала дальше трети — удаляем. */
    public static void swipe(final View row, final Runnable delete) {
        final float slop = ViewConfiguration.get(row.getContext()).getScaledTouchSlop();
        final android.graphics.drawable.Drawable normal = row.getBackground();
        row.setOnTouchListener(new View.OnTouchListener() {
            private float x0, y0;
            private boolean swiping;

            @Override
            public boolean onTouch(final View v, MotionEvent e) {
                float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x0 = e.getRawX();
                        y0 = e.getRawY();
                        swiping = false;
                        return false;
                    case MotionEvent.ACTION_MOVE:
                        if (!swiping && dx < -slop && -dx > Math.abs(dy) * 1.5f) {
                            swiping = true;
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                            MotionEvent cancel = MotionEvent.obtain(e);
                            cancel.setAction(MotionEvent.ACTION_CANCEL);
                            v.onTouchEvent(cancel);
                            cancel.recycle();
                            v.setBackground(TelegyouUi.round(0xFFC62828, 22));
                        }
                        if (swiping) {
                            v.setTranslationX(Math.min(0, dx));
                        }
                        return swiping;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (!swiping) {
                            return false;
                        }
                        swiping = false;
                        if (e.getActionMasked() == MotionEvent.ACTION_UP && -dx > v.getWidth() * 0.35f) {
                            v.setEnabled(false);
                            v.animate().translationX(-v.getWidth()).alpha(0f).setDuration(180).withEndAction(delete).start();
                        } else {
                            v.animate().translationX(0).setDuration(180).withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    v.setBackground(normal);
                                }
                            }).start();
                        }
                        return true;
                }
                return swiping;
            }
        });
    }
}

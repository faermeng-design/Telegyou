package org.telegram.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.TelegyouLang;
import org.telegram.ui.ActionBar.BaseFragment;

import java.lang.reflect.Constructor;
import java.util.WeakHashMap;

/** Copyable deep links for every clickable control on a Telegyou settings page. */
public final class TelegyouSettingsLinks {
    private static final long COPY_HOLD_MS = 5000L;
    private static final WeakHashMap<View, Boolean> LINKED_VIEWS = new WeakHashMap<>();
    private static volatile String targetScreen;
    private static volatile String targetLabel;

    private TelegyouSettingsLinks() { }

    public static void attachLinks(View root, String screen) {
        if (root == null) return;
        if (root instanceof android.widget.EditText || root instanceof android.widget.SeekBar) {
            View labelView = precedingLabel(root);
            if (labelView != null) {
                installFiveSecondCopy(labelView, labelView, screen, firstLabel(labelView));
            }
        } else if (root.isClickable() && !root.isLongClickable()) {
            String label = firstLabel(root);
            View labelView = firstLabelView(root);
            if (label != null && !label.isEmpty() && labelView != null) {
                installFiveSecondCopy(labelView, root, screen, label);
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) attachLinks(group.getChildAt(i), screen);
        }
    }

    private static void installFiveSecondCopy(View touchView, View clickTarget, String screen, String label) {
        if (label == null || label.isEmpty()) return;
        synchronized (LINKED_VIEWS) {
            if (LINKED_VIEWS.containsKey(touchView)) return;
            LINKED_VIEWS.put(touchView, Boolean.TRUE);
        }
        Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] active = {false};
        final boolean[] copied = {false};
        final float[] down = new float[2];
        final Runnable task = () -> {
            if (active[0]) {
                copied[0] = true;
                copy(touchView, screen, label);
                touchView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            }
        };
        touchView.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    active[0] = true;
                    copied[0] = false;
                    down[0] = event.getX();
                    down[1] = event.getY();
                    handler.postDelayed(task, COPY_HOLD_MS);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
                    if (Math.abs(event.getX() - down[0]) > slop || Math.abs(event.getY() - down[1]) > slop) {
                        active[0] = false;
                        handler.removeCallbacks(task);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    handler.removeCallbacks(task);
                    if (active[0] && !copied[0] && clickTarget.isClickable()) clickTarget.performClick();
                    active[0] = false;
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(task);
                    active[0] = false;
                    return true;
                default:
                    return true;
            }
        });
    }


    private static View precedingLabel(View view) {
        if (!(view.getParent() instanceof ViewGroup)) return null;
        ViewGroup parent = (ViewGroup) view.getParent();
        int index = parent.indexOfChild(view);
        for (int i = index - 1; i >= 0; i--) {
            View sibling = parent.getChildAt(i);
            String label = firstLabel(sibling);
            if (label != null && !label.isEmpty()) return sibling;
        }
        return null;
    }

    private static String firstLabel(View view) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.length() > 0) return text.toString().trim();
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                String value = firstLabel(group.getChildAt(i));
                if (value != null && !value.isEmpty()) return value;
            }
        }
        return null;
    }

    private static View firstLabelView(View view) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.length() > 0) return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = firstLabelView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void copy(View view, String screen, String label) {
        try {
            String url = new Uri.Builder().scheme("telegyou").authority("settings").appendPath("open")
                    .appendQueryParameter("screen", screen).appendQueryParameter("item", label).build().toString();
            ClipboardManager clipboard = (ClipboardManager) view.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("Telegyou setting", url));
            Toast.makeText(view.getContext(), TelegyouLang.t("Ссылка скопирована — отправьте её человеку, чтобы открыть этот пункт настроек."), Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) { }
    }

    public static BaseFragment open(Uri uri) {
        if (uri == null) return null;
        String screen = uri.getQueryParameter("screen");
        String item = uri.getQueryParameter("item");
        if (screen == null || screen.isEmpty()) return null;
        String className = screen.indexOf('.') >= 0 ? screen : "org.telegram.ui." + screen;
        if (!className.startsWith("org.telegram.ui.Telegyou")) return null;
        try {
            Class<?> type = Class.forName(className);
            if (!TelegyouPage.class.isAssignableFrom(type)) return null;
            Constructor<?> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            BaseFragment fragment = (BaseFragment) constructor.newInstance();
            targetScreen = screen;
            targetLabel = item;
            return fragment;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void scrollToPending(ViewGroup list, ScrollView scroll, String screen) {
        if (list == null || scroll == null || !screen.equals(targetScreen)) return;
        String label = targetLabel;
        targetScreen = null;
        targetLabel = null;
        if (label == null || label.isEmpty()) return;
        list.post(() -> {
            View target = findClickableLabel(list, label);
            if (target != null) {
                int y = 0;
                View current = target;
                while (current != list && current.getParent() instanceof View) {
                    y += current.getTop();
                    current = (View) current.getParent();
                }
                scroll.smoothScrollTo(0, y);
            }
        });
    }

    private static View findClickableLabel(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return view;
        if (view.isClickable() && label.equals(firstLabel(view))) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findClickableLabel(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }
}

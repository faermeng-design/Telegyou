package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationsService;
import org.telegram.messenger.TelegyouTheme;
import org.telegram.messenger.UserConfig;

/** Telegyou: настройки питомца в постоянном уведомлении. */
public class TelegyouPetFragment extends TelegyouPage {

    private View notificationSettings, backgroundSettings, batterySettings;
    private TextView face;
    private TextView moodText;

    @Override
    protected String pageTitle() {
        return "Питомец";
    }

    public static String shortStatus() {
        return NotificationsService.petName(ApplicationLoader.applicationContext);
    }

    private static boolean serviceOn() {
        return MessagesController.getGlobalNotificationsSettings().getBoolean("pushService", true);
    }

    private static void setServiceOn(boolean on) {
        MessagesController.getGlobalNotificationsSettings().edit().putBoolean("pushService", on).apply();
        try {
            MessagesController.getMainSettings(UserConfig.selectedAccount).edit().putBoolean("keepAliveService", on).apply();
        } catch (Throwable ignored) {
        }
        ApplicationLoader.startPushService();
    }

    private void add(LinearLayout list, View v, int topDp) {
        LinearLayout.LayoutParams p = TelegyouUi.matchWrap();
        p.topMargin = TelegyouUi.dp(topDp);
        list.addView(v, p);
    }

    private View pill(Context c, String label, boolean filled, final TelegyouUi.OnClick click) {
        TextView t = TelegyouUi.text(c, label, 15, filled ? TelegyouTheme.onAccent() : Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(TelegyouUi.dp(52));
        t.setPadding(TelegyouUi.dp(12), 0, TelegyouUi.dp(12), 0);
        t.setBackground(filled ? TelegyouUi.accentGrad(26) : TelegyouUi.glass(26));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TelegyouUi.tick(v);
                click.run();
            }
        });
        TelegyouUi.press(t);
        return t;
    }

    private LinearLayout row2(Context c, View a, View b) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pa = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pa.rightMargin = TelegyouUi.dp(6);
        LinearLayout.LayoutParams pb = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pb.leftMargin = TelegyouUi.dp(6);
        row.addView(a, pa);
        row.addView(b, pb);
        return row;
    }

    private void refreshMood() {
        if (face == null) {
            return;
        }
        String[] m = NotificationsService.mood(ApplicationLoader.applicationContext);
        face.setText(m[0]);
        moodText.setText(NotificationsService.petName(ApplicationLoader.applicationContext) + ": " + m[1]);
    }

    private void act(String action) {
        NotificationsService.send(ApplicationLoader.applicationContext, action);
        AndroidUtilities.runOnUIThread(new Runnable() {
            @Override
            public void run() {
                refreshMood();
            }
        }, 300);
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        LinearLayout card = TelegyouUi.card(c);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(TelegyouUi.dp(16), TelegyouUi.dp(22), TelegyouUi.dp(16), TelegyouUi.dp(22));
        face = TelegyouUi.text(c, "", 34, Color.WHITE, true);
        face.setGravity(Gravity.CENTER);
        card.addView(face, TelegyouUi.matchWrap());
        moodText = TelegyouUi.text(c, "", 15, 0xCCFFFFFF, false);
        moodText.setGravity(Gravity.CENTER);
        moodText.setPadding(0, TelegyouUi.dp(10), 0, 0);
        card.addView(moodText, TelegyouUi.matchWrap());
        add(list, card, 4);
        refreshMood();

        add(list, row2(c, pill(c, "Погладить", false, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                act(NotificationsService.ACT_PET);
            }
        }), pill(c, "Покормить", true, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                act(NotificationsService.ACT_FEED);
            }
        })), 12);

        add(list, TelegyouUi.section(c, "Характер"), 18);
        LinearLayout chars = TelegyouUi.card(c);
        final int curChar = NotificationsService.character(c);
        for (int i = 0; i < NotificationsService.CHARACTERS.length; i++) {
            final int idx = i;
            if (i > 0) {
                chars.addView(TelegyouUi.divider(c));
            }
            chars.addView(new TelegyouUi.SwitchRow(c, org.telegram.messenger.TelegyouLang.t(NotificationsService.CHARACTERS[i]),
                    org.telegram.messenger.TelegyouLang.t(NotificationsService.CHARACTER_INFO[i]), i == curChar, new TelegyouUi.OnBool() {
                @Override
                public void on(boolean v) {
                    NotificationsService.setCharacter(ApplicationLoader.applicationContext, idx);
                    rebuild();
                }
            }), TelegyouUi.matchWrap());
        }
        add(list, chars, 6);

        add(list, TelegyouUi.section(c, "Имя"), 18);
        final EditText input = new EditText(c);
        input.setText(NotificationsService.petName(c));
        input.setHint(NotificationsService.DEFAULT_NAME);
        input.setHintTextColor(0x80FFFFFF);
        input.setTextColor(Color.WHITE);
        input.setTextSize(16);
        input.setSingleLine(true);
        input.setMinHeight(TelegyouUi.dp(56));
        input.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(14), TelegyouUi.dp(18), TelegyouUi.dp(14));
        input.setBackground(TelegyouUi.glass(20));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        add(list, input, 6);
        add(list, pill(c, "Сохранить имя", true, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                NotificationsService.setPetName(ApplicationLoader.applicationContext, input.getText().toString());
                AndroidUtilities.hideKeyboard(input);
                refreshMood();
            }
        }), 10);

        add(list, TelegyouUi.section(c, "Уведомление"), 18);
        LinearLayout sw = TelegyouUi.card(c);
        final TelegyouUi.SwitchRow[] row = new TelegyouUi.SwitchRow[1];
        row[0] = new TelegyouUi.SwitchRow(c, "Постоянное уведомление", "Push через Firebase помогает получать сообщения в фоне. Питомец поддерживает функции мода и помогает при задержках уведомлений.", serviceOn(), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                if (v) {
                    setServiceOn(true);
                    return;
                }
                try {
                    org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
                    b.setTitle("Выключить уведомление?");
                    b.setMessage("Без постоянного уведомления Android может останавливать Telegyou в фоне. Тогда всплывающие сообщения от мода могут не приходить, а удалённые сообщения будут сохраняться только когда ты откроешь приложение.");
                    b.setPositiveButton("Выключить", new org.telegram.ui.ActionBar.AlertDialog.OnButtonClickListener() {
                        @Override
                        public void onClick(org.telegram.ui.ActionBar.AlertDialog dialog, int which) {
                            setServiceOn(false);
                        }
                    });
                    b.setNegativeButton("Отмена", new org.telegram.ui.ActionBar.AlertDialog.OnButtonClickListener() {
                        @Override
                        public void onClick(org.telegram.ui.ActionBar.AlertDialog dialog, int which) {
                            row[0].setChecked(true);
                        }
                    });
                    org.telegram.ui.ActionBar.AlertDialog d = b.create();
                    d.setCanceledOnTouchOutside(false);
                    d.setCancelable(false);
                    showDialog(d);
                } catch (Throwable t) {
                    row[0].setChecked(true);
                }
            }
        });
        sw.addView(row[0], TelegyouUi.matchWrap());
        add(list, sw, 6);
        notificationSettings = pill(c, "Уведомления отключены. Открыть настройки", false,
                () -> openSettings(c, true));
        backgroundSettings = pill(c, "Android ограничивает фон. Открыть настройки", false,
                () -> openSettings(c, false));
        batterySettings = pill(c, "Настройки оптимизации батареи", false, () -> {
            try {
                c.startActivity(new android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (RuntimeException unavailable) {
                openSettings(c, false);
            }
        });
        add(list, notificationSettings, 10);
        add(list, backgroundSettings, 10);
        add(list, batterySettings, 10);
        add(list, TelegyouUi.note(c, "Если сообщения приходят с задержкой, проверь разрешения на уведомления и фоновую работу Telegyou."), 10);
        refreshRestrictions();
    }

    private void openSettings(Context c, boolean notifications) {
        android.app.Activity activity = getParentActivity();
        if (activity == null) return;
        if (notifications && android.os.Build.VERSION.SDK_INT >= 26) {
            try {
                activity.startActivity(new android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.getPackageName()));
                return;
            } catch (RuntimeException unavailable) {
                // Some vendor ROMs only provide the application details page.
            }
        }
        try {
            activity.startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", c.getPackageName(), null)));
        } catch (RuntimeException unavailable) {
            org.telegram.messenger.FileLog.e(unavailable);
        }
    }

    private void refreshRestrictions() {
        if (notificationSettings == null) return;
        Context c = notificationSettings.getContext();
        int sdk = android.os.Build.VERSION.SDK_INT;
        android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        android.os.PowerManager pm = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
        notificationSettings.setVisibility(androidx.core.app.NotificationManagerCompat.from(c).areNotificationsEnabled()
                ? View.GONE : View.VISIBLE);
        backgroundSettings.setVisibility(sdk >= 28 && am != null && am.isBackgroundRestricted()
                ? View.VISIBLE : View.GONE);
        batterySettings.setVisibility(sdk >= 23 && pm != null && !pm.isIgnoringBatteryOptimizations(c.getPackageName())
                ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshRestrictions();
        refreshMood();
    }
}

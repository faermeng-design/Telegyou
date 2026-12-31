package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import java.util.WeakHashMap;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.voip.VoIPService;
import static org.telegram.messenger.AndroidUtilities.dp;

/** UI-thread state. Each projection starts protected, even in the same call. */
public final class TelegyouSharePrivacy {
    private static final WeakHashMap<TextView, Boolean> controls = new WeakHashMap<>();
    private static VoIPService owner;
    private static boolean hidden;

    public static void begin(VoIPService service) {
        if (owner == service) return;
        owner = service;
        hidden = true;
        refresh();
    }

    public static void end(VoIPService service) {
        AndroidUtilities.runOnUIThread(() -> {
            if (owner != service) return;
            owner = null;
            hidden = false;
            refresh();
        });
    }

    public static boolean protectedWindow() {
        return owner != null && hidden;
    }

    private static void refresh() {
        if (LaunchActivity.instance != null) LaunchActivity.instance.refreshTelegyouCapturePolicy();
        for (TextView v : controls.keySet()) render(v);
    }

    private static void render(TextView v) {
        v.setVisibility(owner == null ? View.GONE : View.VISIBLE);
        boolean compact = Boolean.TRUE.equals(controls.get(v));
        String label = hidden ? "Telegyou скрыт" : "Telegyou виден";
        v.setText(compact ? (hidden ? "◉" : "◎") : label);
        v.setContentDescription(hidden ? "Показать Telegyou в трансляции" : "Скрыть Telegyou в трансляции");
        v.setSelected(hidden);
        v.setTextColor(hidden ? 0xff381e72 : 0xffeaddff);
        v.setBackground(TelegyouUi.round(hidden ? 0xffd0bcff : 0xff4f378b,20));
    }

    public static View button(Context context, boolean compact) {
        TextView v = new TextView(context);
        controls.put(v,compact);
        v.setGravity(Gravity.CENTER);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setTextSize(compact ? 22 : 13);
        if (!compact) v.setPadding(dp(14),0,dp(14),0);
        v.setOnClickListener(view -> {
            if (owner == null || owner != VoIPService.getSharedInstance()) return;
            hidden = !hidden;
            refresh();
            view.animate().cancel();
            view.setScaleX(.93f);
            view.setScaleY(.93f);
            view.animate().scaleX(1).scaleY(1).setDuration(200).start();
            Toast.makeText(context,hidden ? "Главное окно скрыто от зрителей" : "Защита трансляции отключена",Toast.LENGTH_SHORT).show();
        });
        render(v);
        return v;
    }
}

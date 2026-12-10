package org.telegram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.TelegyouLang;

/** Lightweight editor for screen-pinned user garlands. */
public class TelegyouGarlandEditorFragment extends TelegyouPage {
    private int selected = -1;
    private TextView selectionInfo;
    private Preview preview;

    @Override
    protected String pageTitle() { return TelegyouLang.t("Мои гирлянды"); }

    @Override
    protected void build(Context context, LinearLayout list) {
        selected = Math.min(selected, org.telegram.ui.TelegyouGarland.customWireCount() - 1);
        if (selected < 0 && org.telegram.ui.TelegyouGarland.customWireCount() > 0) selected = 0;
        list.addView(TelegyouUi.note(context, TelegyouLang.t("Добавьте гирлянду кнопкой +. Перетаскивайте крайние лампы, чтобы растянуть провод, или тяните середину, чтобы переместить его. Положение сохраняется относительно экрана.")));

        LinearLayout editor = TelegyouUi.card(context);
        preview = new Preview(context);
        preview.setContentDescription(TelegyouLang.t("Область размещения гирлянды. Перетаскивайте её лампы."));
        editor.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegyouUi.dp(300)));
        list.addView(editor, TelegyouUi.matchWrap());

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.CENTER);
        TextView add = action(context, "+", TelegyouLang.t("Добавить гирлянду"));
        TextView remove = action(context, "🗑", TelegyouLang.t("Удалить выбранную гирлянду"));
        TextView color = action(context, "●", TelegyouLang.t("Изменить цвет выбранной гирлянды"));
        actions.addView(add, actionLp());
        actions.addView(remove, actionLp());
        actions.addView(color, actionLp());
        add.setOnClickListener(v -> {
            int n = org.telegram.ui.TelegyouGarland.addCustomWire();
            if (n >= 0) selected = n;
            rebuild();
        });
        remove.setOnClickListener(v -> {
            org.telegram.ui.TelegyouGarland.removeCustomWire(selected);
            selected = Math.min(selected, org.telegram.ui.TelegyouGarland.customWireCount() - 1);
            rebuild();
        });
        color.setOnClickListener(v -> {
            float[] wire = org.telegram.ui.TelegyouGarland.customWire(selected);
            if (wire != null) {
                int slot = ((int) wire[4] + 1) % 3;
                org.telegram.ui.TelegyouGarland.updateCustomWireAnchored(selected, wire[0], wire[1], wire[2], wire[3], slot, org.telegram.ui.TelegyouGarland.customWireDialogId(selected), true);
                if (preview != null) preview.invalidate();
                updateInfo();
            }
        });
        list.addView(actions, TelegyouUi.matchWrap());

        LinearLayout pinCard = TelegyouUi.card(context);
        pinCard.addView(TelegyouUi.arrowRow(context, TelegyouLang.t("Закрепить на экране"), TelegyouLang.t("Экран"), new TelegyouUi.OnClick() {
            @Override public void run() {
                org.telegram.ui.TelegyouGarland.anchorCustomWireToScreen(selected);
                if (preview != null) preview.invalidate();
                updateInfo();
            }
        }));
        pinCard.addView(TelegyouUi.divider(context));
        pinCard.addView(TelegyouUi.arrowRow(context, TelegyouLang.t("Привязать к последнему чату"), "", new TelegyouUi.OnClick() {
            @Override public void run() {
                if (!org.telegram.ui.TelegyouGarland.anchorCustomWireToLastChat(selected)) {
                    android.widget.Toast.makeText(context, TelegyouLang.t("Сначала откройте чат, который нужно выбрать"), android.widget.Toast.LENGTH_LONG).show();
                }
                if (preview != null) preview.invalidate();
                updateInfo();
            }
        }));
        list.addView(pinCard);
        selectionInfo = TelegyouUi.text(context, "", 13, 0xBFFFFFFF, false);
        selectionInfo.setPadding(TelegyouUi.dp(18), TelegyouUi.dp(10), TelegyouUi.dp(18), TelegyouUi.dp(16));
        list.addView(selectionInfo);
        updateInfo();
        list.addView(TelegyouKit.button(context, TelegyouLang.t("Готово"), false, this::finishFragment));
    }

    private void updateInfo() {
        if (selectionInfo == null) return;
        float[] wire = org.telegram.ui.TelegyouGarland.customWire(selected);
        selectionInfo.setText(wire == null
                ? TelegyouLang.t("Нажмите +, чтобы добавить гирлянду")
                : TelegyouLang.t("Выбрана гирлянда") + " " + (selected + 1) + " · " + TelegyouLang.t("цвет") + " " + (((int) wire[4]) + 1)
                + (org.telegram.ui.TelegyouGarland.customWireDialogId(selected) == 0 ? " · " + TelegyouLang.t("экран") : " · " + TelegyouLang.t("привязана к чату") + " " + org.telegram.ui.TelegyouGarland.customWireDialogId(selected)));
    }

    private TextView action(Context c, String text, String description) {
        TextView view = TelegyouUi.text(c, text, 26, Color.WHITE, true);
        view.setGravity(android.view.Gravity.CENTER);
        view.setContentDescription(description);
        view.setBackground(TelegyouUi.glass(22));
        return view;
    }

    private LinearLayout.LayoutParams actionLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, TelegyouUi.dp(54), 1f);
        p.leftMargin = TelegyouUi.dp(5);
        p.rightMargin = TelegyouUi.dp(5);
        return p;
    }

    private final class Preview extends View {
        private final Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downX, downY;
        private float[] origin;
        private int dragMode;

        Preview(Context context) { super(context); setClickable(true); handle.setStyle(Paint.Style.FILL); }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawColor(0x182A3140);
            org.telegram.ui.TelegyouGarland.drawCustomWires(canvas, getWidth(), getHeight(), true);
            float[] wire = org.telegram.ui.TelegyouGarland.customWire(selected);
            if (wire == null) return;
            handle.setColor(0xFFFFFFFF);
            float r = AndroidUtilities.dp(7);
            canvas.drawCircle(wire[0] * getWidth(), wire[1] * getHeight(), r, handle);
            canvas.drawCircle(wire[2] * getWidth(), wire[3] * getHeight(), r, handle);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float[] wire = org.telegram.ui.TelegyouGarland.customWire(selected);
            if (wire == null) return false;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                downX = event.getX(); downY = event.getY();
                origin = wire;
                float d1 = distance(downX, downY, wire[0] * getWidth(), wire[1] * getHeight());
                float d2 = distance(downX, downY, wire[2] * getWidth(), wire[3] * getHeight());
                float touch = AndroidUtilities.dp(28);
                if (d1 < touch || d2 < touch) dragMode = d1 <= d2 ? 1 : 2;
                else dragMode = 3;
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE && origin != null) {
                float dx = (event.getX() - downX) / Math.max(1, getWidth());
                float dy = (event.getY() - downY) / Math.max(1, getHeight());
                float x1 = origin[0], y1 = origin[1], x2 = origin[2], y2 = origin[3];
                if (dragMode == 1) { x1 += dx; y1 += dy; }
                else if (dragMode == 2) { x2 += dx; y2 += dy; }
                else { x1 += dx; y1 += dy; x2 += dx; y2 += dy; }
                org.telegram.ui.TelegyouGarland.updateCustomWireAnchored(selected, x1, y1, x2, y2, (int) origin[4], org.telegram.ui.TelegyouGarland.customWireDialogId(selected), false);
                invalidate();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                float[] current = org.telegram.ui.TelegyouGarland.customWire(selected);
                if (current != null) org.telegram.ui.TelegyouGarland.updateCustomWireAnchored(selected, current[0], current[1], current[2], current[3], (int) current[4], org.telegram.ui.TelegyouGarland.customWireDialogId(selected), true);
                origin = null;
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                origin = null;
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            return true;
        }

        private float distance(float x1, float y1, float x2, float y2) {
            float dx = x1 - x2, dy = y1 - y2;
            return (float) Math.sqrt(dx * dx + dy * dy);
        }
    }
}

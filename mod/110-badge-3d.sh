#!/bin/bash
set -e
python3 - <<'PY'
import re
import shutil
import sys
from pathlib import Path

sys.path.insert(0, "mod")
from _ascii import install, to_ascii

base = Path("TMessagesProj/src/main/java/org/telegram")
ui = base / "ui"
msg = base / "messenger"

# 1. Install 3D badge components and updated edge client
# (TelegyouInventoryFragment.java is installed in mod/080 and patched by mod/104, mod/107, mod/108)
for cls in (
    "TelegyouEdgeClient.java",
    "TelegyouPersonalGoal.java",
    "TelegyouBadgeModelConfig.java",
    "TelegyouBadgeModelRepository.java",
    "TelegyouBadge3DRenderer.java",
    "TelegyouBadge3DDialog.java",
):
    install(cls, str(ui) + "/")

p_inv = ui / "TelegyouInventoryFragment.java"
if p_inv.exists():
    inv_s = p_inv.read_text(encoding="utf-8")
    if "TelegyouBadgeModelConfig.supports3D" not in inv_s:
        old_det = '''        View.OnClickListener details = v -> new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                .setTitle(badge.optString("display_name", badge.optString("name", "\\u0411\\u0435\\u0439\\u0434\\u0436")))
                .setMessage(description)
                .setPositiveButton("\\u041f\\u043e\\u043d\\u044f\\u0442\\u043d\\u043e", null)
                .show();'''
        new_det = to_ascii('''        final String badgeKey = badge.optString("name", "");
        final String badgeTitle = badge.optString("display_name", badgeKey.isEmpty() ? "Бейдж" : badgeKey);
        View.OnClickListener details = v -> {
            if (TelegyouBadgeModelConfig.supports3D(badgeKey, badgeId)) {
                TelegyouBadge3DDialog.open(
                        getParentActivity(),
                        TelegyouInventoryFragment.this,
                        badgeKey,
                        badgeId,
                        badgeTitle,
                        description,
                        badge);
                return;
            }
            new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                    .setTitle(badgeTitle)
                    .setMessage(description)
                    .setPositiveButton("Понятно", null)
                    .show();
        };''')
        if old_det in inv_s:
            inv_s = inv_s.replace(old_det, new_det, 1)
            p_inv.write_text(to_ascii(inv_s), encoding="ascii")

# 2. Bundle local offline model-viewer 4.0.0 and HTML shell into APK assets (no Base64 GLB in APK)
assets_src = Path("mod/assets/badge3d")
assets_dst = Path("TMessagesProj/src/main/assets/telegyou/badge3d")
assets_dst.mkdir(parents=True, exist_ok=True)
badge_assets = Path("cloudflare/public/static/badges")
drawable = Path("TMessagesProj/src/main/res/drawable-nodpi")
drawable.mkdir(exist_ok=True, parents=True)
for key in ("end_2026", "developer", "iconartist", "iconartist2", "owner", "tester", "mainchannel"):
    shutil.copyfile(badge_assets / (key + ".png"), drawable / ("telegyou_badge_" + key + ".png"))
shutil.copyfile(badge_assets / "million_messages.png", drawable / "telegyou_million_messages.png")
for model in ("million_messages_v1.glb", "owner_v1.glb", "official_v1.glb", "developer_v1.glb", "end_2026_v1.glb"):
    shutil.copyfile(badge_assets / "models" / model, assets_dst / model)
for asset_name in ("model-viewer.min.js", "badge3d.html"):
    src_file = assets_src / asset_name
    if not src_file.is_file():
        raise SystemExit(f"Missing 3D badge asset: {src_file}")
    shutil.copyfile(src_file, assets_dst / asset_name)

# 3. Upgrade BadgeManager hit-testing & showInfo so tapping a supported badge in any profile
# opens TelegyouBadge3DDialog, while all other badges preserve the existing bottom bubble.
p_bm = msg / "BadgeManager.java"
bm = p_bm.read_text(encoding="utf-8")

if "telegyou:badge3d-dispatch" not in bm:
    hit_pat = re.compile(
        r"(?ms)^    (?:/\*\*[^\n]*\*/\s*)?public static boolean hitBadge\(long userId, CharSequence text, Paint paint, float x, int paddingLeft\) \{.*?^    \}"
    )
    hit_new = '''    /** The profile badge tap target resolves rendered ImageSpan bounds and zero-width badge tags accurately. */
    public static boolean hitBadge(long userId, CharSequence text, Paint paint, float x, int paddingLeft) { // telegyou:badge3d-dispatch
        try {
            if (text == null || paint == null) return false;
            String badge = resolveTappedBadgeKey(userId, text);
            if (badge == null || badge.isEmpty()) return false;
            float tol = AndroidUtilities.dp(24);
            if (text instanceof Spanned) {
                Spanned sp = (Spanned) text;
                DynamicDrawableSpan[] spans = sp.getSpans(0, sp.length(), DynamicDrawableSpan.class);
                if (spans != null && spans.length > 0) {
                    DynamicDrawableSpan lastSpan = spans[spans.length - 1];
                    int s0 = sp.getSpanStart(lastSpan);
                    int s1 = sp.getSpanEnd(lastSpan);
                    if (s0 >= 0 && s1 > s0) {
                        float x0 = paddingLeft + paint.measureText(text, 0, s0);
                        int spanW = lastSpan.getSize(paint, text, s0, s1, null);
                        float x1 = x0 + Math.max(spanW, AndroidUtilities.dp(18));
                        if (x >= x0 - tol && x <= x1 + tol) {
                            return true;
                        }
                    }
                }
            }
            String icon = userId > 0 ? serverProfileEmojis.get(userId) : null;
            if (icon == null || icon.isEmpty()) icon = iconOf(badge);
            String str = text.toString();
            String target = String.valueOf(MARK);
            int start = str.lastIndexOf(target);
            if (start < 0 && icon != null && !icon.isEmpty()) {
                target = icon;
                start = str.lastIndexOf(target);
            }
            if (start < 0) return false;
            int end = start + target.length();
            float x0 = paddingLeft + paint.measureText(str, 0, start);
            float x1 = paddingLeft + paint.measureText(str, 0, end);
            return x >= x0 - tol && x <= x1 + tol;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hitBadgeInTextView(long userId, android.widget.TextView tv, android.view.MotionEvent ev) {
        try {
            if (tv == null || ev == null) return false;
            CharSequence text = tv.getText();
            if (text == null || text.length() == 0) return false;
            String badge = resolveTappedBadgeKey(userId, text);
            if (badge == null || badge.isEmpty()) return false;
            android.text.Layout layout = tv.getLayout();
            if (layout == null || layout.getLineCount() == 0) {
                return hitBadge(userId, text, tv.getPaint(), ev.getX(), tv.getTotalPaddingLeft());
            }
            int targetStart = -1;
            int targetEnd = -1;
            if (text instanceof Spanned) {
                Spanned sp = (Spanned) text;
                DynamicDrawableSpan[] spans = sp.getSpans(0, sp.length(), DynamicDrawableSpan.class);
                if (spans != null && spans.length > 0) {
                    DynamicDrawableSpan lastSpan = spans[spans.length - 1];
                    targetStart = sp.getSpanStart(lastSpan);
                    targetEnd = sp.getSpanEnd(lastSpan);
                }
            }
            if (targetStart < 0) {
                String str = text.toString();
                int mIdx = str.lastIndexOf(MARK);
                if (mIdx >= 0) {
                    targetStart = Math.max(0, mIdx - 9);
                    targetEnd = mIdx + 1;
                } else {
                    String icon = userId > 0 ? serverProfileEmojis.get(userId) : null;
                    if (icon == null || icon.isEmpty()) icon = iconOf(badge);
                    if (icon != null && !icon.isEmpty()) {
                        int iIdx = str.lastIndexOf(icon);
                        if (iIdx >= 0) {
                            targetStart = iIdx;
                            targetEnd = iIdx + icon.length();
                        }
                    }
                }
            }
            if (targetStart < 0 || targetEnd <= targetStart) return false;
            float hx0 = layout.getPrimaryHorizontal(Math.min(targetStart, text.length()));
            float hx1 = layout.getPrimaryHorizontal(Math.min(targetEnd, text.length()));
            float left = tv.getTotalPaddingLeft() - tv.getScrollX() + Math.min(hx0, hx1);
            float right = tv.getTotalPaddingLeft() - tv.getScrollX() + Math.max(hx0, hx1);
            if (right - left < AndroidUtilities.dp(20)) {
                right = left + AndroidUtilities.dp(24);
            }
            float tol = AndroidUtilities.dp(22);
            float tx = ev.getX();
            float ty = ev.getY();
            return tx >= left - tol && tx <= right + tol && ty >= -tol && ty <= tv.getHeight() + tol;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String resolveTappedBadgeKey(long userId, CharSequence renderedText) {
        String badge = null;
        if (userId > 0) {
            badge = serverProfileBadges.get(userId);
        }
        if (badge == null && userId != 0) {
            badge = badgeOf(userId);
        }
        if ((badge == null || badge.isEmpty()) && renderedText != null) {
            int mIdx = TextUtils.indexOf(renderedText, MARK);
            if (mIdx >= 8) {
                badge = badgeFromTag(renderedText, mIdx);
            }
        }
        return badge;
    }'''
    bm, n_hit = hit_pat.subn(hit_new, bm, count=1)
    if n_hit != 1:
        raise SystemExit("BadgeManager hitBadge anchor missing")

    show_pat = re.compile(
        r"(?ms)^    (?:/\*\*[^\n]*\*/\s*)?public static void showInfo\(Context ctx, long userId\) \{.*?^    \}"
    )
    show_new = '''    public static void showInfo(Context ctx, long userId) {
        showInfo(ctx, null, userId, null);
    }

    /** Opens interactive 3D badge dialog for 3D-enabled badges (Beta Tester), or the standard bottom bubble for others. */
    public static void showInfo(Context ctx, org.telegram.ui.ActionBar.BaseFragment hostFragment, long userId, CharSequence renderedText) {
        try {
            String badge = resolveTappedBadgeKey(userId, renderedText);
            if (badge == null || badge.isEmpty()) {
                return;
            }
            String label = userId > 0 ? serverProfileLabels.get(userId) : null;
            if (label == null || label.isEmpty()) {
                label = labelOf(badge);
            }
            String info = userId > 0 ? serverProfileDescriptions.get(userId) : null;
            if (info == null || info.isEmpty()) {
                info = infoOf(badge);
            }
            if (org.telegram.ui.TelegyouBadgeModelConfig.supports3D(badge, -1L)) {
                org.telegram.ui.TelegyouBadge3DDialog.open(ctx, hostFragment, badge, -1L, label, info, null);
                return;
            }
            if (info == null || info.length() == 0) {
                return;
            }
            Context c = ctx;
            while (c instanceof android.content.ContextWrapper && !(c instanceof android.app.Activity)) {
                c = ((android.content.ContextWrapper) c).getBaseContext();
            }
            if (!(c instanceof android.app.Activity)) {
                return;
            }
            final android.app.Activity activity = (android.app.Activity) c;
            final android.view.ViewGroup root = (android.view.ViewGroup) activity.findViewById(android.R.id.content);
            if (root == null) {
                return;
            }
            android.view.View previous = root.findViewWithTag("telegyou_bubble");
            if (previous != null) {
                previous.animate().cancel();
                root.removeView(previous);
            }
            final android.widget.LinearLayout bubble = new android.widget.LinearLayout(activity);
            bubble.setTag("telegyou_bubble");
            bubble.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            bubble.setGravity(android.view.Gravity.CENTER_VERTICAL);
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setColor(0xEE2B2B30);
            bg.setCornerRadius(AndroidUtilities.dp(20));
            bubble.setBackground(bg);
            bubble.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(18), AndroidUtilities.dp(10));
            Bitmap bmp = (images.containsKey(badge) || svgImages.containsKey(badge)) ? bitmapOf(badge) : null;
            if (bmp != null) {
                android.widget.ImageView icon = new android.widget.ImageView(activity);
                icon.setImageBitmap(bmp);
                bubble.addView(icon, new android.widget.LinearLayout.LayoutParams(AndroidUtilities.dp(32), AndroidUtilities.dp(32)));
            } else {
                android.widget.TextView emoji = new android.widget.TextView(activity);
                emoji.setText(iconOf(badge));
                emoji.setTextSize(24);
                bubble.addView(emoji);
            }
            android.widget.TextView text = new android.widget.TextView(activity);
            text.setText(info);
            text.setTextColor(0xFFFFFFFF);
            text.setTextSize(15);
            text.setMaxLines(3);
            android.widget.LinearLayout.LayoutParams tp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.leftMargin = AndroidUtilities.dp(12);
            bubble.addView(text, tp);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
            lp.bottomMargin = AndroidUtilities.dp(96);
            lp.leftMargin = AndroidUtilities.dp(16);
            lp.rightMargin = AndroidUtilities.dp(16);
            root.addView(bubble, lp);
            final float offset = AndroidUtilities.dp(220);
            bubble.setTranslationY(offset);
            bubble.setAlpha(0f);
            bubble.animate().translationY(0f).alpha(1f).setDuration(250).start();
            bubble.postDelayed(new Runnable() {
                @Override
                public void run() {
                    bubble.animate().translationY(offset).alpha(0f).setDuration(250).withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (bubble.getParent() == root) {
                                root.removeView(bubble);
                            }
                        }
                    }).start();
                }
            }, 2250);
        } catch (Throwable ignored) {
        }
    }'''
    bm, n_show = show_pat.subn(show_new, bm, count=1)
    if n_show != 1:
        raise SystemExit("BadgeManager showInfo anchor missing")
    p_bm.write_text(to_ascii(bm), encoding="ascii")

# 4. ProfileActivity: pass ProfileActivity.this and rendered nameTextView text into BadgeManager.showInfo
p_prof = ui / "ProfileActivity.java"
if p_prof.exists():
    ps = p_prof.read_text(encoding="utf-8")
    old_call_chat = "org.telegram.messenger.BadgeManager.showInfo(telegyouView.getContext(), userId != 0 ? userId : -chatId);"
    old_call_user = "org.telegram.messenger.BadgeManager.showInfo(telegyouView.getContext(), userId);"
    new_call = "org.telegram.messenger.BadgeManager.showInfo(telegyouView.getContext(), ProfileActivity.this, userId != 0 ? userId : -chatId, nameTextView.getText());"
    if new_call not in ps:
        if old_call_chat in ps:
            ps = ps.replace(old_call_chat, new_call, 1)
        elif old_call_user in ps:
            ps = ps.replace(old_call_user, new_call, 1)
        else:
            raise SystemExit("ProfileActivity BadgeManager.showInfo anchor missing")
        p_prof.write_text(ps, encoding="utf-8")

# 5. SettingsActivity: allow tapping the equipped badge on the user's own profile titleView header
p_set = ui / "SettingsActivity.java"
if p_set.exists():
    st = p_set.read_text(encoding="utf-8")
    if "hitBadgeInTextView(" not in st:
        anchor = "        titleView.setEllipsize(TextUtils.TruncateAt.END);"
        hook = anchor + '''
        titleView.setOnTouchListener(new android.view.View.OnTouchListener() { // telegyou:settings-badge3d-tap
            private boolean telegyouBadgeDown;
            @Override
            public boolean onTouch(android.view.View v, android.view.MotionEvent ev) {
                long selfId = getUserConfig().getClientUserId();
                int action = ev.getActionMasked();
                if (action == android.view.MotionEvent.ACTION_DOWN) {
                    telegyouBadgeDown = org.telegram.messenger.BadgeManager.hitBadgeInTextView(selfId, titleView, ev);
                    return telegyouBadgeDown;
                }
                if (telegyouBadgeDown) {
                    if (action == android.view.MotionEvent.ACTION_UP) {
                        org.telegram.messenger.BadgeManager.showInfo(v.getContext(), SettingsActivity.this, selfId, titleView.getText());
                    }
                    if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                        telegyouBadgeDown = false;
                    }
                    return true;
                }
                return false;
            }
        });'''
        if st.count(anchor) != 1:
            raise SystemExit("SettingsActivity titleView anchor missing")
        st = st.replace(anchor, hook, 1)
        p_set.write_text(st, encoding="utf-8")

print("mod/110-badge-3d: interactive 3D badges installed successfully")
PY

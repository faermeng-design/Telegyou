#!/bin/bash
# Apply only after Telegram, plugins and mod screens have been materialized.
set -e
python3 - <<'PY'
import json, re, sys
from pathlib import Path
sys.path.insert(0, "mod")
from _ascii import install
from material_shapes import generate

ui = Path("TMessagesProj/src/main/java/org/telegram/ui")
generate(ui.parent / "messenger")
install("TelegyouSlider.java", str(ui) + "/")
icons = json.loads(Path("mod/assets/m3-icons.json").read_text())
constants = ["package org.telegram.ui;", "", "public final class TelegyouM3Icons {", "    private TelegyouM3Icons() {}"]
for name, path in icons.items():
    if not re.fullmatch("[a-z_]+", name) or not re.fullmatch("M[MLCQZ0-9., -]+", path):
        raise SystemExit(f"Invalid SVG path or key: {name}")
    constants.append(f'    public static final String {name.upper()} = "{path}";')
(ui / 'TelegyouM3Icons.java').write_text('\n'.join(constants + ['}', '']), encoding="ascii")

def patch(file, marker, edits, start=None):
    p = ui / file
    text = p.read_text(encoding="utf-8")
    if marker in text:
        return
    idx = text.index(start) if start else 0
    body = text[idx:]
    for old,new,n in edits:
        if body.count(old) != n:
            raise SystemExit(f'M3: {file}: expected {n} copies of {old[:55]}, found {body.count(old)}')
        body = body.replace(old, new)
    assert marker in body
    p.write_text(text[:idx]+body, encoding='utf-8')
    print("M3:",file,len(edits),"changes")

aliases = dict(BACK="arrow_back", EYE="visibility", TRASH="delete", GHOST="visibility_off",
    PALETTE="palette", ARCHIVE="archive", CHEV="chevron_right", CHECK="check", DASH="grid_view",
    SEND="send", PLUGIN="apps", STAR="star")
src = (ui/"TelegyouUi.java").read_text()
for name, icon in aliases.items():
    src, count = re.subn(r'(public static final String '+name+r' = )"[^"]+";',
                         r'\1TelegyouM3Icons.'+icon.upper()+';',src)
    if count != 1 and 'String '+name+' = TelegyouM3Icons.' not in src:
        raise SystemExit("Missing native path "+name)
(ui/"TelegyouUi.java").write_text(src)

m3 = "org.telegram.messenger.TelegyouExpressive"
patch("SettingsActivity.java", "tgIconSurface", [
    ("private final ImageView iconView;", """private final ImageView iconView;
        private final android.graphics.drawable.GradientDrawable tgIconSurface =
                new android.graphics.drawable.GradientDrawable();""", 1),
    ("iconLayout = new FrameLayout(context);", f"""final boolean expressive = {m3}.design();
            final int iconSize = expressive ? (mini ? 32 : 40) : 28;
            iconLayout = new FrameLayout(context);
            tgIconSurface.setCornerRadius(dp(mini ? 11 : 15));""", 1),
    ("addView(iconLayout, LayoutHelper.createLinear(28, 28,", "addView(iconLayout, LayoutHelper.createLinear(iconSize, iconSize,", 2),
    ("titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);", """titleView.setTextSize(expressive ? TypedValue.COMPLEX_UNIT_SP : TypedValue.COMPLEX_UNIT_DIP, 16);
            if (expressive) titleView.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));""",1),
    ("subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);", "subtitleView.setTextSize(expressive ? TypedValue.COMPLEX_UNIT_SP : TypedValue.COMPLEX_UNIT_DIP, expressive ? 14 : 13);",1),
    ("iconBackground.setDrawBorder(hasBackground",f"""if ({m3}.design() && hasBackground) {{
                boolean dark = resourcesProvider != null ? resourcesProvider.isDark() : Theme.isCurrentThemeDark();
                tgIconSurface.setColor({m3}.primaryContainer(dark));
                iconLayout.setBackground(tgIconSurface);
                iconView.setColorFilter({m3}.onSurface(dark), android.graphics.PorterDuff.Mode.SRC_IN);
            }} else {{
                iconLayout.setBackground(iconBackground);
                iconView.clearColorFilter();
            }}
            iconBackground.setDrawBorder(hasBackground""",1),
    ("""            super.onMeasure(
                MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(dp(mini ? 44 : twoLines ? 60 : 50), MeasureSpec.EXACTLY)
            );""", f"""            if ({m3}.design()) {{
                setMinimumHeight(dp(mini ? 48 : twoLines ? 76 : 64));
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                return;
            }}
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(mini ? 44 : twoLines ? 60 : 50), MeasureSpec.EXACTLY));""",1)
], "public static class SettingCell extends LinearLayout")

patch("Components/RecyclerListView.java", "tgSectionColor", [
    ("sectionBackgroundPaint.setColor(multAlpha(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider), alpha));",
     f"""int tgSectionColor = {m3}.design()
                ? {m3}.surfaceContainer(resourcesProvider != null ? resourcesProvider.isDark() : Theme.isCurrentThemeDark())
                : Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        sectionBackgroundPaint.setColor(multAlpha(tgSectionColor, alpha));""",1)])
patch("Components/ChatAvatarContainer.java", "tgMaterialTitle", [
    ("titleTextView.setTextSize(18);",f"""boolean tgMaterialTitle = {m3}.design();
        titleTextView.setTextSize(tgMaterialTitle ? 19 : 18);""",1),
    ("titleTextView.setTypeface(AndroidUtilities.bold());",'titleTextView.setTypeface(tgMaterialTitle ? android.graphics.Typeface.create("sans-serif-medium", 0) : AndroidUtilities.bold());',1),
    ("titleTextView.setTextSizePx(dp(17.5f));", f"titleTextView.setTextSizePx(dp({m3}.design() ? 18f : 17.5f));",1),
    ("titleTextLargerCopyView.setTypeface(AndroidUtilities.bold());",f'titleTextLargerCopyView.setTypeface({m3}.design() ? android.graphics.Typeface.create("sans-serif-medium", 0) : AndroidUtilities.bold());',1),
    ("titleTextLargerCopyView.setTextSizePx(dp(glassMode ? 17.5f : 18));",f"titleTextLargerCopyView.setTextSizePx(dp({m3}.design() ? (glassMode ? 18 : 19) : (glassMode ? 17.5f : 18)));",1)])
patch("Components/FragmentSearchField.java", "tgSearchSize", [
    ("editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);", f"""int tgSearchSize = {m3}.design() ? 16 : 15;
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, tgSearchSize);""",1)])
PY

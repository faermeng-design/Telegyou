#!/bin/bash
# Telegyou: стиль чата Material 3 Expressive — пузыри 22dp, тональный фон, шапка, поле ввода.
set -e
python3 - <<'PY'
import os
B = "TMessagesProj/src/main/java/org/telegram/"

def patch(path, old, new, what, count=1):
    s = open(path, encoding="utf-8").read()
    if new in s:
        print("chat: уже сделано:", what)
        return
    if old not in s:
        raise SystemExit("Telegyou chat: не найдено место: " + what)
    s = s.replace(old, new, count)
    open(path, "w", encoding="utf-8").write(s)
    print("chat: сделано:", what)

# ---- 1. MessageDrawable: M3 применяется через TelegyouColors.override
# (ключи key_chat_inBubble/outBubble/*Shadow остаются в overrideKeys), а цвета
# тем чата берутся из ResourcesProvider — исходный getColor не заменяем,
# иначе «тема не меняется».
p = B + "ui/ActionBar/MessageDrawable.java"

# 1d) M3 asymmetrical corner geometry (22dp outer, 6dp grouped inner)
s_md = open(p, encoding="utf-8").read()
if "TelegyouExpressive.bubbleRadiusDp()" not in s_md:
    s_md = s_md.replace("dp(Math.min(6, SharedConfig.bubbleRadius))", "dp(Math.min(6, org.telegram.messenger.TelegyouExpressive.bubbleRadiusDp()))")
    s_md = s_md.replace("dp(SharedConfig.bubbleRadius)", "dp(org.telegram.messenger.TelegyouExpressive.bubbleRadiusDp())")
    open(p, "w", encoding="utf-8").write(s_md)
    print("chat: сделано: M3 радиус пузырей 22dp")

# ---- 2. BlurredBackgroundProviderImpl: M3 панель ввода и M3 Top App Bar ----
bp = B + "ui/Components/blur3/drawable/color/impl/BlurredBackgroundProviderImpl.java"
patch(bp, '''    public static BlurredBackgroundProvider bottomPanelChatActivity(Theme.ResourcesProvider resourcesProvider) {
        return new BlurredBackgroundProviderBuilder(resourcesProvider)
                .setBackgroundColor((r, isDark) -> {
                    if (!checkBlurEnabled(resourcesProvider)) {
                        return ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_chat_messagePanelBackground, r), 255);
                    }

                    final float alpha = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f;
                    final int colorBg = Theme.getColor(Theme.key_chat_messagePanelBackground, r);
                    return Theme.multAlpha(colorBg, alpha);
                })
                .setStrokeColorTop(0xFFFFFFFF, 0x28FFFFFF)
                .setStrokeColorBottom(0xFFFFFFFF, 0x14FFFFFF)
                .setShadowColor(0x20000000, 0)
                //.setShadowLayer(dpf2(10 / 3f), 0, dpf2(2 / 3f))
                .setStrokeWidth(dpf2(0.5f), dpf2(0.5f))
                .build();
    }''',
'''    public static BlurredBackgroundProvider bottomPanelChatActivity(Theme.ResourcesProvider resourcesProvider) {
        return new BlurredBackgroundProviderBuilder(resourcesProvider)
                .setBackgroundColor((r, isDark) -> {
                    if (org.telegram.messenger.TelegyouExpressive.design()) {
                        return org.telegram.messenger.TelegyouExpressive.inputPanelBg(isDark);
                    }
                    if (!checkBlurEnabled(resourcesProvider)) {
                        return ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_chat_messagePanelBackground, r), 255);
                    }

                    final float alpha = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f;
                    final int colorBg = Theme.getColor(Theme.key_chat_messagePanelBackground, r);
                    return Theme.multAlpha(colorBg, alpha);
                })
                .setStrokeColorTop(
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.inputPanelStroke(false) : 0xFFFFFFFF,
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.inputPanelStroke(true) : 0x28FFFFFF)
                .setStrokeColorBottom(
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.inputPanelStroke(false) : 0xFFFFFFFF,
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.inputPanelStroke(true) : 0x14FFFFFF)
                .setShadowColor(org.telegram.messenger.TelegyouExpressive.design() ? 0 : 0x20000000, 0)
                .setStrokeWidth(dpf2(0.5f), dpf2(0.5f))
                .build();
    }''',
      "M3 input composer panel")

patch(bp, '''                .setBackgroundColor((r, isDark) -> {
                    if (!checkBlurEnabled(resourcesProvider)) {
                        return ColorUtils.setAlphaComponent(Theme.getColor(isDark ?
                            Theme.key_actionBarDefault : Theme.key_chat_topPanelBackground, r), 255);
                    }

                    final float alpha = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f;
                    final int colorBg = Theme.getColor(Theme.key_chat_topPanelBackground, r);
                    return Theme.multAlpha(colorBg, alpha);
                })
                .setStrokeColorTop(0xFFFFFFFF, 0x20FFFFFF)
                .setStrokeColorBottom(0xFFFFFFFF, 0x14FFFFFF)
                .setShadowColor(0x20000000, 0)''',
'''                .setBackgroundColor((r, isDark) -> {
                    if (org.telegram.messenger.TelegyouExpressive.design()) {
                        return org.telegram.messenger.TelegyouExpressive.topPanelBg(isDark);
                    }
                    if (!checkBlurEnabled(resourcesProvider)) {
                        return ColorUtils.setAlphaComponent(Theme.getColor(isDark ?
                            Theme.key_actionBarDefault : Theme.key_chat_topPanelBackground, r), 255);
                    }

                    final float alpha = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f;
                    final int colorBg = Theme.getColor(Theme.key_chat_topPanelBackground, r);
                    return Theme.multAlpha(colorBg, alpha);
                })
                .setStrokeColorTop(
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.topPanelStroke(false) : 0xFFFFFFFF,
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.topPanelStroke(true) : 0x20FFFFFF)
                .setStrokeColorBottom(
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.topPanelStroke(false) : 0xFFFFFFFF,
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.topPanelStroke(true) : 0x14FFFFFF)
                .setShadowColor(org.telegram.messenger.TelegyouExpressive.design() ? 0 : 0x20000000, 0)''',
      "M3 top chat panel")

# ---- 3. ChatActivity: фон чата и шапка НЕ перекрашиваем —
# плоский chatSurface/topPanelBg затирал обои и палитру тем («только чёрный/белый»).

print("Telegyou chat: Material 3 стиль чата подключён")
PY
echo "chat: готово"

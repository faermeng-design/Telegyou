#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path

root = Path('TMessagesProj/src/main/java/org/telegram')
shape = root / 'utils/roundvideo/RoundVideoShapes.java'
camera = root / 'ui/Components/InstantCameraView2.java'
progress = root / 'ui/Components/RoundVideoProgressView.java'
island = root / 'ui/Components/VideoMessageShapeIsland.java'
if not shape.is_file():
    print('round video: Telegram 13.5 shapes are not in this source tree')
else:
    source = camera.read_text()
    # Older Telegyou 13.5 branches already contain the first, color-only M3
    # pass. Upgrade those hooks before applying the current menu implementation.
    old_shape = '''        if (m3RoundStyle) {
            shapeIsland.setColors(org.telegram.ui.TelegyouPalette.muted(),
                    org.telegram.ui.TelegyouPalette.primary());
        } // telegyou:m3-round-shapes'''
    new_shape = '''        if (m3RoundStyle) {
            shapeIsland.setColors(org.telegram.ui.TelegyouPalette.ink(),
                    org.telegram.ui.TelegyouPalette.primary());
            shapeIsland.setM3Style(org.telegram.ui.TelegyouPalette.surface(),
                    org.telegram.ui.TelegyouPalette.onPrimary());
        } // telegyou:m3-round-shapes'''
    source = source.replace(old_shape, new_shape, 1)
    old_motion = '''buttonsLayout.animate().translationX(rowBaseX + shift).setDuration(m3RoundStyle ? 420 : 380)
                        .setInterpolator(m3RoundStyle ? CubicBezierInterpolator.EASE_OUT_QUINT
                                : CubicBezierInterpolator.EASE_OUT_BACK).start(); // telegyou:m3-round-island'''
    original_motion = '''buttonsLayout.animate().translationX(rowBaseX + shift).setDuration(380)
                        .setInterpolator(CubicBezierInterpolator.EASE_OUT_BACK).start();'''
    source = source.replace(old_motion, original_motion, 1)
    source = source.replace('        final float w0 = (float) (2 * Math.PI / (m3RoundStyle ? 0.56f : 0.46f)), z = 1f; // telegyou:m3-round-morph',
                            '        final float w0 = (float) (2 * Math.PI / 0.46f), z = 1f;', 1)
    field = '    private final boolean m3RoundStyle; // telegyou:m3-round-style'
    if field in source and 'private androidx.dynamicanimation.animation.SpringAnimation m3ShapeRowSpring;' not in source:
        source = source.replace(field, field + '\n    private androidx.dynamicanimation.animation.SpringAnimation m3ShapeRowSpring;', 1)
    camera.write_text(source)
    field_anchor = '    public InstantCameraView2(\n'
    if 'telegyou:m3-round-style' not in source:
        if source.count(field_anchor) != 1:
            raise ValueError('Telegram 13.5 camera constructor changed')
        source = source.replace(field_anchor,
                '    private final boolean m3RoundStyle; // telegyou:m3-round-style\n'
                '    private androidx.dynamicanimation.animation.SpringAnimation m3ShapeRowSpring;\n\n' + field_anchor, 1)
        ctor_anchor = '''    ) {
        super(context);
        this.delegate = delegate;'''
        if source.count(ctor_anchor) != 1:
            raise ValueError('Telegram 13.5 camera initialization changed')
        source = source.replace(ctor_anchor, '''    ) {
        super(context);
        m3RoundStyle = org.telegram.messenger.TelegyouExpressive.roundVideoDesign();
        this.delegate = delegate;''', 1)
        camera.write_text(source)
    source = camera.read_text()
    anchor = '''        currentShape = MessagesController.getGlobalMainSettings().getInt("vm_last_shape", 0);
        shapeIsland.setSelected(currentShape);'''
    style = '''        if (org.telegram.messenger.TelegyouExpressive.roundVideoDesign()) {
            shapeIsland.setColors(org.telegram.ui.TelegyouPalette.ink(),
                    org.telegram.ui.TelegyouPalette.primary());
            shapeIsland.setM3Style(org.telegram.ui.TelegyouPalette.surface(),
                    org.telegram.ui.TelegyouPalette.onPrimary());
        } // telegyou:m3-round-shapes
'''
    if 'telegyou:m3-round-shapes' not in source:
        if source.count(anchor) != 1:
            raise ValueError('Telegram 13.5 shape selector changed; review before building')
        camera.write_text(source.replace(anchor, style + anchor, 1))
    source = camera.read_text()
    progress_anchor = '        progressView = new RoundVideoProgressView(context);'
    progress_style = '''        if (org.telegram.messenger.TelegyouExpressive.roundVideoDesign()) {
            progressView.setM3Accent(org.telegram.ui.TelegyouPalette.primary());
        } // telegyou:m3-round-progress
'''
    if 'telegyou:m3-round-progress' not in source:
        if source.count(progress_anchor) != 1:
            raise ValueError('Telegram 13.5 round-video progress setup changed')
        camera.write_text(source.replace(progress_anchor, progress_anchor + '\n' + progress_style, 1))
    source = camera.read_text().replace(
        'if (org.telegram.messenger.TelegyouExpressive.roundVideoDesign()) {',
        'if (m3RoundStyle) {')
    spring_anchor = '        final float w0 = (float) (2 * Math.PI / 0.46f), z = 1f;'
    if 'telegyou:m3-round-morph' not in source:
        if source.count(spring_anchor) != 1:
            raise ValueError('Telegram 13.5 shape morph changed')
        source = source.replace(spring_anchor,
            '        final float w0 = m3RoundStyle ? (float) Math.sqrt(380f) : (float) (2 * Math.PI / 0.46f), z = m3RoundStyle ? 0.8f : 1f; // telegyou:m3-round-morph', 1)
    island_anchor = '''buttonsLayout.animate().translationX(rowBaseX + shift).setDuration(380)
                        .setInterpolator(CubicBezierInterpolator.EASE_OUT_BACK).start();'''
    if 'telegyou:m3-round-island' not in source:
        if source.count(island_anchor) != 1:
            raise ValueError('Telegram 13.5 shape island animation changed')
        source = source.replace(island_anchor, '''if (m3RoundStyle) { // telegyou:m3-round-island
                    if (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) {
                        if (m3ShapeRowSpring != null) m3ShapeRowSpring.cancel();
                        buttonsLayout.setTranslationX(rowBaseX + shift);
                    } else {
                        if (m3ShapeRowSpring == null) {
                            m3ShapeRowSpring = new androidx.dynamicanimation.animation.SpringAnimation(
                                    buttonsLayout, androidx.dynamicanimation.animation.DynamicAnimation.TRANSLATION_X);
                            m3ShapeRowSpring.setSpring(new androidx.dynamicanimation.animation.SpringForce()
                                    .setStiffness(380f).setDampingRatio(0.8f));
                        }
                        m3ShapeRowSpring.animateToFinalPosition(rowBaseX + shift);
                    }
                } else {
                    buttonsLayout.animate().translationX(rowBaseX + shift).setDuration(380)
                            .setInterpolator(CubicBezierInterpolator.EASE_OUT_BACK).start();
                }''', 1)
    detach_anchor = '        setScreenFlashEnabled(false);\n    }\n\n    @Override\n    protected void onWindowVisibilityChanged'
    if 'telegyou:m3-round-detach' not in source:
        if source.count(detach_anchor) != 1:
            raise ValueError('Telegram 13.5 camera detach changed')
        source = source.replace(detach_anchor, '''        if (m3ShapeRowSpring != null) m3ShapeRowSpring.cancel(); // telegyou:m3-round-detach
        setScreenFlashEnabled(false);
    }

    @Override
    protected void onWindowVisibilityChanged''', 1)
    position_anchor = '        buttonsLayout.setTranslationX(rowBaseX + (shapeIsland.isOpen() ? -(dp(VideoMessageShapeIsland.OPEN_DP) - dp(VideoMessageShapeIsland.CLOSED_DP)) : 0));'
    if 'telegyou:m3-round-position' not in source:
        if source.count(position_anchor) != 1:
            raise ValueError('Telegram 13.5 camera row layout changed')
        source = source.replace(position_anchor, '''        float rowTargetX = rowBaseX + (shapeIsland.isOpen() ? -(dp(shapeIsland.getOpenWidthDp()) - dp(VideoMessageShapeIsland.CLOSED_DP)) : 0);
        if (m3ShapeRowSpring != null && m3ShapeRowSpring.isRunning()) m3ShapeRowSpring.animateToFinalPosition(rowTargetX);
        else buttonsLayout.setTranslationX(rowTargetX); // telegyou:m3-round-position''', 1)
    source = source.replace('LayoutHelper.createFrame(VideoMessageShapeIsland.OPEN_DP + 6, ISLAND + 6, Gravity.LEFT | Gravity.TOP)',
            'LayoutHelper.createFrame(shapeIsland.getOpenWidthDp() + 6, ISLAND + 6, Gravity.LEFT | Gravity.TOP)')
    morph_anchor = '''                shapeV[i] += (w0 * w0 * (target[i] - shapeR[i]) - 2f * z * w0 * shapeV[i]) * dt;
                shapeR[i] += shapeV[i] * dt;'''
    if 'telegyou:m3-reduced-motion' not in source:
        if source.count(morph_anchor) != 1:
            raise ValueError('Telegram 13.5 shape morph step changed')
        source = source.replace(morph_anchor, '''                if (m3RoundStyle && android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    shapeR[i] = target[i];
                    shapeV[i] = 0f;
                } else { // telegyou:m3-reduced-motion
                    shapeV[i] += (w0 * w0 * (target[i] - shapeR[i]) - 2f * z * w0 * shapeV[i]) * dt;
                    shapeR[i] += shapeV[i] * dt;
                }''', 1)
    camera.write_text(source)
    # Use flat, tonal surfaces for the control row while keeping Telegram's
    # original glass implementation when the user's M3 switch is off.
    source = camera.read_text()
    background_anchor = '''        // one glass island per button: a mostly opaque fixed surface, a light rim and a hairline'''
    if 'telegyou:m3-round-controls' not in source:
        if source.count(background_anchor) != 1:
            raise ValueError('Telegram 13.5 camera controls changed')
        controls = '''        if (m3RoundStyle) { // telegyou:m3-round-controls
            shapeGlass = null;
            shapeIsland.setGlass(null);
            final int surface = org.telegram.ui.TelegyouPalette.surface();
            final int ripple = ColorUtils.setAlphaComponent(org.telegram.ui.TelegyouPalette.primary(), 52);
            for (View button : new View[]{flashButton, switchCameraButton, dualButton}) {
                android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
                background.setColor(surface);
                background.setCornerRadius(AndroidUtilities.dp(20));
                button.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(ripple), background, null));
            }
            return;
        }
'''
        camera.write_text(source.replace(background_anchor, controls + background_anchor, 1))
    source = camera.read_text()
    icon_anchor = '''        muteImageView = new ImageView(context);'''
    if 'telegyou:m3-round-icons' not in source:
        if source.count(icon_anchor) != 1:
            raise ValueError('Telegram 13.5 camera icons changed')
        source = source.replace(icon_anchor, '''        if (m3RoundStyle) { // telegyou:m3-round-icons
            android.graphics.PorterDuffColorFilter ink = new android.graphics.PorterDuffColorFilter(
                    org.telegram.ui.TelegyouPalette.ink(), android.graphics.PorterDuff.Mode.SRC_IN);
            flashButton.setColorFilter(ink);
            switchCameraButton.setColorFilter(ink);
            dualIcon.setColors(org.telegram.ui.TelegyouPalette.muted(), org.telegram.ui.TelegyouPalette.primary());
            shapeIsland.setContentDescription(org.telegram.messenger.TelegyouLang.t("Форма видеосообщения"));
        }

''' + icon_anchor, 1)
        source = source.replace('flashTint.setColor(0xE6FFD60A);',
                'flashTint.setColor(m3RoundStyle ? org.telegram.ui.TelegyouPalette.tonal() : 0xE6FFD60A);', 1)
        source = source.replace('new PorterDuffColorFilter(0xFF2A2A2A, PorterDuff.Mode.SRC_IN)',
                'new PorterDuffColorFilter(m3RoundStyle ? org.telegram.ui.TelegyouPalette.onTonal() : 0xFF2A2A2A, PorterDuff.Mode.SRC_IN)', 1)
        source = source.replace('flashTintPaint.setColor(0xE6FFD60A);',
                'flashTintPaint.setColor(m3RoundStyle ? org.telegram.ui.TelegyouPalette.tonal() : 0xE6FFD60A);', 1)
        camera.write_text(source)
    source = island.read_text()
    if 'telegyou:m3-shape-menu' not in source:
        anchor = '    private final Runnable closeRunnable = () -> setOpen(false);'
        if source.count(anchor) != 1:
            raise ValueError('Telegram 13.5 shape menu fields changed')
        source = source.replace(anchor, '''    private boolean m3Menu; // telegyou:m3-shape-menu
    private int m3Surface, m3OnAccent;
    private final Runnable closeRunnable = () -> setOpen(false);''', 1)
        anchor = '    public void setListener(Listener listener) {'
        if source.count(anchor) != 1:
            raise ValueError('Telegram 13.5 shape menu API changed')
        source = source.replace(anchor, '''    public void setM3Style(int surface, int onAccent) {
        m3Menu = true;
        m3Surface = surface;
        m3OnAccent = onAccent;
        setClickable(true);
        setFocusable(true);
        invalidate();
    }

    public int getOpenWidthDp() {
        return m3Menu ? 192 : OPEN_DP;
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(closeRunnable);
        super.onDetachedFromWindow();
    }

    @Override
    public boolean performClick() {
        super.performClick();
        setOpen(!open);
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (m3Menu) {
            info.setClassName("android.widget.SeekBar");
            info.setRangeInfo(android.view.accessibility.AccessibilityNodeInfo.RangeInfo.obtain(
                    android.view.accessibility.AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,
                    0, RoundVideoShapes.COUNT - 1, selected));
            info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        }
    }

    @Override
    public boolean performAccessibilityAction(int action, android.os.Bundle arguments) {
        if (m3Menu && (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ||
                action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            int next = Math.max(0, Math.min(RoundVideoShapes.COUNT - 1,
                    selected + (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1)));
            if (next == selected) return false;
            selected = next;
            if (listener != null) listener.onShapeSelected(next);
            sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SELECTED);
            invalidate();
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }

''' + anchor, 1)
        source = source.replace('listener.onOpenChanged(AndroidUtilities.dp(OPEN_DP), open)',
                'listener.onOpenChanged(AndroidUtilities.dp(getOpenWidthDp()), open)', 1)
        source = source.replace('''            if (!open) {
                setOpen(true);
            } else {''', '''            if (!open) {
                performClick();
            } else {''', 1)
        source = source.replace('(AndroidUtilities.dp(OPEN_DP) - AndroidUtilities.dp(CLOSED_DP))',
                '(AndroidUtilities.dp(getOpenWidthDp()) - AndroidUtilities.dp(CLOSED_DP))', 1)
        source = source.replace('final float w0 = (float) (2 * Math.PI / 0.38f), target = open ? 1f : 0f;',
                'final float w0 = m3Menu ? (float) Math.sqrt(380f) : (float) (2 * Math.PI / 0.38f), target = open ? 1f : 0f;', 1)
        source = source.replace('        final boolean moving = Math.abs(openK - target) > 0.001f || Math.abs(openV) > 0.01f;',
                '''        if (m3Menu && android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) {
            openK = target;
            openV = 0f;
        }
        final boolean moving = Math.abs(openK - target) > 0.001f || Math.abs(openV) > 0.01f;''', 1)
        source = source.replace('final float openX = right - width + pad + slot / 2f + (width - pad * 2 - slot) * (RoundVideoShapes.COUNT == 1 ? 0 : (float) i / (RoundVideoShapes.COUNT - 1));',
                'final float openX = m3Menu ? right - width + (i + .5f) * width / RoundVideoShapes.COUNT : right - width + pad + slot / 2f + (width - pad * 2 - slot) * (RoundVideoShapes.COUNT == 1 ? 0 : (float) i / (RoundVideoShapes.COUNT - 1));', 1)
        source = source.replace('final int i = Math.max(0, Math.min(RoundVideoShapes.COUNT - 1, Math.round(rel * (RoundVideoShapes.COUNT - 1))));',
                'final int i = Math.max(0, Math.min(RoundVideoShapes.COUNT - 1, m3Menu ? (int) (((event.getX() - (right - width)) / Math.max(1f, width)) * RoundVideoShapes.COUNT) : Math.round(rel * (RoundVideoShapes.COUNT - 1))));', 1)
        anchor = '        if (glass != null) {'
        if source.count(anchor) != 1:
            raise ValueError('Telegram 13.5 shape menu background changed')
        source = source.replace(anchor, '''        if (m3Menu) {
            fill.setColor(m3Surface);
            canvas.drawRoundRect(right - width, top, right, top + h,
                    AndroidUtilities.dp(20), AndroidUtilities.dp(20), fill);
        } else if (glass != null) {''', 1)
        anchor = '                RoundVideoShapes.outline(path, RoundVideoShapes.profile(i), x, cy, i == RoundVideoShapes.HEXAGON ? glyphR * 0.9f : glyphR);'
        if source.count(anchor) != 1:
            raise ValueError('Telegram 13.5 shape menu drawing changed')
        source = source.replace(anchor, '''                if (m3Menu && isSel && openK > 0.02f) {
                    final float k = Math.max(0f, Math.min(1f, openK));
                    final float radius = AndroidUtilities.dp(15) * k;
                    fill.setColor(accent);
                    fill.setAlpha((int) (255 * k));
                    canvas.drawRoundRect(x - radius, cy - radius, x + radius, cy + radius,
                            radius, radius, fill);
                }
''' + anchor, 1)
        source = source.replace('if (isSel && openK > 0.02f) {', 'if (!m3Menu && isSel && openK > 0.02f) {', 1)
        source = source.replace('fill.setAlpha((int) (255 * openK));', 'fill.setAlpha((int) (255 * Math.max(0f, Math.min(1f, openK))));', 1)
        source = source.replace('stroke.setColor(isSel ? ColorUtils.blendARGB(idle, accent, openK) : idle);',
                'stroke.setColor(isSel ? ColorUtils.blendARGB(idle, m3Menu ? m3OnAccent : accent, Math.max(0f, Math.min(1f, openK))) : idle);', 1)
        source = source.replace('        if (moving) invalidate();', '        if (moving) postInvalidateOnAnimation();', 1)
        island.write_text(source)
    source = progress.read_text()
    color_anchor = '        final int c = ColorUtils.blendARGB(Color.WHITE, Color.BLACK, k);'
    color_style = '''        final int c = ColorUtils.blendARGB(m3 ? m3Accent : Color.WHITE, Color.BLACK, k);'''
    if 'telegyou:m3-arc-color' not in source:
        if source.count(color_anchor) != 1 or source.count('        if (flashK == k) return;') != 1:
            raise ValueError('Telegram 13.5 round-video arc color changed')
        source = source.replace('        if (flashK == k) return;', '        if (flashK == k && !m3Pending) return;\n        m3Pending = false;', 1)
        source = source.replace(color_anchor, color_style + ' // telegyou:m3-arc-color', 1)
        method_anchor = '    /** Returns the paint controlling the whole arc\'s opacity. */'
        method = '''    private boolean m3, m3Pending;
    private int m3Accent;

    public void setM3Accent(int color) {
        m3 = true;
        m3Accent = color;
        m3Pending = true;
        setFlashK(flashK);
    }

'''
        if source.count(method_anchor) != 1:
            raise ValueError('Telegram 13.5 round-video arc API changed')
        progress.write_text(source.replace(method_anchor, method + method_anchor, 1))
    print('round video: Material 3 shape colors applied')
PY

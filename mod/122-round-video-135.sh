#!/bin/bash
set -eu
python3 - <<'PY'
from pathlib import Path

root = Path('TMessagesProj/src/main/java/org/telegram')
shape = root / 'utils/roundvideo/RoundVideoShapes.java'
camera = root / 'ui/Components/InstantCameraView2.java'
progress = root / 'ui/Components/RoundVideoProgressView.java'
if not shape.is_file():
    print('round video: Telegram 13.5 shapes are not in this source tree')
else:
    source = camera.read_text()
    field_anchor = '    public InstantCameraView2(\n'
    if 'telegyou:m3-round-style' not in source:
        if source.count(field_anchor) != 1:
            raise ValueError('Telegram 13.5 camera constructor changed')
        source = source.replace(field_anchor,
                '    private final boolean m3RoundStyle; // telegyou:m3-round-style\n\n' + field_anchor, 1)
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
            shapeIsland.setColors(org.telegram.ui.TelegyouPalette.muted(),
                    org.telegram.ui.TelegyouPalette.primary());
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
            '        final float w0 = (float) (2 * Math.PI / (m3RoundStyle ? 0.56f : 0.46f)), z = 1f; // telegyou:m3-round-morph', 1)
    island_anchor = '''buttonsLayout.animate().translationX(rowBaseX + shift).setDuration(380)
                        .setInterpolator(CubicBezierInterpolator.EASE_OUT_BACK).start();'''
    if 'telegyou:m3-round-island' not in source:
        if source.count(island_anchor) != 1:
            raise ValueError('Telegram 13.5 shape island animation changed')
        source = source.replace(island_anchor, '''buttonsLayout.animate().translationX(rowBaseX + shift).setDuration(m3RoundStyle ? 420 : 380)
                        .setInterpolator(m3RoundStyle ? CubicBezierInterpolator.EASE_OUT_QUINT
                                : CubicBezierInterpolator.EASE_OUT_BACK).start(); // telegyou:m3-round-island''', 1)
    camera.write_text(source)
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

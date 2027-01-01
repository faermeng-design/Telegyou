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

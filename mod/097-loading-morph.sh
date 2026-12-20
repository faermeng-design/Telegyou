#!/bin/bash
# Shape morph for indeterminate progress indicators in the expressive theme.
set -e
python3 - <<'PY'
from pathlib import Path

path = Path("TMessagesProj/src/main/java/org/telegram/ui/Components/RadialProgressView.java")
source = path.read_text(encoding="utf-8")
marker = "// telegyou:loading-morph"
if marker in source:
    raise SystemExit(0)

old = '''        canvas.drawArc(cicleRect, radOffset, drawingCircleLenght = currentCircleLength, false, progressPaint);
        updateAnimation();'''
new = '''        drawingCircleLenght = currentCircleLength;
        boolean morph = noProgress && !toCircle && toCircleProgress == 0f
                && org.telegram.messenger.TelegyouExpressive.drawLoadingMorph(canvas, cicleRect, progressPaint); // telegyou:loading-morph
        if (!morph) {
            canvas.drawArc(cicleRect, radOffset, drawingCircleLenght, false, progressPaint);
        }
        if (!morph || android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled()) {
            updateAnimation();
        }'''
if source.count(old) != 2:
    raise SystemExit("loading morph: expected both progress drawing methods")
path.write_text(source.replace(old, new), encoding="utf-8")
PY


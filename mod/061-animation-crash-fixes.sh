#!/bin/bash
# Исправление вылетов Telegram 13.4:
#  - PhotoViewer -> VideoSeekPreviewImage.close -> AnimatedFileDrawable.resetStream -> AnimatedFileNative.stopDecoder
#    "Called method on a destroyed AnimatedFileNative instance": обращения к закрытому декодеру теперь пропускаются.
python3 - <<'PY'
p = "TMessagesProj/src/main/java/org/telegram/ui/Components/AnimatedFileNative.java"
try:
    s = open(p, encoding="utf-8").read()
except FileNotFoundError:
    print("WARNING crashfix: AnimatedFileNative.java не найден")
    raise SystemExit(0)
if "telegyou:crashfix" in s:
    print("crashfix: AnimatedFileNative уже исправлен")
else:
    n = 0
    for sig, ret in [
        ("    public void stopDecoder() {\n", "return;"),
        ("    public int getVideoFrame(Bitmap bitmap, boolean preview, float startTimeSeconds, float endTimeSeconds, boolean loop) {\n", "return 0;"),
        ("    public void seekToMs(long ms, boolean precise) {\n", "return;"),
        ("    public int getFrameAtTime(long ms, Bitmap bitmap) {\n", "return 0;"),
        ("    public void prepareToSeek() {\n", "return;"),
    ]:
        old = sig + "        checkNotDestroyed();\n"
        if s.count(old) == 1:
            s = s.replace(old, sig + "        if (mRecycled.get() || mNativePtr == 0) " + ret + " // telegyou:crashfix\n", 1)
            n += 1
        else:
            print("WARNING crashfix: метод не найден: " + sig.strip())
    open(p, "w", encoding="utf-8").write(s)
    print("crashfix: AnimatedFileNative, методов исправлено = %d" % n)

p = "TMessagesProj/src/main/java/org/telegram/ui/Components/AnimatedFileDrawable.java"
s = open(p, encoding="utf-8").read()
old = """    public void resetStream(boolean stop) {
        if (stream != null) {
            stream.cancel(true);
        }
        if (mDecoder != null) {"""
new = """    public void resetStream(boolean stop) {
        if (stream != null) {
            stream.cancel(true);
        }
        if (mDecoder != null && !mDecoder.isDestroyed()) { // telegyou:crashfix"""
if "telegyou:crashfix" in s:
    print("crashfix: AnimatedFileDrawable уже исправлен")
elif s.count(old) != 1:
    print("WARNING crashfix: resetStream не найден")
else:
    s = s.replace(old, new, 1)
    open(p, "w", encoding="utf-8").write(s)
    print("crashfix: AnimatedFileDrawable.resetStream защищён")
PY

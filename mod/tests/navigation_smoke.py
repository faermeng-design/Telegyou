"""Run against the generated Android sources after telegyou-mod.sh & telegyou-ui.sh.

Uses the actual Java mapping and measurement code with minimal view objects.
This exercises arithmetic and page selection, not Android rendering.
"""
from pathlib import Path
import subprocess
import tempfile

ui = Path("TMessagesProj/src/main/java/org/telegram/ui")
activity = (ui / "MainTabsActivity.java").read_text()
layout = (ui / "MainTabsLayout.java").read_text()


def block(source, start, end):
    i = source.index(start)
    return source[i:source.index(end, i)]


mapping = block(activity, "public static final int TABS_COUNT", "private boolean newsTabShown")
visibility = block(activity, "private void checkUi_optionalTabsVisible", "private NotificationCenter.ObserversGroup")
sizes = block(layout, "if (telegyouSegments && visibleChildCount", "setMeasuredDimension(l +")
assert "tabsView.enableSegments();" in activity
glass = (ui / "Components/glass/GlassTabView.java").read_text()
for start, end in [("public void onFactorChanged", "protected void onLayout"), ("public void setGestureSelectedOverride", "public float getTelegyouSelectedFactor")]:
    assert "requestLayout(" not in block(glass, start, end)
assert "getTelegyouSelectedFactor" not in sizes
assert 'getInt("main_navigation_v3", 0)' in (ui.parent / "messenger/TelegyouExpressive.java").read_text()
for page, fragment in [('CALLS', 'CallLogActivity'), ('SETTINGS', 'SettingsActivity'),
                       ('CHATS', 'DialogsActivity'), ('PROFILE', 'ProfileActivity')]:
    segment = activity.split('else if (position == POSITION_' + page + ') {', 1)[1].split('} else if', 1)[0]
    assert 'new ' + fragment + '(' in segment, page

weight = block(layout, "private static float segmentWeight", "// Shift only")
paint = block(layout, "float weight = 0;", "            return;\n        }\n        float sum =")
paint = paint[paint.rindex("float weight = 0;"):]
paint = paint[:paint.index("float press =")] + "left = right; remaining--; }"

java = """
public class NavigationSmoke {
    %s
    static class View { boolean visible = true; }
    static class GlassTabView extends View {
        float selected, segmentLeft, segmentRight;
        void setSkipDrawSelector(boolean skip) {}
        float getTelegyouSelectedFactor() { return selected; }
    }
    final GlassTabView[] tabs = new GlassTabView[INDEX_PROFILE + 1];
    final NavigationSmoke tabsView = this;
    boolean newsTabShown, telegyouSegments = true;
    int getChildCount() { return tabs.length; }
    View getChildAt(int i) { return tabs[i]; }
    boolean isViewVisible(View v) { return v.visible; }
    void setViewVisible(View v, boolean visible, boolean animated) { v.visible = visible; }
    int width;
    int getWidth() { return width; }
    int getPaddingLeft() { return 6; }
    int getPaddingRight() { return 6; }
    %s
    void draw() { %s }
    int dp(int px) { return px; }
    %s
    void verify(int maxTotalWidthForTabs, int active, boolean news, int dest, float progress) {
        newsTabShown = news;
        for (int i = 0; i < tabs.length; i++) tabs[i] = new GlassTabView();
        checkUi_optionalTabsVisible(false);
        int visibleChildCount = 0;
        for (int i = 0; i < tabs.length; i++) {
            if (!tabs[i].visible) continue;
            if (indexToPosition(i) != visibleChildCount++) throw new AssertionError("page order");
            tabs[i].selected = (indexToPosition(i) == active ? 1-progress : 0) + (indexToPosition(i) == dest ? progress : 0);
        }
        if (visibleChildCount != 5 || TABS_COUNT != 5 || tabs[INDEX_NEWS].visible != news)
            throw new AssertionError("visibility");
        int[] tabsWidth = new int[tabs.length], tabsLeftPos = new int[tabs.length];
        float[] tabsTextWidthWithMargin = new float[tabs.length];
        %s
        width = l + 12;
        draw();
        float previous = 6;
        for (GlassTabView tab : tabs) {
            if (!tab.visible) continue;
            float drawn = tab.segmentRight - tab.segmentLeft;
            float expected = l * (1f + .38f * tab.selected) / 5.38f;
            if (tab.segmentLeft != previous || drawn < 48 || Math.abs(drawn - expected) > .001f)
                throw new AssertionError("animated segment bounds");
            previous = tab.segmentRight;
        }
        if (previous != width - 6) throw new AssertionError("right edge");
        int edgeCheck = 0;
        if (Math.abs(l - Math.min(356, maxTotalWidthForTabs)) != 0) throw new AssertionError("total");
        for (int i = 0; i < tabs.length; i++) {
            if (!tabs[i].visible) continue;
            if (tabsLeftPos[i] != edgeCheck || tabsWidth[i] < 48) throw new AssertionError("overlap or narrow");
            edgeCheck += tabsWidth[i];
            float expected = Math.min(356, maxTotalWidthForTabs) / 5f;
            if (Math.abs(tabsWidth[i] - expected) > 1.01) throw new AssertionError("width");
        }
    }
    public static void main(String[] args) {
        NavigationSmoke test = new NavigationSmoke();
        for (boolean news : new boolean[]{true, false})
            for (int width : new int[]{320, 360, 390, 430})
                for (int i = 0; i < 5; i++) for (int j = 0; j < 5; j++)
                    for (int f = 0; f <= 40; f++) test.verify(width - 12, i, news, j, f/40f);
        System.out.println("8200 navigation cases passed");
    }
}
""" % (mapping, weight, paint, visibility, sizes)
with tempfile.TemporaryDirectory() as folder:
    source = Path(folder) / "NavigationSmoke.java"
    source.write_text(java)
    subprocess.run(["java", str(source)], check=True)

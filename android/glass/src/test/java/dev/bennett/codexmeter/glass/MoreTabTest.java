package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.util.LinkedHashMap;
import org.junit.Assert;
import org.junit.Test;

public class MoreTabTest {
    static final double W = 393;
    static final double H = 852;
    static final double BAR_Y = H - 24 - 14 - 31;
    static final double CODEX_X = 78;
    static final double MORE_X = 316;
    static final double FIRST_ROW_Y = 183;
    static final double ROW_H = 52;
    static final double BACK_X = 38;
    static final double BACK_Y = 32 + 6 + 4 + 22;

    private FakeSource src;
    private Capture c;

    private void open() {
        src = new FakeSource();
        src.moreTabs = true;
        c = new Capture(W, H, 32, 24, 1, "dark", env -> CodexGlass.dashboard(env, src), new LinkedHashMap<String, ScreenMaker>());
        c.run(2500);
    }

    private void shot(String name) {
        String out = System.getProperty("cap.out");
        if (out != null) {
            c.shot(out + "/more-" + name + ".png");
        }
    }

    private void tapMore() {
        c.tap(MORE_X, BAR_Y, 80);
        c.run(900);
    }

    private void pick(int row) {
        c.tap(W / 2, FIRST_ROW_Y + row * ROW_H, 80);
        c.run(900);
    }

    private void assertListShows(String why) {
        String before = src.selectedTab();
        pick(2);
        Assert.assertEquals(why, "grok", src.selectedTab());
        c.host.back();
        c.run(900);
        src.selectTab(before);
        c.run(300);
    }

    private int green(double x, double y) throws java.io.IOException {
        File f = File.createTempFile("more", ".png");
        c.shot(f.getPath());
        java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(f);
        f.delete();
        return (img.getRGB((int) x, (int) y) >> 8) & 0xff;
    }

    @Test
    public void moreShowsItsListAsAPageAndARowPushesTheProvider() {
        open();
        tapMore();
        shot("1-list");
        Assert.assertEquals("opening More's list picks nothing yet", "codex", src.selectedTab());
        Assert.assertFalse("More's list is the tab's root: Android's back leaves it alone", c.host.back());
        c.run(300);
        pick(1);
        shot("2-pushed");
        Assert.assertEquals("the list's row pushes its provider", "antigravity", src.selectedTab());
    }

    @Test
    public void theBarsBackButtonReturnsToTheListEveryTime() {
        open();
        tapMore();
        for (int round = 0; round < 3; round++) {
            pick(1);
            Assert.assertEquals("round " + round + ": pushed", "antigravity", src.selectedTab());
            c.tap(BACK_X, BACK_Y, 80);
            c.run(900);
            if (round == 0) {
                shot("3-back");
            }
        }
        pick(2);
        Assert.assertEquals("after three Backs the list still picks", "grok", src.selectedTab());
    }

    @Test
    public void androidBackReturnsToTheList() {
        open();
        tapMore();
        pick(0);
        Assert.assertEquals("copilot", src.selectedTab());
        Assert.assertTrue("a provider More pushed takes Android's back", c.host.back());
        c.run(900);
        pick(2);
        Assert.assertEquals("Android's back went to More's list", "grok", src.selectedTab());
    }

    @Test
    public void anEdgeSwipeReturnsToTheList() {
        open();
        tapMore();
        pick(1);
        Assert.assertTrue("the pushed page can be swiped back", c.host.backStart());
        for (int i = 1; i <= 12; i++) {
            c.host.backProgress(i * 22);
            c.run(1000.0 / 60);
        }
        shot("4-swipe-mid");
        c.host.backCommit(true, 0.8);
        c.run(900);
        pick(2);
        Assert.assertEquals("the swipe went back to More's list", "grok", src.selectedTab());
    }

    @Test
    public void tappingMoreAgainPopsBackToTheList() {
        open();
        tapMore();
        pick(1);
        tapMore();
        shot("5-again");
        pick(2);
        Assert.assertEquals("More again showed its list, and the list picked Grok", "grok", src.selectedTab());
        tapMore();
        pick(0);
        Assert.assertEquals("and again", "copilot", src.selectedTab());
    }

    @Test
    public void moreKeepsItsPlaceAcrossTabs() {
        open();
        tapMore();
        pick(1);
        c.tap(CODEX_X, BAR_Y, 80);
        c.run(900);
        Assert.assertEquals("another tab", "codex", src.selectedTab());
        tapMore();
        Assert.assertEquals("More shows the provider it had pushed, as iOS does", "antigravity", src.selectedTab());
        Assert.assertTrue("with Back to its list", c.host.back());
        c.run(900);
        c.tap(CODEX_X, BAR_Y, 80);
        c.run(900);
        tapMore();
        Assert.assertEquals("popped to the list, More opens on the list", "codex", src.selectedTab());
        assertListShows("More's list is in front");
    }

    @Test
    public void codexTabLeavesMore() {
        open();
        tapMore();
        c.tap(CODEX_X, BAR_Y, 80);
        c.run(900);
        shot("6-codex");
        pick(2);
        Assert.assertEquals("picking Codex left More's list", "codex", src.selectedTab());
    }

    @Test
    public void theDuoColumnPushesAndGoesBackToo() {
        CodexGlass.setDuoMode(CodexGlass.DUO_ALWAYS);
        try {
            src = new FakeSource();
            src.moreTabs = true;
            c = new Capture(W, 440, 32, 24, 1, "dark", env -> CodexGlass.dashboard(env, src),
                    new LinkedHashMap<String, ScreenMaker>());
            c.run(2500);
            c.tap(350, 381, 80);
            c.run(900);
            shot("7-duo-list");
            c.tap(W / 2 - 40, 178, 80);
            c.run(900);
            shot("8-duo-pushed");
            Assert.assertEquals("the column's More list pushes", "antigravity", src.selectedTab());
            c.tap(350, 67, 80);
            c.run(900);
            shot("9-duo-back");
            c.tap(W / 2 - 40, 230, 80);
            c.run(900);
            Assert.assertEquals("the column's Back went to More's list", "grok", src.selectedTab());
        } finally {
            CodexGlass.setDuoMode(CodexGlass.DUO_WIDE);
        }
    }

    private int barTitleLight() throws java.io.IOException {
        File f = File.createTempFile("more", ".png");
        c.shot(f.getPath());
        java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(f);
        f.delete();
        int max = 0;
        for (int y = (int) (BACK_Y - 10); y <= BACK_Y + 10; y++) {
            for (int x = 110; x <= 230; x++) {
                int rgb = img.getRGB(x, y);
                max = Math.max(max, Math.max((rgb >> 16) & 0xff, Math.max((rgb >> 8) & 0xff, rgb & 0xff)));
            }
        }
        return max;
    }

    @Test
    public void aPushedPagesSmallTitleWaitsForItsScroll() throws java.io.IOException {
        open();
        tapMore();
        pick(1);
        Assert.assertTrue("no small title over a page that has not scrolled", barTitleLight() < 90);
        c.tap(BACK_X, BACK_Y, 80);
        c.run(900);
        c.tap(CODEX_X, BAR_Y, 80);
        c.run(900);
        Assert.assertTrue("and none on the tab picked after More", barTitleLight() < 90);
    }

    @Test
    public void aSwipeFromThePageReturnsToTheList() {
        open();
        tapMore();
        pick(1);
        c.host.down(120, 400);
        for (int i = 1; i <= 16; i++) {
            c.host.move(120 + i * 16, 400);
            c.run(1000.0 / 60);
        }
        c.host.up(120 + 16 * 16, 400);
        c.run(900);
        pick(2);
        Assert.assertEquals("the swipe went back to More's list", "grok", src.selectedTab());
    }
}

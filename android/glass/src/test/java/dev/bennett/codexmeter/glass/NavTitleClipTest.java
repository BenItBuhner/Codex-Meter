package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.util.LinkedHashMap;
import org.junit.Assert;
import org.junit.Test;

public class NavTitleClipTest {
    private static final double H = 852;

    private static java.awt.image.BufferedImage pushedPage(double w, boolean longTitle, String name)
            throws java.io.IOException {
        FakeSource src = new FakeSource();
        src.moreTabs = true;
        src.accounts = true;
        Capture c = new Capture(w, H, 32, 24, 1, "dark", env -> CodexGlass.dashboard(env, src),
                new LinkedHashMap<String, ScreenMaker>());
        c.run(2500);
        c.tap(MoreTabTest.MORE_X * w / MoreTabTest.W, MoreTabTest.BAR_Y, 80);
        c.run(900);
        src.longTitles = longTitle;
        c.tap(w / 2, MoreTabTest.FIRST_ROW_Y + MoreTabTest.ROW_H, 80);
        c.run(900);
        c.host.down(200, 600);
        for (int i = 1; i <= 20; i++) {
            c.host.move(200, 600 - i * 15);
            c.run(1000.0 / 60);
        }
        c.host.up(200, 300);
        c.run(1500);
        File f = File.createTempFile("navtitle", ".png");
        c.shot(f.getPath());
        String out = System.getProperty("cap.out");
        if (out != null) {
            c.shot(out + "/" + name + ".png");
        }
        if (out != null) {
            c.tap(w - 16 - 22, MoreTabTest.BACK_Y, 80);
            c.run(900);
            c.shot(out + "/" + name + "-menu.png");
        }
        java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(f);
        f.delete();
        return img;
    }

    private static int bright(java.awt.image.BufferedImage img, double x0, double x1) {
        int bright = 0;
        for (int y = (int) MoreTabTest.BACK_Y - 9; y <= MoreTabTest.BACK_Y + 9; y++) {
            for (int x = (int) x0; x < (int) x1; x++) {
                int rgb = img.getRGB(x, y);
                if (((rgb >> 16) & 0xff) > 200 && ((rgb >> 8) & 0xff) > 200 && (rgb & 0xff) > 200) {
                    bright++;
                }
            }
        }
        return bright;
    }

    private static double buttonsLeft(double w) {
        return w - 8 - CodexGlass.trailingWidth(true, false, true, providerMenu());
    }

    @Test
    public void aProviderNameIsWholeOnANarrowPhone() throws java.io.IOException {
        double w = 360;
        java.awt.image.BufferedImage img = pushedPage(w, false, "nav-title-360");
        Assert.assertTrue("the title is drawn", bright(img, 76, buttonsLeft(w) - 6) > 40);
        Assert.assertEquals("and ends before the buttons", 0, bright(img, buttonsLeft(w) - 6, buttonsLeft(w) - 1));
        Assert.assertTrue(CodexGlass.navTitleShows("OpenCode Free", 52, true, w));
        Assert.assertTrue(CodexGlass.navTitleSize("OpenCode Free", 52, true, w) >= CodexGlass.TITLE_MIN_SIZE);
        Assert.assertTrue(CodexGlass.navTitleSize("Claude Code", 52, true, w) >= 17);
    }

    @Test
    public void aTitleThatCannotFitTruncatesWhereItIs() throws java.io.IOException {
        double w = 360;
        java.awt.image.BufferedImage img = pushedPage(w, true, "nav-title-too-long");
        Assert.assertTrue(CodexGlass.navTitleShows("Antigravity Enterprise Ultra", 52, true, w));
        Assert.assertEquals("it ends before the buttons", 0, bright(img, buttonsLeft(w) - 6, buttonsLeft(w) - 1));
        Assert.assertEquals("and stays centered", w / 2, NavTitleCenterTest.titleCenter(img, 68, buttonsLeft(w) - 6), 2.0);
    }

    private static java.util.List<GlassSource.MenuEntry> providerMenu() {
        GlassSource.MenuEntry accounts = new GlassSource.MenuEntry("Accounts", "personCircle", false, () -> { });
        accounts.menu = new java.util.ArrayList<>();
        return java.util.Arrays.asList(accounts, new GlassSource.MenuEntry("Settings", "gearshape", false, () -> { }));
    }

    @Test
    public void everyProviderPageFoldsItsButtonsIntoOneMenu() {
        java.util.List<GlassSource.MenuEntry> menu = providerMenu();
        Assert.assertTrue("a provider tab, no Back", CodexGlass.foldsMenu(false, false, true, false, menu, "Kimi", 393));
        Assert.assertTrue("a provider pushed from More", CodexGlass.foldsMenu(true, false, true, false, menu, "Kimi", 393));
        Assert.assertFalse("editing keeps Done", CodexGlass.foldsMenu(false, false, true, true, menu, "Kimi", 393));
        java.util.List<GlassSource.MenuEntry> settingsOnly = java.util.Collections.singletonList(menu.get(1));
        Assert.assertFalse("Priority's short title fits beside Edit and Settings",
                CodexGlass.foldsMenu(false, false, true, false, settingsOnly, "Priority", 393));
        Assert.assertFalse("the More list", CodexGlass.foldsMenu(false, true, false, false, settingsOnly, "More", 393));
    }

    @Test
    public void theFoldedMenuHoldsAccountsThenOneDividerThenSettings() {
        GlassSource.MenuEntry accounts = new GlassSource.MenuEntry("Accounts", "personCircle", false, () -> { });
        accounts.menu = java.util.Arrays.asList(
                GlassModel.MenuItem.choice("me@a", null, true, () -> { }),
                GlassModel.MenuItem.choice("me@b", null, false, () -> { }));
        java.util.List<GlassModel.MenuItem> items = CodexGlass.foldedItems(java.util.Arrays.asList(
                accounts, new GlassSource.MenuEntry("Settings", "gearshape", false, () -> { })));
        Assert.assertEquals(5, items.size());
        Assert.assertNull("one divider between accounts and settings", items.get(3));
        Assert.assertEquals("Settings", items.get(4).label);
        for (GlassModel.MenuItem item : items) {
            if (item != null) {
                Assert.assertNotEquals("Edit stays its own button", "Edit", item.label);
                Assert.assertNotEquals("Add account", item.label);
                Assert.assertNotEquals("Manage accounts", item.label);
            }
        }
    }

    @Test
    public void theMoreListHasNoAccountButton() {
        java.util.List<GlassSource.MenuEntry> left = CodexGlass.withoutAccounts(providerMenu());
        Assert.assertEquals(1, left.size());
        Assert.assertEquals("gearshape", left.get(0).icon);
    }
}

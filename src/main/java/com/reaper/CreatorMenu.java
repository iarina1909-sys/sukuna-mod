package com.reaper;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Creator mode, Shift + Primary: press a number to create something. 9 turns the page. The game keeps running. */
public final class CreatorMenu extends Screen {
    private static final String[][] PAGES = {{
            "1  Creator Bridge: a 40 block bridge ahead (150 souls)",
            "2  Creator Tower: lifts you up 30 blocks (100 souls)",
            "3  Creator Shield: 20 extra hearts for 60 s (200 souls)",
            "4  Restore: full health and cures bad effects (300 souls)",
            "5  Sunrise: morning and clear weather (400 souls)",
            "6  Creator Fortress: a shelter of blocks around you for 60 s (250 souls)",
            "7  Creator Guards: three iron golems fight for you for 90 s (500 souls)",
            "8  Creator Feast: full hunger and regeneration (100 souls)"}, {
            "1  Create Sun: a burning sun 12 blocks up, burns enemies for 15 s (700 souls)",
            "2  Create Storm: lightning strikes your enemies for 10 s (800 souls)",
            "3  Create Mountain: a stone mountain rises ahead and throws enemies up (400 souls)",
            "4  Create Life: plants grow, animals appear, allies are healed (500 souls)"}, {
            "1  Create Dome: a glass sanctuary around you for 40 s, Resistance III (500 souls)",
            "2  Create Colossus: a giant guardian with 150 hearts and 30 damage for 60 s (900 souls)",
            "3  Create Cage: encases the enemy you look at in obsidian for 15 s (400 souls)",
            "4  Creator's Blessing: Strength II, Speed II, Regeneration for allies for 60 s (400 souls)"}, {
            "1  House: a 7x7 house with a door, windows and a roof, permanent (300 souls)",
            "2  Castle: a 21x21 castle with four towers and a gate, permanent (800 souls)",
            "3  Pyramid: a sandstone pyramid with a hidden chamber, permanent (500 souls)",
            "4  Arena: a round stone arena with seats, permanent (600 souls)",
            "5  Spiral Stairs: a stair tower 40 blocks high around you, permanent (200 souls)",
            "6  Blueprint Copy: copies the 11x11x11 space above the block you look at (100 souls)",
            "7  Blueprint Paste: builds the copy above the block you look at (300 souls)"}};
    private int page;

    CreatorMenu() { super(Component.literal("Creator Menu")); }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        int n = key >= 49 && key <= 57 ? key - 48 : key >= 321 && key <= 329 ? key - 320 : 0;
        if (n == 9) { page = (page + 1) % PAGES.length; return true; }
        if (n > 0 && n <= PAGES[page].length) {
            ReaperMod.CHANNEL.sendToServer(new ReaperMod.UKey(10 + page * 8 + n));
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        String[] lines = PAGES[page];
        int w = 440, h = 34 + lines.length * 12 + 8, x = width / 2 - w / 2, y = height / 2 - h - 20;
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFFFFD060);
        g.fill(x, y, x + w, y + h, 0xEE1A1030);
        g.drawCenteredString(font, "CREATOR MENU  -  page " + (page + 1) + "/4   [9] next page   (Esc to close)", width / 2, y + 5, 0xFFD060);
        for (int i = 0; i < lines.length; i++) g.drawString(font, lines[i], x + 10, y + 22 + i * 12, 0xFFFFFF);
    }
}

package com.reaper;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Void Sovereign, middle mouse: World pages (WORLD mode only) and the Domain / puppets page (both modes). 9 turns the page. */
public final class WorldMenu extends Screen {
    private static final String[][] WORLD1 = {{
            "1  Clear Sky: stops rain and storms (100 souls)",
            "2  Thunderstorm: calls a storm (200 souls)",
            "3  Day: sets the time to morning, Overworld (100 souls)",
            "4  Night: sets the time to night, Overworld (100 souls)",
            "5  Flatten: levels a 21x21 area to your height and fills holes (600 souls)",
            "6  Create Island: a floating island with a tree 25 blocks above you (800 souls)",
            "7  Create Lake: carves a lake 8 blocks ahead (500 souls)",
            "8  Erase: removes all blocks in a sphere where you look (400 souls)"}};
    private static final String[] WORLD2 = {
            "1  Raise Mountain: a 16 block mountain rises ahead (700 souls)",
            "2  Create Forest: trees and grass grow around you (500 souls)",
            "3  Earthquake: the ground shakes, enemies are hurt and thrown up (600 souls)",
            "4  Desert: the land around you turns to sand (400 souls)",
            "5  Snow: the land around you freezes (400 souls)",
            "6  Hell: the land around you turns to netherrack and fire (400 souls)",
            "7  Grassland: the land around you turns green with flowers (400 souls)",
            "8  Meteor: a huge meteor falls where you look, crater and 20 hearts (1000 souls)"};
    private static final String[] DOMAIN = {
            "1  Domain Expansion: Infinity Shrine, or leave it when inside (1000 souls)",
            "2  Domain damage on / off",
            "3  Soul Prison: capture the mob you look at (40 souls), press your Primary key in the green zone",
            "4  Puppets: attack everything",
            "5  Puppets: defend the master",
            "6  Puppets: follow",
            "7  Puppets: attack the target you aim at",
            "8  Puppets: destroy the soul of the puppet you aim at (+2 souls)"};
    private final String[][] pages;
    private final int[] bases;
    private final String[] titles;
    private int page;

    WorldMenu() {
        super(Component.literal("Sovereign Menu"));
        if (UltClient.mode == 1) {
            pages = new String[][]{WORLD1[0], WORLD2, DOMAIN};
            bases = new int[]{50, 60, 70};
            titles = new String[]{"WORLD MENU", "WORLD MENU 2", "DOMAIN AND PUPPETS"};
        } else {
            pages = new String[][]{DOMAIN};
            bases = new int[]{70};
            titles = new String[]{"DOMAIN AND PUPPETS"};
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        int n = key >= 49 && key <= 57 ? key - 48 : key >= 321 && key <= 329 ? key - 320 : 0;
        if (n == 9) { page = (page + 1) % pages.length; return true; }
        if (n > 0 && n <= pages[page].length) {
            ReaperMod.CHANNEL.sendToServer(new ReaperMod.UKey(bases[page] + n));
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        String[] lines = pages[page];
        int w = 560, h = 34 + lines.length * 12 + 8, x = width / 2 - w / 2, y = height / 2 - h - 20;
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFF70FF90);
        g.fill(x, y, x + w, y + h, 0xEE0E2014);
        g.drawCenteredString(font, titles[page] + "  -  page " + (page + 1) + "/" + pages.length + (pages.length > 1 ? "   [9] next page" : "") + "   (Esc to close)", width / 2, y + 5, 0x70FF90);
        for (int i = 0; i < lines.length; i++) g.drawString(font, lines[i], x + 10, y + 22 + i * 12, 0xFFFFFF);
    }
}

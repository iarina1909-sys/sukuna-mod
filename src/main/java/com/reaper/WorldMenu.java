package com.reaper;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** WORLD mode, middle mouse: control the world itself. Press a number. */
public final class WorldMenu extends Screen {
    private static final String[] LINES = {
            "1  Clear Sky: stops rain and storms (100 souls)",
            "2  Thunderstorm: calls a storm (200 souls)",
            "3  Day: sets the time to morning, Overworld (100 souls)",
            "4  Night: sets the time to night, Overworld (100 souls)",
            "5  Flatten: levels a 21x21 area to your height and fills holes (600 souls)",
            "6  Create Island: a floating island with a tree 25 blocks above you (800 souls)",
            "7  Create Lake: carves a lake 8 blocks ahead (500 souls)",
            "8  Erase: removes all blocks in a sphere where you look (400 souls)"};

    WorldMenu() { super(Component.literal("World Menu")); }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        int n = key >= 49 && key <= 56 ? key - 48 : key >= 321 && key <= 328 ? key - 320 : 0;
        if (n > 0) {
            ReaperMod.CHANNEL.sendToServer(new ReaperMod.UKey(50 + n));
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        int w = 440, h = 34 + LINES.length * 12 + 8, x = width / 2 - w / 2, y = height / 2 - h - 20;
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFF70FF90);
        g.fill(x, y, x + w, y + h, 0xEE0E2014);
        g.drawCenteredString(font, "WORLD MENU   (Esc to close)", width / 2, y + 5, 0x70FF90);
        for (int i = 0; i < LINES.length; i++) g.drawString(font, LINES[i], x + 10, y + 22 + i * 12, 0xFFFFFF);
    }
}

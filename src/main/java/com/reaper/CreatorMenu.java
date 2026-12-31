package com.reaper;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Creator mode, Shift + Primary: press 1-5 to create something. The game keeps running. */
public final class CreatorMenu extends Screen {
    private static final String[] LINES = {
            "1  Creator Bridge: a 30 block bridge ahead (150 souls)",
            "2  Creator Tower: a tower that lifts you up 20 blocks (100 souls)",
            "3  Creator Shield: 10 extra hearts for 60 s (200 souls)",
            "4  Restore: full health and cures bad effects (300 souls)",
            "5  Sunrise: morning and clear weather (400 souls)",
            "6  Creator Fortress: a shelter of blocks around you for 60 s (250 souls)",
            "7  Creator Guards: three iron golems fight for you for 90 s (500 souls)",
            "8  Creator Feast: full hunger and regeneration (100 souls)"};

    CreatorMenu() { super(Component.literal("Creator Menu")); }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        int n = key >= 49 && key <= 56 ? key - 48 : key >= 321 && key <= 328 ? key - 320 : 0;
        if (n > 0) {
            ReaperMod.CHANNEL.sendToServer(new ReaperMod.UKey(10 + n));
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        int w = 400, h = 18 + LINES.length * 12 + 8, x = width / 2 - w / 2, y = height / 2 - h - 20;
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFF000000);
        g.fill(x, y, x + w, y + h, 0xDD1A1030);
        g.drawCenteredString(font, "Creator Menu (Esc to close)", width / 2, y + 5, 0xC080FF);
        for (int i = 0; i < LINES.length; i++) g.drawString(font, LINES[i], x + 10, y + 20 + i * 12, 0xFFFFFF);
    }
}

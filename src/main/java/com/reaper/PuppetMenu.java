package com.reaper;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Shift + Primary: press 1-5 to command the puppets. The game keeps running and the camera stays where it is. */
public final class PuppetMenu extends Screen {
    private static final String[] LINES = {
            "1  Attack everything", "2  Defend the master", "3  Follow", "4  Attack the target in the crosshair", "5  Destroy the soul of the puppet in the crosshair (+2 souls)",
            "6  Send the puppet in the crosshair to the void (20 souls)", "7  Recall all puppets from the void"};

    PuppetMenu() { super(Component.literal("Puppets")); }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        int n = key >= 49 && key <= 55 ? key - 48 : key >= 321 && key <= 327 ? key - 320 : 0;
        if (n > 0) {
            ReaperMod.CHANNEL.sendToServer(new ReaperMod.Cmd(n));
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods); // Esc closes
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        int w = 300, h = 18 + LINES.length * 12 + 8, x = width / 2 - w / 2, y = height / 2 - h - 20;
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFF000000);
        g.fill(x, y, x + w, y + h, 0xDD101820);
        g.drawCenteredString(font, "Soul Prison: puppets (Esc to close)", width / 2, y + 5, 0x39E6D0);
        for (int i = 0; i < LINES.length; i++) g.drawString(font, LINES[i], x + 10, y + 20 + i * 12, 0xFFFFFF);
    }
}

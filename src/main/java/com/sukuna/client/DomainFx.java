package com.sukuna.client;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** The cut-in that plays on the screen when a domain is cast. */
public final class DomainFx {
    private static final int LENGTH = 110;
    private static int start = -10000;
    private static final String TITLE = "領域展開", SUB = "伏魔御廚子";
    private static final float[] ANG = {-72, -50, -31, -12, 8, 26, 43, 60, 76, -88};

    static void startIfNear(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Entity e = mc.level.getEntity(entityId);
        if (e != null && e.distanceTo(mc.player) < 40) start = ClientState.ticks;
    }

    private static float ramp(float t, float a, float b) { return Mth.clamp((t - a) / (b - a), 0f, 1f); }

    private static int argb(float a, int r, int g, int b) {
        return ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | (r << 16) | (g << 8) | b;
    }

    private static void text(GuiGraphics g, Font f, String s, float cx, float y, float sc, int color) {
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(sc, sc, 1);
        g.drawString(f, s, -f.width(s) / 2, 0, color, true);
        g.pose().popPose();
    }

    static void draw(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        float t = ClientState.ticks - start + mc.getPartialTick();
        if (t < 0 || t > LENGTH) return;
        float out = 1 - ramp(t, 84, 108);
        float dark = ramp(t, 0, 10) * out;
        g.fill(0, 0, w, h, argb(0.84f * dark, 8, 0, 10));
        g.fillGradient(0, 0, w, h / 3, argb(0.6f * dark, 130, 0, 12), argb(0, 130, 0, 12));
        g.fillGradient(0, h * 2 / 3, w, h, argb(0, 130, 0, 12), argb(0.6f * dark, 130, 0, 12));
        if (t < 7) g.fill(0, 0, w, h, argb(0.85f * (1 - t / 7f), 255, 255, 255));

        // slashes cutting across the screen
        for (int i = 0; i < ANG.length; i++) {
            float at = 5 + i * 2.4f, p = ramp(t, at, at + 4);
            if (p <= 0) continue;
            float fade = (1 - ramp(t, at + 10, at + 30)) * out;
            if (fade <= 0) continue;
            int len = (int) (w * 0.75f * p), th = 2 + (i % 3);
            g.pose().pushPose();
            g.pose().translate(w / 2f + (i % 5 - 2) * w * 0.06f, h / 2f + (i % 3 - 1) * h * 0.08f, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(ANG[i]));
            g.fill(-len, -th - 2, len, th + 2, argb(0.55f * fade, 200, 10, 30));
            g.fill(-len, -th / 2, len, th / 2 + 1, argb(fade, 255, 255, 255));
            g.pose().popPose();
        }

        int bar = (int) (h * 0.12f * ramp(t, 0, 10) * out);
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);

        Font f = mc.font;
        float sc = Math.max(3f, Math.min(w / 36f, 8f));
        float total = 0;
        for (int i = 0; i < TITLE.length(); i++) total += f.width(String.valueOf(TITLE.charAt(i))) * sc;
        float x = w / 2f - total / 2f, top = h / 2f - 4 * sc - 15;
        for (int i = 0; i < TITLE.length(); i++) {
            String ch = String.valueOf(TITLE.charAt(i));
            float cw = f.width(ch) * sc;
            float a = ramp(t, 22 + i * 7, 28 + i * 7) * out;
            if (a > 0) {
                float grow = 1.6f - 0.6f * a, jitter = (float) Math.sin(t * 3.1 + i) * 3 * (1 - a);
                g.pose().pushPose();
                g.pose().translate(x + cw / 2 + jitter, top + 4 * sc, 0);
                g.pose().scale(sc * grow, sc * grow, 1);
                g.drawString(f, ch, -f.width(ch) / 2, -4, argb(a, 225, 20, 40), true);
                g.pose().popPose();
            }
            x += cw;
        }
        float sub = ramp(t, 56, 70) * out;
        if (sub > 0) {
            text(g, f, SUB, w / 2f, top + 8 * sc + 14, sc * 0.45f, argb(sub, 245, 235, 235));
            text(g, f, "Malevolent Shrine", w / 2f, top + 8 * sc + 14 + 8 * sc * 0.45f + 10, 1.6f, argb(sub, 190, 190, 200));
        }
    }
}

package com.kokushiboeyes;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Six eyes in three pairs: the screen is split into 2 columns x 3 rows. Each frame the world is
 * rendered with one eye's angle and kept, then all six pictures are drawn with borders between them.
 */
@Mod.EventBusSubscriber(modid = "kokushiboorigin", value = Dist.CLIENT)
public final class SixEyesView {
    static boolean enabled = true;
    static boolean active; // told by the server
    private static final float[] YAW = {-35, 35, -45, 45, -35, 35};
    private static final float[] PITCH = {-25, -25, 0, 0, 25, 25};
    private static final RenderTarget[] VIEWS = new RenderTarget[6];
    private static int step;

    private static boolean on() {
        Minecraft mc = Minecraft.getInstance();
        return enabled && active && mc.player != null && mc.screen == null && !mc.options.hideGui
                && mc.options.getCameraType().isFirstPerson();
    }

    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        if (!on()) return;
        e.setYaw(e.getYaw() + YAW[step]);
        e.setPitch(Math.max(-90, Math.min(90, e.getPitch() + PITCH[step])));
    }

    @SubscribeEvent
    public static void compose(RenderGuiEvent.Pre e) {
        if (!on()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height, cw = w / 2, ch = h / 3;
        for (int i = 0; i < 6; i++) {
            if (VIEWS[i] == null) VIEWS[i] = new TextureTarget(cw, ch, false, Minecraft.ON_OSX);
            else if (VIEWS[i].width != cw || VIEWS[i].height != ch) VIEWS[i].resize(cw, ch, Minecraft.ON_OSX);
        }
        // a window is wider than the screen, so keep the middle two thirds of the height (no stretching)
        copy(main.frameBufferId, 0, h / 6, w, h - h / 6, VIEWS[step].frameBufferId, 0, 0, cw, ch);
        // framebuffer origin is bottom left, eye 0 is top left
        for (int i = 0; i < 6; i++) {
            int x = (i % 2) * cw, y = (2 - i / 2) * ch;
            copy(VIEWS[i].frameBufferId, 0, 0, cw, ch, main.frameBufferId, x, y, x + cw, y + ch);
        }
        main.bindWrite(true);
        int gw = mc.getWindow().getGuiScaledWidth(), gh = mc.getWindow().getGuiScaledHeight();
        var g = e.getGuiGraphics();
        g.fill(gw / 2 - 2, 0, gw / 2 + 2, gh, 0xFF1A0010);
        g.fill(0, gh / 3 - 2, gw, gh / 3 + 2, 0xFF1A0010);
        g.fill(0, gh * 2 / 3 - 2, gw, gh * 2 / 3 + 2, 0xFF1A0010);
        step = (step + 1) % 6;
    }

    private static void copy(int from, int x0, int y0, int x1, int y1, int to, int dx0, int dy0, int dx1, int dy1) {
        GlStateManager._glBindFramebuffer(36008, from);
        GlStateManager._glBindFramebuffer(36009, to);
        GlStateManager._glBlitFrameBuffer(x0, y0, x1, y1, dx0, dy0, dx1, dy1, 16384, 9729);
    }
}

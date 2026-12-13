package com.sukuna.client;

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
 * Four real pictures. Every frame the world is rendered with one eye's angle, stored in its own
 * buffer, then all four buffers are drawn as quarters of the screen. No shaders or mixins.
 */
@Mod.EventBusSubscriber(modid = "sukuna", value = Dist.CLIENT)
public final class FourEyes {
    static boolean enabled = false;
    private static final float[] YAW = {0, -90, 90, 45};
    private static final float[] PITCH = {0, 0, 0, 20};
    private static final int[] ORDER = {0, 1, 0, 2, 0, 3}; // the front view refreshes most often
    private static final RenderTarget[] VIEWS = new RenderTarget[4];
    private static int step;

    private static boolean on() {
        Minecraft mc = Minecraft.getInstance();
        return enabled && mc.player != null && mc.screen == null && !mc.options.hideGui
                && mc.options.getCameraType().isFirstPerson() && ClientState.isSukuna(mc.player.getId());
    }

    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        if (!on()) return;
        int eye = ORDER[step];
        e.setYaw(e.getYaw() + YAW[eye]);
        e.setPitch(e.getPitch() + PITCH[eye]);
    }

    @SubscribeEvent
    public static void compose(RenderGuiEvent.Pre e) {
        if (!on()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height;
        for (int i = 0; i < 4; i++) {
            if (VIEWS[i] == null) VIEWS[i] = new TextureTarget(w / 2, h / 2, false, Minecraft.ON_OSX);
            else if (VIEWS[i].width != w / 2 || VIEWS[i].height != h / 2) VIEWS[i].resize(w / 2, h / 2, Minecraft.ON_OSX);
        }
        int eye = ORDER[step];
        copy(main.frameBufferId, 0, 0, w, h, VIEWS[eye].frameBufferId, 0, 0, w / 2, h / 2);
        // framebuffer origin is bottom left: eyes 0 and 1 on top, 2 and 3 below
        for (int i = 0; i < 4; i++) {
            int x = (i % 2) * (w / 2), y = (i < 2 ? 1 : 0) * (h / 2);
            copy(VIEWS[i].frameBufferId, 0, 0, w / 2, h / 2, main.frameBufferId, x, y, x + w / 2, y + h / 2);
        }
        main.bindWrite(true);
        e.getGuiGraphics().fill(0, mc.getWindow().getGuiScaledHeight() / 2 - 1, mc.getWindow().getGuiScaledWidth(),
                mc.getWindow().getGuiScaledHeight() / 2 + 1, 0xFF300008);
        e.getGuiGraphics().fill(mc.getWindow().getGuiScaledWidth() / 2 - 1, 0, mc.getWindow().getGuiScaledWidth() / 2 + 1,
                mc.getWindow().getGuiScaledHeight(), 0xFF300008);
        step = (step + 1) % ORDER.length;
    }

    private static void copy(int from, int x0, int y0, int x1, int y1, int to, int dx0, int dy0, int dx1, int dy1) {
        GlStateManager._glBindFramebuffer(36008, from);
        GlStateManager._glBindFramebuffer(36009, to);
        GlStateManager._glBlitFrameBuffer(x0, y0, x1, y1, dx0, dy0, dx1, dy1, 16384, 9729);
    }
}

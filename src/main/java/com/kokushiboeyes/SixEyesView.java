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
 * One continuous wide view: left, front and right are rendered in turn, turned by exactly the width
 * of one third of the screen, so that the three strips join without borders.
 */
@Mod.EventBusSubscriber(modid = "kokushiboorigin", value = Dist.CLIENT)
public final class SixEyesView {
    static boolean enabled = false;
    static boolean active; // told by the server
    private static final double FOV = 112;         // vertical
    private static final int[] SIDE = {0, -1, 0, 1}; // the front refreshes most often
    private static final RenderTarget[] VIEWS = new RenderTarget[3]; // left, front, right
    private static int step;

    private static boolean on() {
        Minecraft mc = Minecraft.getInstance();
        return enabled && mc.player != null && mc.screen == null && !mc.options.hideGui
                && mc.options.getCameraType().isFirstPerson() && active;
    }

    /** horizontal angle covered by one third of the screen */
    private static float stripAngle() {
        var window = Minecraft.getInstance().getWindow();
        double aspect = (double) window.getWidth() / window.getHeight();
        return (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(FOV / 2)) * aspect / 3));
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov e) {
        if (on() && e.usedConfiguredFov()) e.setFOV(FOV);
    }

    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        if (on()) e.setYaw(e.getYaw() + SIDE[step] * stripAngle());
    }

    @SubscribeEvent
    public static void compose(RenderGuiEvent.Pre e) {
        if (!on()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height, strip = w / 3;
        for (int i = 0; i < 3; i++) {
            if (VIEWS[i] == null) VIEWS[i] = new TextureTarget(strip, h, false, Minecraft.ON_OSX);
            else if (VIEWS[i].width != strip || VIEWS[i].height != h) VIEWS[i].resize(strip, h, Minecraft.ON_OSX);
        }
        int left = (w - strip) / 2;
        copy(main.frameBufferId, left, left + strip, VIEWS[SIDE[step] + 1].frameBufferId, 0, strip, h);
        for (int i = 0; i < 3; i++)
            copy(VIEWS[i].frameBufferId, 0, strip, main.frameBufferId, i * strip, i == 2 ? w : (i + 1) * strip, h);
        main.bindWrite(true);
        step = (step + 1) % SIDE.length;
    }

    private static void copy(int from, int x0, int x1, int to, int dx0, int dx1, int h) {
        GlStateManager._glBindFramebuffer(36008, from);
        GlStateManager._glBindFramebuffer(36009, to);
        GlStateManager._glBlitFrameBuffer(x0, 0, x1, h, dx0, 0, dx1, h, 16384, 9729);
    }
}

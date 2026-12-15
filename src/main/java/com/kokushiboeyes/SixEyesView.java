package com.kokushiboeyes;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 6 eyes: the screen is split into 6 vertical parts, each one is a real view from its own eye. */
@Mod.EventBusSubscriber(modid = "kokushiboorigin", value = Dist.CLIENT)
public final class SixEyesView {
    static boolean enabled = true;
    static boolean active; // told by the server
    private static final int N = 6;
    private static final double FOV = 105; // vertical
    private static final RenderTarget[] VIEWS = new RenderTarget[N];
    private static int step;

    private static boolean on() {
        Minecraft mc = Minecraft.getInstance();
        return enabled && mc.player != null && mc.screen == null && !mc.options.hideGui
                && mc.options.getCameraType().isFirstPerson() && active;
    }

    private static float strip() {
        var w = Minecraft.getInstance().getWindow();
        double aspect = (double) w.getWidth() / w.getHeight();
        return (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(FOV / 2)) * aspect / N));
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov e) {
        if (on() && e.usedConfiguredFov()) e.setFOV(FOV);
    }

    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        if (on()) e.setYaw(e.getYaw() + (step - (N - 1) / 2f) * strip());
    }

    @SubscribeEvent
    public static void compose(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !on()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height, sw = w / N;
        for (int i = 0; i < N; i++) {
            if (VIEWS[i] == null) VIEWS[i] = new TextureTarget(sw, h, false, Minecraft.ON_OSX);
            else if (VIEWS[i].width != sw || VIEWS[i].height != h) VIEWS[i].resize(sw, h, Minecraft.ON_OSX);
        }
        int c = (w - sw) / 2;
        copy(main.frameBufferId, c, c + sw, VIEWS[step].frameBufferId, 0, sw, h);
        for (int i = 0; i < N; i++) copy(VIEWS[i].frameBufferId, 0, sw, main.frameBufferId, i * sw, (i + 1) * sw, h);
        main.bindWrite(true);
        step = (step + 1) % N;
    }

    @SubscribeEvent
    public static void borders(RenderGuiEvent.Pre e) {
        if (!on()) return;
        int gw = Minecraft.getInstance().getWindow().getGuiScaledWidth(), gh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        for (int i = 1; i < N; i++) {
            int x = gw * i / N;
            e.getGuiGraphics().fill(x - 1, 0, x + 1, gh, 0xFF200008);
        }
    }

    private static void copy(int from, int x0, int x1, int to, int dx0, int dx1, int h) {
        GlStateManager._glBindFramebuffer(36008, from);
        GlStateManager._glBindFramebuffer(36009, to);
        GlStateManager._glBlitFrameBuffer(x0, 0, x1, h, dx0, 0, dx1, h, 16384, 9729);
    }
}

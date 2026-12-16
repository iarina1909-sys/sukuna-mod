package com.kokushiboeyes;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Six eyes: three stacked on each side of the face. The screen is a grid of 2 columns x 3 rows, one real view per eye. */
@Mod.EventBusSubscriber(modid = "kokushiboorigin", value = Dist.CLIENT)
public final class SixEyesView {
    static boolean enabled = true;
    static boolean active; // told by the server
    private static final int C = 2, R = 3, N = C * R;
    private static final double FOV = 100; // vertical
    private static final RenderTarget[] VIEWS = new RenderTarget[N];
    private static int step;

    private static boolean on() {
        Minecraft mc = Minecraft.getInstance();
        return enabled && mc.player != null && mc.screen == null && !mc.options.hideGui
                && mc.options.getCameraType().isFirstPerson() && active;
    }

    /** {angle covered by one column, angle covered by one row} */
    private static float[] cell() {
        var w = Minecraft.getInstance().getWindow();
        double aspect = (double) w.getWidth() / w.getHeight(), t = Math.tan(Math.toRadians(FOV / 2));
        return new float[]{(float) Math.toDegrees(2 * Math.atan(t * aspect / C)), (float) Math.toDegrees(2 * Math.atan(t / R))};
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov e) {
        if (on() && e.usedConfiguredFov()) e.setFOV(FOV);
    }

    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        if (!on()) return;
        float[] a = cell();
        int col = step % C, row = step / C;
        e.setYaw(e.getYaw() + (col - (C - 1) / 2f) * a[0]);
        e.setPitch(Mth.clamp(e.getPitch() + (row - (R - 1) / 2f) * a[1], -90, 90));
    }

    @SubscribeEvent
    public static void compose(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !on()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height, cw = w / C, ch = h / R;
        for (int i = 0; i < N; i++) {
            if (VIEWS[i] == null) VIEWS[i] = new TextureTarget(cw, ch, false, Minecraft.ON_OSX);
            else if (VIEWS[i].width != cw || VIEWS[i].height != ch) VIEWS[i].resize(cw, ch, Minecraft.ON_OSX);
        }
        int sx = (w - cw) / 2, sy = (h - ch) / 2;
        copy(main.frameBufferId, sx, sy, sx + cw, sy + ch, VIEWS[step].frameBufferId, 0, 0, cw, ch);
        for (int i = 0; i < N; i++) {
            int dx = (i % C) * cw, dy = (R - 1 - i / C) * ch; // the framebuffer origin is bottom left
            copy(VIEWS[i].frameBufferId, 0, 0, cw, ch, main.frameBufferId, dx, dy, dx + cw, dy + ch);
        }
        main.bindWrite(true);
        step = (step + 1) % N;
    }

    @SubscribeEvent
    public static void borders(RenderGuiEvent.Pre e) {
        if (!on()) return;
        var win = Minecraft.getInstance().getWindow();
        int gw = win.getGuiScaledWidth(), gh = win.getGuiScaledHeight();
        e.getGuiGraphics().fill(gw / 2 - 1, 0, gw / 2 + 1, gh, 0xFF200008);
        for (int i = 1; i < R; i++) e.getGuiGraphics().fill(0, gh * i / R - 1, gw, gh * i / R + 1, 0xFF200008);
    }

    private static void copy(int from, int x0, int y0, int x1, int y1, int to, int dx0, int dy0, int dx1, int dy1) {
        GlStateManager._glBindFramebuffer(36008, from);
        GlStateManager._glBindFramebuffer(36009, to);
        GlStateManager._glBlitFrameBuffer(x0, y0, x1, y1, dx0, dy0, dx1, dy1, 16384, 9729);
    }
}

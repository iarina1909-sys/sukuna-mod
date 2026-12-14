package com.kokushiboeyes;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * One seamless, curved 250 degree view, like a wide field of vision. The world is rendered in
 * three directions (one per frame), then re-projected column by column onto a cylinder, so the
 * pictures join exactly. The hand is drawn normally on top afterwards.
 */
@Mod.EventBusSubscriber(modid = "kokushiboorigin", value = Dist.CLIENT)
public final class SixEyesView {
    static boolean enabled = true;
    static boolean active; // told by the server
    private static final double HALF = Math.toRadians(250 / 2.0);
    private static final double PART = HALF / 3;   // each render covers -PART..PART around its direction
    private static final int[] ORDER = {0, -1, 0, 1};
    private static final int COLUMNS = 320;
    private static final RenderTarget[] VIEWS = new RenderTarget[3];
    private static int step;

    private static boolean on() {
        Minecraft mc = Minecraft.getInstance();
        return enabled && mc.player != null && mc.screen == null && !mc.options.hideGui
                && mc.options.getCameraType().isFirstPerson() && active;
    }

    /** height of the cylinder that keeps the picture unstretched */
    private static double height() {
        var window = Minecraft.getInstance().getWindow();
        return HALF * window.getHeight() / window.getWidth();
    }

    /** tangent of half the vertical angle each render needs */
    private static double tan() { return height() / Math.cos(PART); }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov e) {
        if (on() && e.usedConfiguredFov()) e.setFOV(Math.toDegrees(2 * Math.atan(tan())));
    }

    /** Turns the camera sideways around its own up axis, which works when looking up or down too. */
    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        if (!on() || ORDER[step] == 0) return;
        double turn = ORDER[step] * 2 * PART;
        double yaw = Math.toRadians(e.getYaw()), pitch = Math.toRadians(e.getPitch());
        Vec3 f = forward(yaw, pitch), r = right(yaw), u = r.cross(f);
        Vec3 f2 = f.scale(Math.cos(turn)).add(r.scale(Math.sin(turn)));
        double yaw2 = Math.atan2(-f2.x, f2.z);
        double pitch2 = -Math.asin(Math.max(-1, Math.min(1, f2.y)));
        Vec3 r0 = right(yaw2), u0 = r0.cross(forward(yaw2, pitch2));
        e.setYaw((float) Math.toDegrees(yaw2));
        e.setPitch((float) Math.toDegrees(pitch2));
        e.setRoll(e.getRoll() + (float) Math.toDegrees(Math.atan2(u.dot(r0), u.dot(u0))));
    }

    private static Vec3 forward(double yaw, double pitch) {
        return new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
    }

    private static Vec3 right(double yaw) { return new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw)); }

    @SubscribeEvent
    public static void compose(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !on()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height;
        for (int i = 0; i < 3; i++) {
            if (VIEWS[i] == null) VIEWS[i] = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            else if (VIEWS[i].width != w || VIEWS[i].height != h) VIEWS[i].resize(w, h, Minecraft.ON_OSX);
        }
        copy(main.frameBufferId, 0, 0, w, h, VIEWS[ORDER[step] + 1].frameBufferId, 0, 0, w, h);

        double k = height(), tv = tan(), th = tv * w / h;
        for (int i = 0; i < COLUMNS; i++) {
            int x0 = i * w / COLUMNS, x1 = (i + 1) * w / COLUMNS;
            double a0 = ((double) x0 / w * 2 - 1) * HALF, a1 = ((double) x1 / w * 2 - 1) * HALF, mid = (a0 + a1) / 2;
            int side = mid < -PART ? -1 : mid > PART ? 1 : 0;
            double centre = side * 2 * PART;
            int s0 = (int) Math.round(w / 2.0 + Math.tan(a0 - centre) / th * w / 2.0);
            int s1 = (int) Math.round(w / 2.0 + Math.tan(a1 - centre) / th * w / 2.0);
            int half = (int) Math.round(Math.min(1, k / (Math.cos(mid - centre) * tv)) * h / 2.0);
            copy(VIEWS[side + 1].frameBufferId, s0, h / 2 - half, s1, h / 2 + half, main.frameBufferId, x0, 0, x1, h);
        }
        main.bindWrite(true);
        step = (step + 1) % ORDER.length;
    }

    private static void copy(int from, int x0, int y0, int x1, int y1, int to, int dx0, int dy0, int dx1, int dy1) {
        GlStateManager._glBindFramebuffer(36008, from);
        GlStateManager._glBindFramebuffer(36009, to);
        GlStateManager._glBlitFrameBuffer(x0, y0, x1, y1, dx0, dy0, dx1, dy1, 16384, 9729);
    }
}

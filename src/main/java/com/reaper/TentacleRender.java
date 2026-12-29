package com.reaper;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The Soul Killer tentacle: bursts out from behind the target, pierces through and pulls back. */
@Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT)
public final class TentacleRender {
    private static final ResourceLocation TEX = new ResourceLocation("reaper", "textures/misc/tentacle.png");
    private static final int LIFE = 20, SEGS = 16;
    private static final double LENGTH = 4.8;
    private record Fx(Vec3 start, Vec3 dir, long birth) { }
    private static final List<Fx> FX = new CopyOnWriteArrayList<>();

    static void add(ReaperMod.Pierce m) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        FX.add(new Fx(new Vec3(m.x(), m.y(), m.z()), new Vec3(m.dx(), m.dy(), m.dz()), mc.level.getGameTime()));
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { FX.clear(); }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || FX.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        var buf = mc.renderBuffers().bufferSource();
        RenderType rt = RenderType.entityCutoutNoCull(TEX);
        VertexConsumer vc = buf.getBuffer(rt);
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        PoseStack.Pose last = ps.last();
        for (Fx fx : FX) {
            double age = mc.level.getGameTime() - fx.birth + e.getPartialTick();
            if (age > LIFE) { FX.remove(fx); continue; }
            double f = age < 6 ? age / 6 : age < 13 ? 1 : 1 - (age - 13) / (LIFE - 13); // bursts out fast, stays, pulls back
            draw(vc, last.pose(), last.normal(), mc, fx, f, age);
        }
        ps.popPose();
        buf.endBatch(rt);
    }

    private static void draw(VertexConsumer vc, Matrix4f m, Matrix3f n, Minecraft mc, Fx fx, double f, double age) {
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(fx.start()));
        Vec3 d = fx.dir().normalize();
        Vec3 side = d.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(d).normalize();
        Vec3[] pts = new Vec3[SEGS + 1];
        for (int i = 0; i <= SEGS; i++) {
            double t = i / (double) SEGS;
            double wave = t * 0.55;
            pts[i] = fx.start().add(d.scale(t * LENGTH * f))
                    .add(side.scale(Math.sin(age * 0.7 + i * 0.8) * 0.16 * wave * f))
                    .add(up.scale(Math.cos(age * 0.6 + i * 0.7) * 0.12 * wave * f));
        }
        for (int i = 0; i < SEGS; i++) {
            float ra = (float) (0.2 * (1 - 0.85 * i / SEGS)), rb = (float) (0.2 * (1 - 0.85 * (i + 1) / SEGS));
            prism(vc, m, n, pts[i], pts[i + 1], ra, rb, light);
            if (i % 3 == 1 && i < SEGS - 1) { // bone spikes
                Vec3 dd = pts[i + 1].subtract(pts[i]).normalize();
                Vec3 o = dd.cross(new Vec3(0, 1, 0)).normalize().scale(0.22 * f);
                spike(vc, m, n, pts[i + 1], o, ra * 0.5f, light);
                spike(vc, m, n, pts[i + 1], o.scale(-1), ra * 0.5f, light);
            }
        }
        spike(vc, m, n, pts[SEGS], pts[SEGS].subtract(pts[SEGS - 1]).normalize().scale(0.45), 0.07f, light);
    }

    private static void prism(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 a, Vec3 b, float ra, float rb, int light) {
        Vec3 d = b.subtract(a).normalize();
        Vec3 u = d.cross(Math.abs(d.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 v = d.cross(u);
        Vec3[] ca = ring(a, u, v, ra), cb = ring(b, u, v, rb);
        for (int i = 0; i < 4; i++) quad(vc, m, n, ca[i], ca[(i + 1) % 4], cb[(i + 1) % 4], cb[i], light);
    }

    private static Vec3[] ring(Vec3 c, Vec3 u, Vec3 v, float r) {
        return new Vec3[]{c.add(u.scale(r)).add(v.scale(r)), c.add(u.scale(-r)).add(v.scale(r)),
                c.add(u.scale(-r)).add(v.scale(-r)), c.add(u.scale(r)).add(v.scale(-r))};
    }

    private static void spike(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 at, Vec3 out, float w, int light) {
        if (out.lengthSqr() < 1.0E-6) return;
        Vec3 d = out.normalize();
        Vec3 u = d.cross(new Vec3(0, 1, 0)).normalize(), v = d.cross(u);
        Vec3[] r = ring(at, u, v, w);
        Vec3 tip = at.add(out);
        for (int i = 0; i < 4; i++) quad(vc, m, n, r[i], r[(i + 1) % 4], tip, tip, light);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int light) {
        Vec3 nr = p1.subtract(p0).cross(p3.subtract(p0));
        if (nr.lengthSqr() < 1.0E-12) nr = p1.subtract(p0).cross(p2.subtract(p0));
        nr = nr.lengthSqr() < 1.0E-12 ? new Vec3(0, 1, 0) : nr.normalize();
        vert(vc, m, n, p0, 0, 0, nr, light);
        vert(vc, m, n, p1, 1, 0, nr, light);
        vert(vc, m, n, p2, 1, 1, nr, light);
        vert(vc, m, n, p3, 0, 1, nr, light);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p, float u, float v, Vec3 nr, int light) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, (float) nr.x, (float) nr.y, (float) nr.z).endVertex();
    }
}

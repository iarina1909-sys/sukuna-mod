package com.kokushiboeyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Draws the monster form of Kokushibo: horns and a bundle of flesh tentacles with eyes, built from boxes. */
@Mod.EventBusSubscriber(modid = "kokushiboorigin", value = Dist.CLIENT)
public final class MonsterRender {
    private static final ResourceLocation TEX = new ResourceLocation("kokushiboorigin", "textures/misc/kmonster.png");
    private static final int FLESH = 0, BONE = 1, EYE = 2;
    private static final int TENTACLES = 8;
    static final Set<Integer> MONSTERS = ConcurrentHashMap.newKeySet();
    /** key entity*8+tentacle -> {target entity id, game time when the lash ends} */
    static final Map<Long, long[]> LASH = new ConcurrentHashMap<>();

    static boolean tentacleMode;

    static void onState(int entity, boolean koku, boolean monster, boolean tentacle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && entity == mc.player.getId()) {
            SixEyesView.active = koku;
            tentacleMode = monster && tentacle;
            if (monster && !MONSTERS.contains(entity)) mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(MonsterInput.hint()), false);
        }
        if (monster) MONSTERS.add(entity); else MONSTERS.remove(entity);
    }

    static void onLash(int entity, int target, int tentacle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long end = mc.level.getGameTime() + 6;
        LASH.put(entity * 8L + tentacle, new long[]{target, end});
        LASH.put(entity * 8L + tentacle + 1, new long[]{target, end});
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        MONSTERS.clear();
        LASH.clear();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || MONSTERS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick();
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        var buf = mc.renderBuffers().bufferSource();
        RenderType rt = RenderType.entityCutoutNoCull(TEX);
        VertexConsumer vc = buf.getBuffer(rt);
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        PoseStack.Pose last = ps.last();
        for (int id : MONSTERS) {
            Entity en = mc.level.getEntity(id);
            if (!(en instanceof Player p) || !p.isAlive() || p.isSpectator() || p.isInvisible()) continue;
            boolean firstPerson = p == mc.player && mc.options.getCameraType().isFirstPerson();
            draw(vc, last.pose(), last.normal(), mc, p, pt, firstPerson);
        }
        ps.popPose();
        buf.endBatch(rt);
    }

    private static void draw(VertexConsumer vc, Matrix4f m, Matrix3f n, Minecraft mc, Player p, float pt, boolean firstPerson) {
        double x = Mth.lerp(pt, p.xo, p.getX()), y = Mth.lerp(pt, p.yo, p.getY()), z = Mth.lerp(pt, p.zo, p.getZ());
        double yaw = Math.toRadians(Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot));
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        double h = p.isCrouching() ? 0.85 : 1.0;
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(x, y + 1, z));
        double time = mc.level.getGameTime() + pt;
        Vec3 origin = new Vec3(x, y, z);

        for (int k = 0; k < TENTACLES; k++) {
            double th = (k - (TENTACLES - 1) / 2.0) * 0.45;
            Vec3 base = origin.add(0, (1.1 + 0.1 * (k % 2)) * h, 0).add(side.scale(Math.sin(th) * 0.35)).add(fwd.scale(-0.2));
            Vec3 dir = fwd.scale(-Math.cos(th) * 0.8).add(side.scale(Math.sin(th) * 1.5)).add(0, 0.7 + 0.15 * (k % 2), 0).normalize();
            Vec3 target = null;
            long[] lash = LASH.get(p.getId() * 8L + k);
            if (lash != null) {
                if (lash[1] < mc.level.getGameTime()) LASH.remove(p.getId() * 8L + k);
                else {
                    Entity t = mc.level.getEntity((int) lash[0]);
                    if (t != null) target = t.getPosition(pt).add(0, t.getBbHeight() * 0.5, 0);
                }
            }
            if (target != null) tentacle(vc, m, n, base, dir, target, time, k, light);
        }

        // broad spotted flesh fronds rising from the back, like wings (three per side)
        if (!firstPerson) for (int sd = -1; sd <= 1; sd += 2)
            for (int j = 0; j < 3; j++) { // never in first person, so the view stays free
                Vec3 base = origin.add(0, (1.3 + 0.1 * j) * h, 0).add(side.scale(sd * (0.3 + 0.15 * j))).add(fwd.scale(-0.2));
                Vec3 dir = side.scale(sd * (0.8 + 0.3 * j)).add(0, 0.9, 0).add(fwd.scale(-0.12)).normalize();
                frond(vc, m, n, base, dir, side, fwd, sd, 2.8 - 0.45 * j, 0.55 - 0.06 * j, time, sd * 3 + j, light);
            }

        if (!firstPerson) {
            Vec3 head = origin.add(0, 1.62 * h, 0);
            for (int s = -1; s <= 1; s += 2) {
                // thick crescent horns: out and up from the temples, the tips bend up and inward
                horn(vc, m, n, head.add(side.scale(0.23 * s)).add(0, 0.12, 0).add(fwd.scale(0.03)), side.scale(0.85 * s).add(0, 0.5, 0).add(fwd.scale(0.15)).normalize(),
                        side.scale(-0.075 * s).add(0, 0.095, 0), 9, 0.1, 0.13f, light);
                // small horns on the forehead
                horn(vc, m, n, head.add(side.scale(0.12 * s)).add(fwd.scale(-0.05)).add(0, 0.28, 0), side.scale(0.35 * s).add(0, 1, 0).add(fwd.scale(-0.2)).normalize(),
                        side.scale(-0.03 * s).add(fwd.scale(0.04)), 6, 0.09, 0.07f, light);
            }
        }
    }

    /** A thick spiky tentacle that curves outward and then hooks back in. */
    private static void frond(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 base, Vec3 dir0, Vec3 side, Vec3 fwd, int sd,
                              double length, double halfWidth, double time, double seed, int light) {
        final int segs = 14;
        double segLen = length / segs;
        Vec3[] pts = new Vec3[segs + 1];
        pts[0] = base;
        Vec3 d = dir0, p = base;
        for (int i = 1; i <= segs; i++) {
            double t = i / (double) segs;
            double sway = Math.sin(time * 0.07 + seed + i * 0.35) * 0.04;
            Vec3 bend = side.scale(sd * (t < 0.45 ? 0.07 : -0.12)).add(fwd.scale(-0.015 + sway)).add(0, t < 0.45 ? 0.0 : -0.035, 0);
            d = d.add(bend).normalize();
            p = p.add(d.scale(segLen));
            pts[i] = p;
        }
        // thick, round, brown tentacle with bone spikes all around
        float r0 = (float) (halfWidth * 0.45);
        for (int i = 0; i < segs; i++) {
            double t0 = i / (double) segs, t1 = (i + 1) / (double) segs;
            prism(vc, m, n, pts[i], pts[i + 1], r0 * (1 - 0.88f * (float) t0), r0 * (1 - 0.88f * (float) t1), FLESH, light);
            if (i % 2 == 1 && i < segs - 1) {
                Vec3 dd = pts[i + 1].subtract(pts[i]).normalize();
                Vec3 o1 = dd.cross(new Vec3(0, 1, 0)).normalize();
                Vec3 o2 = dd.cross(o1).normalize();
                double len = 0.26 * (1 - 0.6 * t0);
                float w = r0 * (1 - 0.88f * (float) t0) * 0.6f;
                spike(vc, m, n, pts[i], o1.scale(len), w, light);
                spike(vc, m, n, pts[i], o1.scale(-len), w, light);
                spike(vc, m, n, pts[i], o2.scale(len), w, light);
                spike(vc, m, n, pts[i], o2.scale(-len), w, light);
            }
            if (i == 4 || i == 8) { // side branches
                Vec3 dd = pts[i + 1].subtract(pts[i]).normalize();
                Vec3 o1 = dd.cross(new Vec3(0, 1, 0)).normalize().scale(i == 4 ? 1 : -1);
                Vec3[] br = chain(vc, m, n, pts[i], dd.add(o1.scale(0.9)).normalize(), 6, 0.2, r0 * 0.55f, time, seed + i, light, 0.05);
                for (int q = 1; q < br.length - 1; q += 2) spike(vc, m, n, br[q], br[q].subtract(br[q - 1]).cross(new Vec3(0, 1, 0)).normalize().scale(0.14), 0.04f, light);
                spike(vc, m, n, br[br.length - 1], br[br.length - 1].subtract(br[br.length - 2]).normalize().scale(0.18), 0.04f, light);
            }
        }
        spike(vc, m, n, pts[segs], pts[segs].subtract(pts[segs - 1]).normalize().scale(0.3), r0 * 0.3f, light);
    }

    private static void horn(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 base, Vec3 dir, Vec3 curl, int segs, double len, float r0, int light) {
        Vec3 p = base, d = dir;
        for (int i = 0; i < segs; i++) {
            Vec3 q = p.add(d.scale(len));
            float ra = r0 * (1 - 0.88f * i / segs), rb = r0 * (1 - 0.88f * (i + 1) / segs);
            prism(vc, m, n, p, q, ra, rb, BONE, light);
            if (i % 3 == 1 && i < segs - 2) prism(vc, m, n, p.add(d.scale(len * 0.4)), p.add(d.scale(len * 0.6)), ra * 1.25f, ra * 1.25f, BONE, light); // ridges
            d = d.add(curl).normalize();
            p = q;
        }
    }

    /** One chain of boxes that waves; returns its points. */
    private static Vec3[] chain(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 start, Vec3 dir0, int segs, double segLen, float r0,
                                double time, double seed, int light, double droop) {
        Vec3[] pts = new Vec3[segs + 1];
        pts[0] = start;
        Vec3 d = dir0, p = start;
        for (int i = 1; i <= segs; i++) {
            double ph = time * 0.13 + seed + i * 0.5;
            Vec3 sd = d.cross(Math.abs(d.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
            d = d.add(sd.scale(Math.sin(ph) * 0.15)).add(0, Math.cos(ph * 0.8) * 0.09 - droop, 0).normalize();
            p = p.add(d.scale(segLen));
            pts[i] = p;
        }
        for (int i = 0; i < segs; i++) {
            float ra = r0 * (1 - 0.85f * i / segs), rb = r0 * (1 - 0.85f * (i + 1) / segs);
            prism(vc, m, n, pts[i], pts[i + 1], ra, rb, FLESH, light);
        }
        return pts;
    }

    private static void tentacle(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 base, Vec3 dir0, Vec3 target,
                                 double time, int k, int light) {
        final int segs = 18;
        if (target != null) { // the lash: a thick straight tentacle to the victim
            Vec3[] pts = new Vec3[segs + 1];
            for (int i = 0; i <= segs; i++) {
                double t = i / (double) segs;
                pts[i] = base.add(target.subtract(base).scale(t)).add(0, Math.sin(Math.PI * t) * 0.35, 0);
            }
            for (int i = 0; i < segs; i++)
                prism(vc, m, n, pts[i], pts[i + 1], 0.12f * (1 - 0.6f * i / segs), 0.12f * (1 - 0.6f * (i + 1) / segs), FLESH, light);
            cube(vc, m, n, pts[segs], 0.09f, EYE, light);
            return;
        }
        Vec3[] pts = chain(vc, m, n, base, dir0, segs, 0.3, 0.16f, time, k * 1.7, light, 0.04);
        // two side branches, like the leaf-shaped growths of the real form
        for (int j = 0; j < 2; j++) {
            int at = 5 + j * 5;
            Vec3 d = pts[at + 1].subtract(pts[at]).normalize();
            Vec3 sd = d.cross(new Vec3(0, 1, 0)).normalize().scale(j == 0 ? 1 : -1);
            Vec3 bd = d.add(sd.scale(0.9)).normalize();
            Vec3[] br = chain(vc, m, n, pts[at], bd, 8 - j * 2, 0.26, 0.09f, time, k * 2.3 + j * 4, light, 0.05);
            cube(vc, m, n, br[br.length - 1], 0.07f, EYE, light);
            spike(vc, m, n, pts[at], sd.scale(0.2), 0.05f, light);
        }
        for (int i = 3; i < segs - 1; i += 4) { // bone spikes
            Vec3 out = pts[i + 1].subtract(pts[i]).cross(new Vec3(0, 1, 0)).normalize().scale(0.16);
            spike(vc, m, n, pts[i + 1], out, 0.05f, light);
            spike(vc, m, n, pts[i + 1], out.scale(-1), 0.05f, light);
        }
        cube(vc, m, n, pts[segs].add(pts[segs].subtract(pts[segs - 1]).normalize().scale(0.06)), 0.08f, EYE, light);
        cube(vc, m, n, pts[segs / 2], 0.055f, EYE, light);
        if (k % 2 == 0) cube(vc, m, n, pts[3], 0.05f, EYE, light);
    }

    // ----------------------------------------------------------------- geometry helpers

    private static void prism(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 a, Vec3 b, float ra, float rb, int tex, int light) {
        Vec3 d = b.subtract(a).normalize();
        Vec3 u = d.cross(Math.abs(d.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 v = d.cross(u);
        Vec3[] ca = ring(a, u, v, ra), cb = ring(b, u, v, rb);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            quad(vc, m, n, ca[i], ca[j], cb[j], cb[i], tex, light);
        }
    }

    private static Vec3[] ring(Vec3 c, Vec3 u, Vec3 v, float r) {
        return new Vec3[]{c.add(u.scale(r)).add(v.scale(r)), c.add(u.scale(-r)).add(v.scale(r)),
                c.add(u.scale(-r)).add(v.scale(-r)), c.add(u.scale(r)).add(v.scale(-r))};
    }

    private static void spike(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 at, Vec3 out, float w, int light) {
        Vec3 d = out.normalize();
        Vec3 u = d.cross(new Vec3(0, 1, 0)).normalize(), v = d.cross(u);
        Vec3[] r = ring(at, u, v, w);
        Vec3 tip = at.add(out);
        for (int i = 0; i < 4; i++) quad(vc, m, n, r[i], r[(i + 1) % 4], tip, tip, BONE, light);
    }

    private static void cube(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 c, float s, int tex, int light) {
        Vec3 ex = new Vec3(s, 0, 0), ey = new Vec3(0, s, 0), ez = new Vec3(0, 0, s);
        quad(vc, m, n, c.add(ex).add(ey).add(ez), c.subtract(ex).add(ey).add(ez), c.subtract(ex).subtract(ey).add(ez), c.add(ex).subtract(ey).add(ez), tex, light);
        quad(vc, m, n, c.add(ex).add(ey).subtract(ez), c.subtract(ex).add(ey).subtract(ez), c.subtract(ex).subtract(ey).subtract(ez), c.add(ex).subtract(ey).subtract(ez), tex, light);
        quad(vc, m, n, c.add(ex).add(ey).add(ez), c.add(ex).add(ey).subtract(ez), c.add(ex).subtract(ey).subtract(ez), c.add(ex).subtract(ey).add(ez), tex, light);
        quad(vc, m, n, c.subtract(ex).add(ey).add(ez), c.subtract(ex).add(ey).subtract(ez), c.subtract(ex).subtract(ey).subtract(ez), c.subtract(ex).subtract(ey).add(ez), tex, light);
        quad(vc, m, n, c.add(ex).add(ey).add(ez), c.subtract(ex).add(ey).add(ez), c.subtract(ex).add(ey).subtract(ez), c.add(ex).add(ey).subtract(ez), tex, light);
        quad(vc, m, n, c.add(ex).subtract(ey).add(ez), c.subtract(ex).subtract(ey).add(ez), c.subtract(ex).subtract(ey).subtract(ez), c.add(ex).subtract(ey).subtract(ez), tex, light);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int tex, int light) {
        Vec3 nr = p1.subtract(p0).cross(p3.subtract(p0));
        if (nr.lengthSqr() < 1.0E-12) nr = p1.subtract(p0).cross(p2.subtract(p0));
        nr = nr.lengthSqr() < 1.0E-12 ? new Vec3(0, 1, 0) : nr.normalize();
        float u0 = tex / 3f + 0.004f, u1 = (tex + 1) / 3f - 0.004f;
        vert(vc, m, n, p0, u0, 0, nr, light);
        vert(vc, m, n, p1, u1, 0, nr, light);
        vert(vc, m, n, p2, u1, 1, nr, light);
        vert(vc, m, n, p3, u0, 1, nr, light);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p, float u, float v, Vec3 nr, int light) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, (float) nr.x, (float) nr.y, (float) nr.z).endVertex();
    }
}

package com.reaper;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Dark wings for the awakened Reaper and the full dragon model for Dragon Return (all drawn by hand, no model files). */
public final class UltRender {
    static final ResourceLocation WINGS = new ResourceLocation("reaper", "textures/entity/wings.png");
    static final ResourceLocation WINGS2 = new ResourceLocation("reaper", "textures/entity/wings_void.png");
    static final ResourceLocation HALO = new ResourceLocation("reaper", "textures/entity/halo.png");
    static final ResourceLocation DRAGON = new ResourceLocation("reaper", "textures/entity/dragon.png");
    static final ResourceLocation EYE = new ResourceLocation("reaper", "textures/entity/dragon_eye.png");
    private static final int FULL_BRIGHT = 15728880;
    private static int cr = 255, cg = 255, cb = 255; // vertex colour used for the halo
    private static float vlo = 0F, vhi = 1F; // texture band used by the next quads

    // ------------------------------------------------------------------ geometry helpers
    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int light, Vec3 hint) {
        Vec3 n = b.subtract(a).cross(d.subtract(a));
        if (n.lengthSqr() < 1.0E-12) n = c.subtract(a).cross(d.subtract(a));
        n = n.lengthSqr() < 1.0E-12 ? new Vec3(0, 1, 0) : n.normalize();
        if (hint != null && n.dot(hint) < 0) n = n.scale(-1);
        Matrix4f m = pose.pose();
        Matrix3f nm = pose.normal();
        v(vc, m, nm, a, 0, 0, n, light);
        v(vc, m, nm, b, 1, 0, n, light);
        v(vc, m, nm, c, 1, 1, n, light);
        v(vc, m, nm, d, 0, 1, n, light);
    }

    private static void v(VertexConsumer vc, Matrix4f m, Matrix3f nm, Vec3 p, float u, float vv, Vec3 n, int light) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(cr, cg, cb, 255).uv(u, vlo + vv * (vhi - vlo))
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
    }

    private static void box(VertexConsumer vc, PoseStack ps, double x0, double y0, double z0, double x1, double y1, double z1, int light) {
        PoseStack.Pose p = ps.last();
        Vec3 c = new Vec3((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2);
        Vec3[] q = {new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), new Vec3(x1, y1, z0), new Vec3(x0, y1, z0),
                new Vec3(x0, y0, z1), new Vec3(x1, y0, z1), new Vec3(x1, y1, z1), new Vec3(x0, y1, z1)};
        int[][] f = {{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}};
        for (int[] i : f) {
            Vec3 mid = q[i[0]].add(q[i[1]]).add(q[i[2]]).add(q[i[3]]).scale(0.25);
            quad(vc, p, q[i[0]], q[i[1]], q[i[2]], q[i[3]], light, mid.subtract(c));
        }
    }

    private static Vec3 wp(double x, double y, double size, int side, double up, double flap) {
        double c = Math.cos(flap), sn = Math.sin(flap);
        double rx = x * c - y * sn, ry = x * sn + y * c;
        return new Vec3(side * rx * size, up * ry * size, 0.1 * x * size);
    }

    private static void bone(VertexConsumer vc, PoseStack.Pose p, Vec3 a, Vec3 b, double t, int light) {
        Vec3 d = b.subtract(a);
        if (d.lengthSqr() < 1.0E-8) return;
        Vec3 n1 = d.cross(new Vec3(0, 0, 1)), n2 = d.cross(n1);
        n1 = n1.lengthSqr() < 1.0E-10 ? new Vec3(0, t, 0) : n1.normalize().scale(t);
        n2 = n2.lengthSqr() < 1.0E-10 ? new Vec3(0, 0, t) : n2.normalize().scale(t);
        quad(vc, p, a.add(n1), a.subtract(n1), b.subtract(n1.scale(0.5)), b.add(n1.scale(0.5)), light, null);
        quad(vc, p, a.add(n2), a.subtract(n2), b.subtract(n2.scale(0.5)), b.add(n2.scale(0.5)), light, null);
    }

    /** A bat / dragon wing: arm with elbow and wrist, four finger bones, a scalloped membrane and a claw. up = -1 in the player layer (y points down), +1 in the dragon model. */
    private static void dragonWing(VertexConsumer vc, PoseStack ps, int light, int side, double flap, double size, double up) {
        PoseStack.Pose p = ps.last();
        double[] ang = {55, 22, -10, -42}, len = {0.95, 1.2, 1.1, 0.8};
        Vec3 s0 = wp(0, 0, size, side, up, flap), e = wp(0.7, 0.55, size, side, up, flap), w = wp(1.5, 0.95, size, side, up, flap);
        double wx = 1.5, wy = 0.95;
        Vec3[] tip = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            double r = Math.toRadians(ang[i]);
            tip[i] = wp(wx + Math.cos(r) * len[i], wy + Math.sin(r) * len[i], size, side, up, flap);
        }
        vlo = 0F; vhi = 0.7F; // membrane band of the texture
        for (int i = 0; i < 3; i++) {
            Vec3 mid = tip[i].add(tip[i + 1]).scale(0.5);
            Vec3 m = mid.add(w.subtract(mid).scale(0.22));
            quad(vc, p, w, tip[i], m, m, light, null);
            quad(vc, p, w, m, tip[i + 1], tip[i + 1], light, null);
        }
        Vec3 mid = tip[3].add(s0).scale(0.5), m = mid.add(w.subtract(mid).scale(0.22));
        quad(vc, p, w, tip[3], m, m, light, null);
        quad(vc, p, w, m, s0, s0, light, null);
        quad(vc, p, s0, e, w, w, light, null);
        vlo = 0.75F; vhi = 1F; // bone band
        bone(vc, p, s0, e, 0.05 * size, light);
        bone(vc, p, e, w, 0.04 * size, light);
        for (int i = 0; i < 4; i++) bone(vc, p, w, tip[i], 0.022 * size, light);
        Vec3 ct = wp(wx + 0.16, wy + 0.42, size, side, up, flap); // thumb claw
        bone(vc, p, w, ct, 0.035 * size, light);
        vlo = 0F; vhi = 1F;
    }

    /** Eye / halo colour by form and mode: creator gold, death red, void cyan, shadow monarch purple. */
    private static void setCol(int f, int eye) {
        if ((f & 8) != 0) { if ((f & 32) != 0) { cr = 170; cg = 70; cb = 255; } else { cr = 90; cg = 230; cb = 255; } }
        else if ((f & 16) != 0) { cr = 255; cg = 205; cb = 70; }
        else { cr = 255; cg = eye == 1 ? 30 : 40; cb = eye == 1 ? 40 : 60; }
    }

    // ------------------------------------------------------------------ wings layer
    static final class WingsLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        WingsLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float ls, float lsa, float pt, float age, float yaw, float pitch) {
            int f = UltClient.flags(p.getUUID());
            if ((f & 1) == 0 || (f & 2) != 0 || p.isInvisible()) return;
            boolean void2 = (f & 8) != 0;
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(void2 ? WINGS2 : WINGS));
            boolean air = !p.onGround();
            double flap = air ? Math.sin(age * 0.35) * 0.5 : Math.sin(age * 0.08) * 0.08;
            for (int side = -1; side <= 1; side += 2) {
                ps.pushPose(); // big upper wing
                ps.translate(side * 0.13, 0.12, 0.16);
                dragonWing(vc, ps, light, side, flap * 0.8, 0.85, -1);
                ps.popPose();
                ps.pushPose(); // smaller lower wing
                ps.translate(side * 0.1, 0.32, 0.17);
                dragonWing(vc, ps, light, side, flap * 0.6 - 0.35, 0.55, -1);
                ps.popPose();
            }
            // glowing eyes
            VertexConsumer ev = buf.getBuffer(RenderType.entityCutoutNoCull(HALO));
            setCol(f, 1);
            for (int side = -1; side <= 1; side += 2) {
                double x0 = side * 0.19, x1 = side * 0.06;
                quad(ev, ps.last(), new Vec3(x0, -0.2, -0.255), new Vec3(x1, -0.2, -0.255), new Vec3(x1, -0.14, -0.255), new Vec3(x0, -0.14, -0.255), FULL_BRIGHT, new Vec3(0, 0, -1));
            }
            cr = 255; cg = 255; cb = 255;
            // the halo of a god: a bright ring behind the head
            VertexConsumer hv = buf.getBuffer(RenderType.entityCutoutNoCull(HALO));
            setCol(f, 0);
            ps.pushPose();
            ps.translate(0, -0.3, 0.3);
            ps.mulPose(Axis.ZP.rotationDegrees(age * 1.5F));
            PoseStack.Pose pose = ps.last();
            for (int i = 0; i < 24; i++) {
                double a0 = i * Math.PI / 12, a1 = (i + 1) * Math.PI / 12;
                Vec3 o0 = new Vec3(Math.cos(a0) * 0.62, Math.sin(a0) * 0.62, 0), o1 = new Vec3(Math.cos(a1) * 0.62, Math.sin(a1) * 0.62, 0);
                Vec3 i0 = new Vec3(Math.cos(a0) * 0.53, Math.sin(a0) * 0.53, 0), i1 = new Vec3(Math.cos(a1) * 0.53, Math.sin(a1) * 0.53, 0);
                quad(hv, pose, o0, o1, i1, i0, FULL_BRIGHT, null);
            }
            for (int i = 0; i < 8; i++) { // rays between the ring and the head
                double a0 = i * Math.PI / 4;
                Vec3 d0 = new Vec3(Math.cos(a0), Math.sin(a0), 0);
                Vec3 side = new Vec3(-d0.y, d0.x, 0).scale(0.035);
                quad(hv, pose, d0.scale(0.66).add(side), d0.scale(0.66).subtract(side), d0.scale(0.86).subtract(side), d0.scale(0.86).add(side), FULL_BRIGHT, null);
            }
            ps.popPose();
            cr = 255; cg = 255; cb = 255;
        }
    }

    // ------------------------------------------------------------------ dragon
    private static void dragon(RenderPlayerEvent.Pre e, AbstractClientPlayer p, int flags) {
        PoseStack ps = e.getPoseStack();
        MultiBufferSource buf = e.getMultiBufferSource();
        int light = e.getPackedLight();
        float pt = e.getPartialTick();
        float bodyYaw = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
        float headYaw = Mth.clamp(Mth.rotLerp(pt, p.yHeadRotO, p.yHeadRot) - bodyYaw, -60, 60);
        float pitch = Mth.clamp(Mth.lerp(pt, p.xRotO, p.getXRot()), -40, 40);
        float age = p.tickCount + pt;
        float ls = p.walkAnimation.position(pt), lsa = Math.min(1.0F, p.walkAnimation.speed(pt));
        float atk = p.getAttackAnim(pt);
        boolean air = !p.onGround();
        double jaw = (flags & 4) != 0 ? 0.6 + Math.sin(age * 0.8) * 0.1 : Math.sin(atk * Math.PI) * 0.5;

        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw)); // the dragon faces -z here
        ps.scale(1.8F, 1.8F, 1.8F);
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(DRAGON));
        // torso: a broad chest and a narrower hip, with a row of spines along the back
        box(vc, ps, -0.44, 0.58, -0.85, 0.44, 1.32, 0.0, light);
        box(vc, ps, -0.36, 0.6, 0.0, 0.36, 1.22, 0.85, light);
        box(vc, ps, -0.3, 0.52, -0.7, 0.3, 0.6, 0.6, light); // belly
        for (int i = 0; i < 7; i++) {
            double z = -0.7 + i * 0.22, h = i < 3 ? 1.32 : 1.24;
            box(vc, ps, -0.03, h, z, 0.03, h + 0.16 - i * 0.012, z + 0.1, light);
        }
        // neck: five segments in an S curve
        double[] pit = {28, 18, -4, -14, -22};
        ps.pushPose();
        ps.translate(0, 1.05, -0.8);
        for (int i = 0; i < 5; i++) {
            ps.mulPose(Axis.XP.rotationDegrees((float) pit[i]));
            double w = 0.21 - i * 0.012;
            box(vc, ps, -w, -w, -0.45, w, w, 0.02, light);
            box(vc, ps, -0.025, w, -0.38, 0.025, w + 0.1, -0.22, light);
            ps.translate(0, 0, -0.4);
        }
        ps.mulPose(Axis.YP.rotationDegrees(headYaw));
        ps.mulPose(Axis.XP.rotationDegrees(-pitch * 0.6F));
        box(vc, ps, -0.22, -0.14, -0.36, 0.22, 0.2, 0.1, light);      // skull
        box(vc, ps, -0.15, -0.1, -0.85, 0.15, 0.1, -0.36, light);     // snout
        for (int s = -1; s <= 1; s += 2) {
            box(vc, ps, s * 0.07 - 0.02, 0.1, -0.83, s * 0.07 + 0.02, 0.14, -0.76, light); // nostrils
            box(vc, ps, s * 0.22 - 0.05, 0.16, -0.38, s * 0.1 + 0.05, 0.25, -0.12, light); // brow ridges
            box(vc, ps, s * 0.19 - 0.04, 0.16, 0.0, s * 0.19 + 0.04, 0.46, 0.09, light);    // horn, lower part
            box(vc, ps, s * 0.2 - 0.03, 0.42, 0.07, s * 0.2 + 0.03, 0.62, 0.3, light);      // horn, swept back
            box(vc, ps, s * 0.26 - 0.03, -0.05, -0.05, s * 0.26 + 0.01, 0.07, 0.12, light); // cheek spike
            for (int k = 0; k < 4; k++) box(vc, ps, s * 0.13 - 0.015, -0.17, -0.8 + k * 0.1, s * 0.13 + 0.015, -0.1, -0.76 + k * 0.1, light); // upper teeth
        }
        ps.pushPose(); // lower jaw
        ps.translate(0, -0.1, 0.05);
        ps.mulPose(Axis.XP.rotation((float) -jaw));
        box(vc, ps, -0.16, -0.08, -0.8, 0.16, 0.0, 0.05, light);
        for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 3; k++) box(vc, ps, s * 0.12 - 0.015, 0.0, -0.74 + k * 0.12, s * 0.12 + 0.015, 0.06, -0.7 + k * 0.12, light);
        ps.popPose();
        VertexConsumer ev = buf.getBuffer(RenderType.entityCutoutNoCull(EYE));
        for (int s = -1; s <= 1; s += 2) box(ev, ps, s * 0.22 - 0.012, 0.06, -0.3, s * 0.22 + 0.012, 0.15, -0.16, FULL_BRIGHT);
        ps.popPose();
        // tail: twelve swaying segments with spikes and a spade at the end
        ps.pushPose();
        ps.translate(0, 0.95, 0.8);
        for (int i = 0; i < 12; i++) {
            ps.mulPose(Axis.YP.rotation((float) (Math.sin(age * 0.1 - i * 0.5) * 0.1 * (1 + lsa))));
            ps.mulPose(Axis.XP.rotationDegrees(-1.5F));
            double s = Math.max(0.08, 0.42 - i * 0.03);
            box(vc, ps, -s / 2, -s * 0.4, 0, s / 2, s * 0.4, 0.52, light);
            if (i < 10) box(vc, ps, -0.02, s * 0.4, 0.1, 0.02, s * 0.4 + 0.1, 0.36, light);
            ps.translate(0, 0, 0.5);
        }
        box(vc, ps, -0.17, -0.02, 0, 0.17, 0.02, 0.3, light);
        box(vc, ps, -0.08, -0.02, 0.3, 0.08, 0.02, 0.52, light);
        ps.popPose();
        // legs: thigh, shin, paw and three claws
        for (int sx = -1; sx <= 1; sx += 2)
            for (int fr = 0; fr <= 1; fr++) {
                double swing = Math.cos(ls * 0.6662 + (sx * (fr == 0 ? 1 : -1) > 0 ? 0 : Math.PI)) * 0.9 * lsa;
                if (fr == 0) swing -= Math.sin(atk * Math.PI) * 1.3;
                if (air) swing = 0.5;
                ps.pushPose();
                ps.translate(sx * 0.46, 0.98, fr == 0 ? -0.55 : 0.55);
                ps.mulPose(Axis.XP.rotation((float) swing));
                box(vc, ps, -0.13, -0.5, -0.14, 0.13, 0.0, 0.15, light);
                ps.translate(0, -0.5, 0);
                ps.mulPose(Axis.XP.rotationDegrees(fr == 0 ? -12F : 24F));
                box(vc, ps, -0.09, -0.44, -0.1, 0.09, 0.0, 0.1, light);
                ps.translate(0, -0.44, 0);
                ps.mulPose(Axis.XP.rotationDegrees(fr == 0 ? 12F : -24F));
                box(vc, ps, -0.12, -0.1, -0.34, 0.12, 0.0, 0.1, light);
                for (int k = -1; k <= 1; k++) box(vc, ps, k * 0.07 - 0.015, -0.07, -0.47, k * 0.07 + 0.015, -0.02, -0.33, light);
                ps.popPose();
            }
        double flap = air ? Math.sin(age * 0.3) * 0.5 : Math.sin(age * 0.07) * 0.1;
        for (int sx = -1; sx <= 1; sx += 2) {
            ps.pushPose();
            ps.translate(sx * 0.3, 1.25, -0.3);
            VertexConsumer wv = buf.getBuffer(RenderType.entityCutoutNoCull(WINGS));
            dragonWing(wv, ps, light, sx, flap, 1.5, 1);
            ps.popPose();
        }
        ps.popPose();
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void player(RenderPlayerEvent.Pre e) {
            int f = UltClient.flags(e.getEntity().getUUID());
            if ((f & 2) == 0 || !(e.getEntity() instanceof AbstractClientPlayer p)) return;
            e.setCanceled(true);
            dragon(e, p, f);
        }

        @SubscribeEvent
        public static void hand(RenderHandEvent e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && (UltClient.flags(mc.player.getUUID()) & 2) != 0) e.setCanceled(true);
        }
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SuppressWarnings("unchecked")
        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers e) {
            for (String s : new String[]{"default", "slim"}) {
                Object r = e.getSkin(s);
                if (r instanceof PlayerRenderer pr) pr.addLayer(new WingsLayer(pr));
            }
        }
    }
}

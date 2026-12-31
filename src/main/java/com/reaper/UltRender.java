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
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(cr, cg, cb, 255).uv(u, vv)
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

    /** A fan of feathers. `up` is -1 for the player layer (y points down there) and +1 in the dragon model. */
    private static void wing(VertexConsumer vc, PoseStack ps, int light, int side, double flap, double len, double up) {
        PoseStack.Pose p = ps.last();
        Vec3[] tips = new Vec3[7];
        Vec3 origin = Vec3.ZERO;
        for (int i = 0; i < 7; i++) {
            double th = Math.toRadians(78 - i * 18) + flap;
            double l = len * (1.0 - 0.05 * i);
            Vec3 dir = new Vec3(Math.cos(th) * side, up * Math.sin(th), 0.28 + i * 0.03).normalize();
            tips[i] = dir.scale(l);
        }
        for (int i = 0; i < 6; i++) quad(vc, p, origin, tips[i], tips[i + 1], tips[i + 1], light, null); // membrane
        for (int i = 0; i < 7; i++) { // feathers on top
            Vec3 t = tips[i];
            Vec3 perp = new Vec3(-t.y, t.x, 0).normalize().scale(len * 0.07);
            Vec3 bp = perp.scale(1.2);
            quad(vc, p, bp, bp.scale(-1), t.subtract(perp.scale(0.4)), t.add(perp.scale(0.4)), light, null);
        }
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
                wing(vc, ps, light, side, flap, 2.0, -1);
                ps.popPose();
                ps.pushPose(); // smaller lower wing
                ps.translate(side * 0.1, 0.3, 0.17);
                wing(vc, ps, light, side, flap * 0.7 - 0.5, 1.2, -1);
                ps.popPose();
            }
            // glowing eyes
            VertexConsumer ev = buf.getBuffer(RenderType.entityCutoutNoCull(HALO));
            if (void2) { cr = 90; cg = 230; cb = 255; } else { cr = 255; cg = 30; cb = 40; }
            for (int side = -1; side <= 1; side += 2) {
                double x0 = side * 0.19, x1 = side * 0.06;
                quad(ev, ps.last(), new Vec3(x0, -0.2, -0.255), new Vec3(x1, -0.2, -0.255), new Vec3(x1, -0.14, -0.255), new Vec3(x0, -0.14, -0.255), FULL_BRIGHT, new Vec3(0, 0, -1));
            }
            cr = 255; cg = 255; cb = 255;
            // the halo of a god: a bright ring behind the head
            VertexConsumer hv = buf.getBuffer(RenderType.entityCutoutNoCull(HALO));
            if (void2) { cr = 90; cg = 230; cb = 255; } else { cr = 255; cg = 40; cb = 60; }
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
        double jaw = (flags & 4) != 0 ? 0.55 + Math.sin(age * 0.8) * 0.1 : Math.sin(atk * Math.PI) * 0.5;

        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw)); // the dragon faces -z here
        ps.scale(1.6F, 1.6F, 1.6F);
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(DRAGON));
        box(vc, ps, -0.45, 0.55, -0.9, 0.45, 1.35, 0.9, light);                       // body
        box(vc, ps, -0.22, 1.1, -1.25, 0.22, 1.5, -0.85, light);                      // neck
        box(vc, ps, -0.2, 1.35, -1.6, 0.2, 1.75, -1.2, light);
        box(vc, ps, -0.18, 1.6, -1.9, 0.18, 1.95, -1.55, light);
        for (int s = -1; s <= 1; s += 2) box(vc, ps, s * 0.1 - 0.04, 1.4, 0.3 + s * 0, s * 0.1 + 0.04, 1.6, 0.5, light); // back spikes
        ps.pushPose(); // head
        ps.translate(0, 1.95, -1.75);
        ps.mulPose(Axis.YP.rotationDegrees(headYaw));
        ps.mulPose(Axis.XP.rotationDegrees(pitch * 0.6F));
        box(vc, ps, -0.3, -0.08, -0.75, 0.3, 0.26, 0.1, light);
        for (int s = -1; s <= 1; s += 2) { // horns
            box(vc, ps, s * 0.22 - 0.04, 0.2, 0.0, s * 0.22 + 0.04, 0.6, 0.12, light);
            box(vc, ps, s * 0.22 - 0.03, 0.5, 0.1, s * 0.22 + 0.03, 0.7, 0.3, light);
        }
        ps.pushPose(); // lower jaw
        ps.translate(0, -0.08, 0.05);
        ps.mulPose(Axis.XP.rotation((float) -jaw));
        box(vc, ps, -0.25, -0.1, -0.7, 0.25, 0.0, 0.05, light);
        ps.popPose();
        VertexConsumer ev = buf.getBuffer(RenderType.entityCutoutNoCull(EYE));
        for (int s = -1; s <= 1; s += 2) box(ev, ps, s * 0.3 - 0.015, 0.1, -0.55, s * 0.3 + 0.015, 0.2, -0.4, FULL_BRIGHT);
        ps.popPose();
        ps.pushPose(); // tail
        ps.translate(0, 1.0, 0.85);
        for (int i = 0; i < 8; i++) {
            ps.mulPose(Axis.YP.rotation((float) (Math.sin(age * 0.12 - i * 0.55) * 0.12 * (1 + lsa))));
            double s = 0.5 - i * 0.055;
            box(vc, ps, -s / 2, -s * 0.4, 0, s / 2, s * 0.4, 0.6, light);
            ps.translate(0, 0, 0.6);
        }
        box(vc, ps, -0.05, -0.05, 0, 0.05, 0.05, 0.4, light);
        ps.popPose();
        for (int sx = -1; sx <= 1; sx += 2) // legs
            for (int fr = 0; fr <= 1; fr++) {
                double swing = Math.cos(ls * 0.6662 + (sx * (fr == 0 ? 1 : -1) > 0 ? 0 : Math.PI)) * 1.0 * lsa;
                if (fr == 0) swing -= Math.sin(atk * Math.PI) * 1.3;
                if (air) swing = 0.5;
                ps.pushPose();
                ps.translate(sx * 0.5, 0.75, fr == 0 ? -0.55 : 0.6);
                ps.mulPose(Axis.XP.rotation((float) swing));
                box(vc, ps, -0.15, -0.75, -0.16, 0.15, 0.0, 0.16, light);
                box(vc, ps, -0.18, -0.82, -0.42, 0.18, -0.65, 0.16, light);
                ps.popPose();
            }
        double flap = air ? Math.sin(age * 0.35) * 0.55 : Math.sin(age * 0.08) * 0.1;
        for (int sx = -1; sx <= 1; sx += 2) { // wings
            ps.pushPose();
            ps.translate(sx * 0.35, 1.3, -0.15);
            VertexConsumer wv = buf.getBuffer(RenderType.entityCutoutNoCull(WINGS));
            wing(wv, ps, light, sx, flap, 2.4, 1);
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

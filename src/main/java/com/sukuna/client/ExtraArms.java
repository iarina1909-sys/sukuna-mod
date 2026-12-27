package com.sukuna.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sukuna.ServerEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** The second pair of arms of Sukuna: drawn as extra limbs under the real ones (same idea as the Kokushibo tentacles). */
@Mod.EventBusSubscriber(modid = "sukuna", value = Dist.CLIENT)
public final class ExtraArms {
    private static final ResourceLocation TEX = new ResourceLocation("sukuna", "textures/entity/extra_arms.png");

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        boolean any = false;
        for (Player p : mc.level.players()) if (ClientState.isSukuna(p.getId())) { any = true; break; }
        if (!any) return;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        var buf = mc.renderBuffers().bufferSource();
        RenderType rt = RenderType.entityCutoutNoCull(TEX);
        VertexConsumer vc = buf.getBuffer(rt);
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        PoseStack.Pose last = ps.last();
        for (Player p : mc.level.players()) {
            if (!ClientState.isSukuna(p.getId()) || !p.isAlive() || p.isSpectator() || p.isInvisible()) continue;
            if (p == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
            draw(vc, last.pose(), last.normal(), mc, p, e.getPartialTick());
        }
        ps.popPose();
        buf.endBatch(rt);
    }

    private static void draw(VertexConsumer vc, Matrix4f m, Matrix3f n, Minecraft mc, Player p, float pt) {
        double sc = ServerEvents.SIZE;
        double x = Mth.lerp(pt, p.xo, p.getX()), y = Mth.lerp(pt, p.yo, p.getY()), z = Mth.lerp(pt, p.zo, p.getZ());
        double yaw = Math.toRadians(Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot));
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw)); // the player's left
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(x, y + 1, z));
        double crouch = p.isCrouching() ? 0.85 : 1.0;
        float limb = p.walkAnimation.position(pt), speed = Math.min(1F, p.walkAnimation.speed(pt));
        double swing = Math.cos(limb * 0.6662F) * 0.7 * speed;
        double t = mc.level.getGameTime() + pt;
        float[] a = ClientState.anim(p.getId(), pt);
        double strike = a == null ? 0 : Math.sin(a[1] * Math.PI);
        for (int s = -1; s <= 1; s += 2) {
            double sw = s * swing * -1; // opposite to the upper arms, like a real gait
            Vec3 shoulder = new Vec3(x, y + 1.05 * sc * crouch, z).add(side.scale(s * 0.34 * sc)).add(fwd.scale(0.02 * sc));
            double idle = Math.sin(t * 0.067 + s) * 0.04;
            Vec3 up = side.scale(s * 0.3).add(0, -0.85, 0).add(fwd.scale(0.25 + sw * 0.5 + strike * 0.9 + idle)).normalize();
            Vec3 elbow = shoulder.add(up.scale(0.4 * sc));
            Vec3 low = side.scale(s * 0.08).add(0, -0.45, 0).add(fwd.scale(0.9 + strike * 0.5 + sw * 0.3)).normalize();
            Vec3 hand = elbow.add(low.scale(0.38 * sc));
            float r = (float) (0.115 * sc);
            prism(vc, m, n, shoulder, elbow, r, r * 0.92f, light);
            prism(vc, m, n, elbow, hand, r * 0.92f, r * 0.8f, light);
            cube(vc, m, n, hand.add(low.scale(0.05 * sc)), (float) (0.11 * sc), light);
        }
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

    private static void cube(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 c, float s, int light) {
        Vec3 ex = new Vec3(s, 0, 0), ey = new Vec3(0, s, 0), ez = new Vec3(0, 0, s);
        quad(vc, m, n, c.add(ex).add(ey).add(ez), c.subtract(ex).add(ey).add(ez), c.subtract(ex).subtract(ey).add(ez), c.add(ex).subtract(ey).add(ez), light);
        quad(vc, m, n, c.add(ex).add(ey).subtract(ez), c.subtract(ex).add(ey).subtract(ez), c.subtract(ex).subtract(ey).subtract(ez), c.add(ex).subtract(ey).subtract(ez), light);
        quad(vc, m, n, c.add(ex).add(ey).add(ez), c.add(ex).add(ey).subtract(ez), c.add(ex).subtract(ey).subtract(ez), c.add(ex).subtract(ey).add(ez), light);
        quad(vc, m, n, c.subtract(ex).add(ey).add(ez), c.subtract(ex).add(ey).subtract(ez), c.subtract(ex).subtract(ey).subtract(ez), c.subtract(ex).subtract(ey).add(ez), light);
        quad(vc, m, n, c.add(ex).add(ey).add(ez), c.subtract(ex).add(ey).add(ez), c.subtract(ex).add(ey).subtract(ez), c.add(ex).add(ey).subtract(ez), light);
        quad(vc, m, n, c.add(ex).subtract(ey).add(ez), c.subtract(ex).subtract(ey).add(ez), c.subtract(ex).subtract(ey).subtract(ez), c.add(ex).subtract(ey).subtract(ez), light);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int light) {
        Vec3 nr = p1.subtract(p0).cross(p3.subtract(p0));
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

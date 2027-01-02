package com.mahoraga;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Client side of Mahoraga: keys, HUD and the wheel above the head. */
public final class MahoragaClient {
    static boolean active;
    static int c0, c1, c2, c3, kinds, form, mode;
    static List<String> names = new ArrayList<>();
    static List<Integer> pcts = new ArrayList<>();
    static final Map<UUID, int[]> WHEEL = new ConcurrentHashMap<>();
    private static final Map<UUID, Float> ANGLE = new ConcurrentHashMap<>();
    static final ResourceLocation TEX = new ResourceLocation("mahoraga", "textures/entity/wheel.png");

    static void accept(MahoragaMod.State s) {
        active = s.active(); form = Math.max(0, Math.min(2, s.form())); mode = s.mode(); c0 = s.c0(); c1 = s.c1(); c2 = s.c2(); c3 = s.c3(); kinds = s.kinds(); names = s.names(); pcts = s.pcts();
    }

    static void accept(MahoragaMod.Wheel w) {
        if (w.turns() <= 0) { WHEEL.remove(w.id()); ANGLE.remove(w.id()); } else WHEEL.put(w.id(), new int[]{w.turns() - 1, w.form()});
    }

    /** Origins' Primary / Secondary skill keys, found by name. */
    static KeyMapping find(String suffix) {
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) {
            String n = k.getName();
            if (n.contains("origins") && n.endsWith(suffix)) return k;
        }
        return null;
    }

    static String keyName(KeyMapping k) { return k == null ? "?" : k.getTranslatedKeyMessage().getString(); }

    private static void send(int kind) { MahoragaMod.CHANNEL.sendToServer(new MahoragaMod.UKey(kind)); }

    @Mod.EventBusSubscriber(modid = "mahoraga", value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void key(InputEvent.Key e) {
            Minecraft mc = Minecraft.getInstance();
            if (!active || e.getAction() != 1 || mc.screen != null || mc.player == null) return;
            boolean shift = Screen.hasShiftDown();
            KeyMapping pr = find("primary_active"), se = find("secondary_active");
            if (pr != null && pr.matches(e.getKey(), e.getScanCode())) send(shift ? 1 : 0);
            if (se != null && se.matches(e.getKey(), e.getScanCode())) send(shift ? 3 : 2);
            if (!shift && mc.options.keySaveHotbarActivator.matches(e.getKey(), e.getScanCode())) send(5); // switch mode
        }

        @SubscribeEvent
        public static void mouse(InputEvent.MouseButton.Post e) {
            Minecraft mc = Minecraft.getInstance();
            if (!active || e.getAction() != 1 || mc.screen != null || mc.player == null) return;
            boolean shift = Screen.hasShiftDown();
            KeyMapping pr = find("primary_active"), se = find("secondary_active");
            if (pr != null && pr.matchesMouse(e.getButton())) send(shift ? 1 : 0);
            if (se != null && se.matchesMouse(e.getButton())) send(shift ? 3 : 2);
        }

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            if (c0 > 0) c0--;
            if (c1 > 0) c1--;
            if (c2 > 0) c2--;
            if (c3 > 0) c3--;
        }
    }

    @Mod.EventBusSubscriber(modid = "mahoraga", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void overlay(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("wheel", (gui, g, partial, width, height) -> hud(g, width, height));
        }

        @SuppressWarnings("unchecked")
        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers e) {
            for (String s : new String[]{"default", "slim"}) {
                Object r = e.getSkin(s);
                if (r instanceof PlayerRenderer pr) pr.addLayer(new WheelLayer(pr));
            }
        }
    }

    private static String cd(int t) { return t > 0 ? "  [" + (t / 20 + 1) + " s]" : ""; }

    static void hud(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null || mc.options.hideGui) return;
        String pk = keyName(find("primary_active")), sk = keyName(find("secondary_active")), mk = keyName(mc.options.keySaveHotbarActivator);
        int f = Math.max(0, Math.min(2, form));
        String[][] modeNames = MahoragaSkills.MODES;
        int m = Math.max(0, Math.min(modeNames[f].length - 1, mode));
        String[] sn = MahoragaSkills.NAMES[f][m];
        int[] cds = {c0, c1, c2, c3};
        String[] keys = {"[" + pk + "] ", "Shift+[" + pk + "] ", "[" + sk + "] ", "Shift+[" + sk + "] "};
        int color = f == 2 ? 0xFF5050 : f == 1 ? 0xFFA040 : 0xFFD870;
        int x = 8, y = height - 72;
        for (int i = 3; i >= 0; i--)
            g.drawString(mc.font, keys[i] + sn[i] + cd(cds[i]), x, y + (3 - i) * -11 + 33, cds[i] > 0 ? 0xFF8080 : 0xDDDDDD);
        g.drawString(mc.font, MahoragaSkills.FORMS[f] + " : " + modeNames[f][m] + "   [" + mk + "] switch mode", x, y - 11, color);
        g.drawString(mc.font, "Adapted: " + kinds + " kinds complete", x, y - 22, 0xAAAAAA);
        int n = Math.min(names.size(), pcts.size());
        for (int i = 0; i < n; i++) {
            int py = y - 36 - i * 12;
            int p = Math.max(0, Math.min(100, pcts.get(i)));
            g.fill(x, py, x + 60, py + 8, 0xFF303030);
            g.fill(x, py, x + 60 * p / 100, py + 8, p >= 100 ? 0xFFFFD040 : 0xFFB08020);
            g.drawString(mc.font, names.get(i) + " " + p + "%", x + 64, py, p >= 100 ? 0xFFFFD870 : 0xCCCCCC);
        }
    }

    // ------------------------------------------------------------------ the wheel above the head
    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int light) {
        Vec3 n = b.subtract(a).cross(d.subtract(a));
        n = n.lengthSqr() < 1.0E-12 ? new Vec3(0, 0, 1) : n.normalize();
        Matrix4f m = pose.pose();
        Matrix3f nm = pose.normal();
        Vec3[] q = {a, b, c, d};
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (int i = 0; i < 4; i++)
            vc.vertex(m, (float) q[i].x, (float) q[i].y, (float) q[i].z).color(255, 255, 255, 255).uv(uv[i][0], uv[i][1])
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
    }

    static final class WheelLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        WheelLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float ls, float lsa, float pt, float age, float yaw, float pitch) {
            int[] w = WHEEL.get(p.getUUID());
            if (w == null || p.isInvisible()) return;
            int fm = Math.max(0, Math.min(2, w[1]));
            float sc = fm == 2 ? 1.6F : fm == 1 ? 1.3F : 1.0F;
            float target = w[0] * 45.0F;
            float cur = ANGLE.getOrDefault(p.getUUID(), target);
            cur += (target - cur) * 0.12F; // the wheel turns smoothly, one click per adaptation
            ANGLE.put(p.getUUID(), cur);
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TEX));
            int full = 15728880;
            ps.pushPose();
            ps.translate(0, -0.95 - (sc - 1.0F) * 0.5F, 0.12); // floats above the head, y points down in this space
            ps.scale(sc, sc, sc);
            ps.mulPose(Axis.ZP.rotationDegrees(cur));
            PoseStack.Pose pose = ps.last();
            for (int i = 0; i < 32; i++) { // the ring
                double a0 = i * Math.PI / 16, a1 = (i + 1) * Math.PI / 16;
                quad(vc, pose, new Vec3(Math.cos(a0) * 0.5, Math.sin(a0) * 0.5, 0), new Vec3(Math.cos(a1) * 0.5, Math.sin(a1) * 0.5, 0),
                        new Vec3(Math.cos(a1) * 0.42, Math.sin(a1) * 0.42, 0), new Vec3(Math.cos(a0) * 0.42, Math.sin(a0) * 0.42, 0), full);
            }
            for (int i = 0; i < 8; i++) { // eight spokes with a handle each
                double a = i * Math.PI / 4;
                Vec3 d = new Vec3(Math.cos(a), Math.sin(a), 0), s = new Vec3(-d.y, d.x, 0);
                quad(vc, pose, d.scale(0.08).add(s.scale(0.025)), d.scale(0.08).subtract(s.scale(0.025)), d.scale(0.44).subtract(s.scale(0.025)), d.scale(0.44).add(s.scale(0.025)), full);
                quad(vc, pose, d.scale(0.5).add(s.scale(0.05)), d.scale(0.5).subtract(s.scale(0.05)), d.scale(0.66).subtract(s.scale(0.035)), d.scale(0.66).add(s.scale(0.035)), full);
            }
            for (int i = 0; i < 12; i++) { // the hub
                double a0 = i * Math.PI / 6, a1 = (i + 1) * Math.PI / 6;
                quad(vc, pose, Vec3.ZERO, new Vec3(Math.cos(a0) * 0.1, Math.sin(a0) * 0.1, 0), new Vec3(Math.cos(a1) * 0.1, Math.sin(a1) * 0.1, 0), Vec3.ZERO, full);
            }
            if (fm >= 1) { // a second ring turns the other way
                ps.pushPose();
                ps.translate(0, 0, -0.02);
                ps.mulPose(Axis.ZP.rotationDegrees(-2.0F * cur));
                PoseStack.Pose p2 = ps.last();
                for (int i = 0; i < 32; i++) {
                    double a0 = i * Math.PI / 16, a1 = (i + 1) * Math.PI / 16;
                    quad(vc, p2, new Vec3(Math.cos(a0) * 0.78, Math.sin(a0) * 0.78, 0), new Vec3(Math.cos(a1) * 0.78, Math.sin(a1) * 0.78, 0),
                            new Vec3(Math.cos(a1) * 0.72, Math.sin(a1) * 0.72, 0), new Vec3(Math.cos(a0) * 0.72, Math.sin(a0) * 0.72, 0), full);
                }
                ps.popPose();
            }
            ps.popPose();
        }
    }
}

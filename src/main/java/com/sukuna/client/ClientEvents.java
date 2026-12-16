package com.sukuna.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sukuna.Abilities;
import com.sukuna.Network;
import com.sukuna.ServerEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "sukuna", value = Dist.CLIENT)
public final class ClientEvents {

    private static void send(int action) {
        var p = Minecraft.getInstance().player;
        if (p != null) Network.CHANNEL.sendToServer(new Network.Key(action, p.isShiftKeyDown()));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { ClientState.clear(); return; }
        if (mc.isPaused()) return;
        ClientState.ticks++;
        if (mc.player == null || !ClientState.isSukuna(mc.player.getId())) return;
    }

    @SubscribeEvent
    public static void key(InputEvent.Key e) {
        if (e.getAction() == 1) press(k -> k.matches(e.getKey(), e.getScanCode()));
    }

    @SubscribeEvent
    public static void mouse(InputEvent.MouseButton.Post e) {
        if (e.getAction() == 1) press(k -> k.matchesMouse(e.getButton()));
    }

    private static void press(java.util.function.Predicate<net.minecraft.client.KeyMapping> hit) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || !ClientState.isSukuna(mc.player.getId())) return;
        if (hit.test(ClientSetup.PRIMARY)) send(Abilities.PRIMARY);
        if (hit.test(ClientSetup.SECONDARY)) send(Abilities.SECONDARY);
        if (hit.test(ClientSetup.MODE_KEY)) send(Abilities.MODE);
        if (hit.test(ClientSetup.INCANT_KEY)) send(Abilities.INCANT);
        if (hit.test(ClientSetup.FLASH_KEY)) send(Abilities.FLASH);
        if (hit.test(ClientSetup.DOMAIN_KEY)) send(Abilities.DOMAIN);
        if (hit.test(ClientSetup.GRAB_KEY)) send(Abilities.GRAB);
        if (hit.test(ClientSetup.EYES)) {
            FourEyes.enabled = !FourEyes.enabled;
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "Чотири ока: " + (FourEyes.enabled ? "увімкнено" : "вимкнено")), true);
        }
        // vanilla "Save toolbar" and "Load toolbar" keys
        if (hit.test(mc.options.keySaveHotbarActivator)) send(Abilities.MODE);
        if (hit.test(mc.options.keyLoadHotbarActivator))
            send(mc.player.isShiftKeyDown() ? Abilities.INCANT : Abilities.FLASH);
    }

    /** RMB with an empty hand releases the fire arrow when the ash bar is full. */
    @SubscribeEvent
    public static void use(InputEvent.InteractionKeyMappingTriggered e) {
        var p = Minecraft.getInstance().player;
        if (p == null || !e.isUseItem() || e.getHand() != InteractionHand.MAIN_HAND) return;
        Network.State s = ClientState.get(p.getId());
        if (s != null && s.active() && !s.melee() && s.ash() >= 100 && p.getMainHandItem().isEmpty()) send(Abilities.HUGA);
    }

    // ---------------------------------------------------------------- size and third person animation
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void renderPre(RenderPlayerEvent.Pre e) {
        if (e.isCanceled()) return;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        int id = e.getEntity().getId();
        if (!ClientState.isSukuna(id)) return;
        ps.scale(ServerEvents.SIZE, ServerEvents.SIZE, ServerEvents.SIZE);
        float[] a = ClientState.anim(id, e.getPartialTick());
        if (a == null) return;
        float wave = (float) Math.sin(a[1] * Math.PI);
        float yaw = e.getEntity().yBodyRot;
        ps.mulPose(Axis.YP.rotationDegrees(-yaw)); // now +Z is forward
        switch ((int) a[0]) {
            case Abilities.A_SLASH -> ps.mulPose(Axis.YP.rotationDegrees(wave * -35));
            case Abilities.A_PUNCH -> { ps.translate(0, 0, wave * 0.4); ps.mulPose(Axis.XP.rotationDegrees(wave * 20)); }
            case Abilities.A_KICK -> ps.mulPose(Axis.XP.rotationDegrees(wave * -40));
            case Abilities.A_BARRAGE -> ps.mulPose(Axis.YP.rotationDegrees((float) Math.sin(a[1] * 22) * 18));
            case Abilities.A_GRAB -> ps.mulPose(Axis.XP.rotationDegrees(wave * 45));
            case Abilities.A_DOMAIN -> ps.translate(0, wave * 0.35, 0);
            case Abilities.A_ARROW -> ps.mulPose(Axis.YP.rotationDegrees(wave * 70));
            default -> { }
        }
        ps.mulPose(Axis.YP.rotationDegrees(yaw));
    }

    @SubscribeEvent
    public static void renderPost(RenderPlayerEvent.Post e) { e.getPoseStack().popPose(); }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) {
        var p = Minecraft.getInstance().player;
        if (p == null || e.getHand() != InteractionHand.MAIN_HAND) return;
        float[] a = ClientState.anim(p.getId(), e.getPartialTick());
        if (a == null) return;
        float wave = (float) Math.sin(a[1] * Math.PI);
        PoseStack ps = e.getPoseStack();
        switch ((int) a[0]) {
            case Abilities.A_SLASH -> { ps.translate(-wave * 0.6, wave * 0.15, 0); ps.mulPose(Axis.ZP.rotationDegrees(wave * 50)); }
            case Abilities.A_PUNCH, Abilities.A_KICK -> ps.translate(-wave * 0.25, wave * 0.1, -wave * 0.6);
            case Abilities.A_BARRAGE -> ps.translate(0, 0, -Math.abs(Math.sin(a[1] * 22)) * 0.45);
            case Abilities.A_GRAB -> { ps.translate(-wave * 0.3, -wave * 0.3, -wave * 0.4); ps.mulPose(Axis.XP.rotationDegrees(-wave * 35)); }
            case Abilities.A_DOMAIN -> ps.translate(-wave * 0.45, wave * 0.25, 0);
            case Abilities.A_ARROW -> { ps.translate(-wave * 0.35, wave * 0.2, wave * 0.3); ps.mulPose(Axis.YP.rotationDegrees(wave * 30)); }
            default -> { }
        }
    }

    // ---------------------------------------------------------------- HUD
    static void hud(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        DomainFx.draw(g, width, height);
        Network.State s = ClientState.get(mc.player.getId());
        if (s == null || !s.active()) return;
        bar(g, 8, height - 22, s.energy() / 1000f, 0xFF3B6BFF);
        g.drawString(mc.font, "Cursed energy " + s.energy(), 8, height - 33, 0xFFFFFF);
        g.drawString(mc.font, (s.melee() ? "Рукопашний бій" : "Розрізи") + "  |  пальці " + s.fingers() + "/20"
                + (s.trueForm() ? "  |  TRUE FORM" : ""), 8, height - 45, 0xFFB0B0);
        if (s.fingers() >= 15) {
            // ash bar above the health bar
            int x = width / 2 - 91, y = height - 62 - (int) Math.max(0, (mc.player.getMaxHealth() - 20) / 20) * 10;
            bar(g, x, y, s.ash() / 100f, 0xFFB8B0A8);
            g.drawString(mc.font, "ash", x + 84, y - 2, 0xB8B0A8);
        }
        if (s.incantation() > 0) {
            String word = s.incantation() == 1 ? "scale of the dragon" : s.incantation() == 2 ? "Recoil" : "twin meteor";
            g.drawCenteredString(mc.font, "«" + word + "»", width / 2, height / 2 + 20, 0xFF4040);
        }
        g.drawString(mc.font, "v1.2  [" + ClientSetup.PRIMARY.getTranslatedKeyMessage().getString() + "] [" + ClientSetup.SECONDARY.getTranslatedKeyMessage().getString() + "] скіли", 8, height - 69, 0x999999);
        g.drawString(mc.font, "[" + ClientSetup.EYES.getTranslatedKeyMessage().getString() + "] чотири ока", 8, height - 57, 0x999999);
        hints(g, mc, s, width);
        int y = 8;
        for (String line : s.cooldowns().split("\n"))
            if (!line.isEmpty()) { g.drawString(mc.font, line, 8, y, 0xDDDDDD); y += 10; }
    }

    private static String k(net.minecraft.client.KeyMapping m) { return m.getTranslatedKeyMessage().getString(); }

    /** What every key does right now, with the requirement when it is not available yet. */
    private static void hints(GuiGraphics g, Minecraft mc, Network.State s, int width) {
        java.util.List<String> l = new java.util.ArrayList<>();
        String a = k(ClientSetup.PRIMARY), b = k(ClientSetup.SECONDARY);
        l.add("§e[" + k(ClientSetup.MODE_KEY) + "] або [" + k(mc.options.keySaveHotbarActivator) + "]: режим " + (s.melee() ? "РУКОПАШНИЙ" : "РОЗРІЗИ"));
        if (!s.melee()) {
            l.add("[" + a + "] " + (s.trueForm() ? "Max dismantle" : s.incantation() == 1 ? "Dismantle (scale of the dragon)"
                    : s.incantation() == 3 ? "Dismantle (twin meteor)" : "Dismantle"));
            l.add("[" + b + "] " + (s.trueForm() ? "Strong cleave" : s.incantation() == 2 ? "Cleave (Recoil)" : "Cleave"));
            l.add("[" + k(ClientSetup.DOMAIN_KEY) + "] Domain Expansion" + (s.fingers() >= 3 ? "" : " §8(3 пальці)"));
            l.add("[" + k(ClientSetup.INCANT_KEY) + "] Incantation" + (s.fingers() >= 15 ? "" : " §8(15 пальців)"));
            if (s.fingers() >= 15) l.add("ПКМ порожньою рукою: Fūga" + (s.ash() >= 100 ? "" : " §8(попіл " + s.ash() + "%)"));
        } else {
            l.add("[" + a + "] " + (s.trueForm() ? "Serious punch" : "Kick"));
            l.add("[" + b + "] " + (s.trueForm() ? "Strongest black flash kick" : "Barrage"));
            l.add("[" + k(ClientSetup.GRAB_KEY) + "] Grab" + (s.fingers() >= 3 ? "" : " §8(3 пальці)"));
            l.add("[" + k(ClientSetup.FLASH_KEY) + "] Black flash (25 с)");
        }
        int y = 8;
        for (String line : l) { g.drawString(mc.font, line, width - mc.font.width(line) - 8, y, 0xFFFFFF); y += 10; }
    }

    private static void bar(GuiGraphics g, int x, int y, float part, int color) {
        g.fill(x - 1, y - 1, x + 82, y + 6, 0xFF000000);
        g.fill(x, y, x + (int) (81 * Math.min(1f, part)), y + 5, color);
    }
}

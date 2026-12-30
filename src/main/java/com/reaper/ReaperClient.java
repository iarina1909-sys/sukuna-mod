package com.reaper;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client side: soul bar, telekinesis keys, the Soul Prison key and mini-game bar. */
public final class ReaperClient {
    static boolean active, tele, down;
    static int souls, cooldown, puppets, killer, voided, prison;
    // mini-game
    static boolean miniOn;
    static int miniElapsed, miniPeriod = 24, miniCenter, miniHalf, miniProgress, miniStrikes;
    static long miniRecv;

    static void accept(ReaperMod.State s) {
        active = s.active();
        souls = s.souls();
        tele = s.tele();
        cooldown = s.cooldown();
        puppets = s.puppets();
        voided = s.voided();
        prison = s.prison();
        killer = s.killer();
        if (!active || !tele) down = false;
        if (!active) miniOn = false;
    }

    static void accept(ReaperMod.Mini m) {
        var mc = Minecraft.getInstance();
        miniOn = m.active();
        miniElapsed = m.elapsed();
        miniPeriod = Math.max(1, m.period());
        miniCenter = m.center();
        miniHalf = m.half();
        miniProgress = m.progress();
        miniStrikes = m.strikes();
        miniRecv = mc.level == null ? 0 : mc.level.getGameTime();
    }

    /** Origins' own Primary skill key, found by name. */
    static KeyMapping primary() {
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) {
            String n = k.getName();
            if (n.contains("origins") && n.endsWith("primary_active")) return k;
        }
        return null;
    }

    /** Origins' own Secondary skill key, found by name. */
    static KeyMapping secondary() {
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) {
            String n = k.getName();
            if (n.contains("origins") && n.endsWith("secondary_active")) return k;
        }
        return null;
    }

    private static void primaryPressed(Minecraft mc) {
        if (Screen.hasShiftDown()) {
            if (puppets > 0 || voided > 0) mc.setScreen(new PuppetMenu());
            else mc.player.displayClientMessage(Component.literal("You have no puppets"), true);
        } else ReaperMod.CHANNEL.sendToServer(new ReaperMod.Prison());
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void key(InputEvent.Key e) {
            Minecraft mc = Minecraft.getInstance();
            if (!active || e.getAction() != 1 || mc.screen != null || mc.player == null) return;
            if (UltClient.ult && UltClient.key(e.getKey(), e.getScanCode())) return;
            if (Screen.hasShiftDown() && mc.options.keyLoadHotbarActivator.matches(e.getKey(), e.getScanCode())) {
                ReaperMod.CHANNEL.sendToServer(new ReaperMod.Toggle());
                return;
            }
            KeyMapping pr = primary();
            if (pr != null && pr.matches(e.getKey(), e.getScanCode())) primaryPressed(mc);
            KeyMapping se = secondary();
            if (se != null && se.matches(e.getKey(), e.getScanCode())) ReaperMod.CHANNEL.sendToServer(new ReaperMod.Killer());
        }

        @SubscribeEvent
        public static void mouse(InputEvent.MouseButton.Post e) {
            Minecraft mc = Minecraft.getInstance();
            if (!active || e.getAction() != 1 || mc.screen != null || mc.player == null) return;
            if (UltClient.ult) { UltClient.mouse(e.getButton()); return; }
            KeyMapping pr = primary();
            if (pr != null && pr.matchesMouse(e.getButton())) primaryPressed(mc);
            KeyMapping se = secondary();
            if (se != null && se.matchesMouse(e.getButton())) ReaperMod.CHANNEL.sendToServer(new ReaperMod.Killer());
        }

        @SubscribeEvent
        public static void attack(InputEvent.InteractionKeyMappingTriggered e) {
            if (UltClient.ult && e.isAttack() && (UltClient.dragon || UltClient.m1 == 2)) { // claws
                e.setCanceled(true);
                e.setSwingHand(false);
                ReaperMod.CHANNEL.sendToServer(new ReaperMod.UKey(7));
                return;
            }
            if (active && tele && e.isAttack()) {
                e.setCanceled(true);
                e.setSwingHand(false);
            }
        }

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            boolean want = active && tele && mc.player != null && mc.screen == null && mc.options.keyAttack.isDown();
            if (want != down) {
                down = want;
                ReaperMod.CHANNEL.sendToServer(new ReaperMod.Hold(want));
            }
            if (cooldown > 0) cooldown--;
            if (killer > 0) killer--;
            if (prison > 0) prison--;
        }
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void overlay(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("souls", (gui, graphics, partial, width, height) -> hud(graphics, width, height));
        }
    }

    static String keyName(KeyMapping k) { return k == null ? "?" : k.getTranslatedKeyMessage().getString(); }

    static void hud(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null || mc.options.hideGui) return;
        g.drawString(mc.font, "Souls " + souls + "/" + ReaperEvents.MAX_SOULS, 8, height - 33, 0xFFFFFF);
        g.fill(7, height - 23, 90, height - 16, 0xFF000000);
        g.fill(8, height - 22, 8 + (int) (81 * Math.min(1f, souls / (float) ReaperEvents.MAX_SOULS)), height - 17, 0xFF39E6D0);
        if (UltClient.ult) { UltClient.hud(g, width, height); return; }
        String mode = tele ? "Telekinesis: ON (hold M1)" : "M1: normal";
        if (cooldown > 0) mode += "  [" + (cooldown / 20 + 1) + " s]";
        g.drawString(mc.font, mode, 8, height - 44, tele ? 0x7FFFE8 : 0x999999);
        g.drawString(mc.font, "[" + keyName(primary()) + "] Soul Prison (40 souls)" + (prison > 0 ? " [" + (prison / 20 + 1) + " s]" : "") + ", Shift+[" + keyName(primary())
                + "] puppets (" + puppets + ", void " + voided + "), Shift+[" + keyName(mc.options.keyLoadHotbarActivator) + "] telekinesis", 8, height - 55, 0x999999);
        g.drawString(mc.font, "[" + keyName(secondary()) + "] Soul Killer (50 souls)" + (killer > 0 ? "  [" + (killer / 20 + 1) + " s]" : ""), 8, height - 66, killer > 0 ? 0xFF8080 : 0x999999);

        if (miniOn && mc.level != null) {
            double t = miniElapsed + (mc.level.getGameTime() - miniRecv) + mc.getFrameTime();
            double ph = (t % miniPeriod) / miniPeriod, x = ph < 0.5 ? ph * 2 : 2 - ph * 2;
            int bw = 200, bx = width / 2 - bw / 2, by = height / 2 + 40;
            double c = miniCenter / 1000.0, h = miniHalf / 1000.0;
            g.fill(bx - 2, by - 2, bx + bw + 2, by + 14, 0xFF000000);
            g.fill(bx, by, bx + bw, by + 12, 0xFF303040);
            g.fill(bx + (int) ((c - h) * bw), by, bx + (int) ((c + h) * bw), by + 12, 0xFF2ECC71);
            g.fill(bx + (int) (x * bw) - 1, by - 3, bx + (int) (x * bw) + 2, by + 15, 0xFFFFFFFF);
            g.drawCenteredString(mc.font, "Soul Prison: press [" + keyName(primary()) + "] in the green zone", width / 2, by - 24, 0xFFFFFF);
            g.drawCenteredString(mc.font, "Captured " + miniProgress + "/3     Misses " + miniStrikes + "/3", width / 2, by - 13, 0x7FFFE8);
        }
    }
}

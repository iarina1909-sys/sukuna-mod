package com.reaper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client side: soul bar, the Shift + Load toolbar switch and the hold / release of the left click. */
public final class ReaperClient {
    static boolean active, tele, down;
    static int souls, cooldown;

    static void accept(ReaperMod.State s) {
        active = s.active();
        souls = s.souls();
        tele = s.tele();
        cooldown = s.cooldown();
        if (!active || !tele) down = false;
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void key(InputEvent.Key e) {
            Minecraft mc = Minecraft.getInstance();
            if (!active || e.getAction() != 1 || mc.screen != null || mc.player == null) return;
            if (Screen.hasShiftDown() && mc.options.keyLoadHotbarActivator.matches(e.getKey(), e.getScanCode()))
                ReaperMod.CHANNEL.sendToServer(new ReaperMod.Toggle());
        }

        @SubscribeEvent
        public static void attack(InputEvent.InteractionKeyMappingTriggered e) {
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
        }
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void overlay(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("souls", (gui, graphics, partial, width, height) -> hud(graphics, width, height));
        }
    }

    static void hud(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null || mc.options.hideGui) return;
        g.drawString(mc.font, "Souls " + souls + "/" + ReaperEvents.MAX_SOULS, 8, height - 33, 0xFFFFFF);
        g.fill(7, height - 23, 90, height - 16, 0xFF000000);
        g.fill(8, height - 22, 8 + (int) (81 * Math.min(1f, souls / (float) ReaperEvents.MAX_SOULS)), height - 17, 0xFF39E6D0);
        String mode = tele ? "Telekinesis: ON (hold M1)" : "M1: normal";
        if (cooldown > 0) mode += "  [" + (cooldown / 20 + 1) + " s]";
        g.drawString(mc.font, mode, 8, height - 44, tele ? 0x7FFFE8 : 0x999999);
        g.drawString(mc.font, "Shift+[" + mc.options.keyLoadHotbarActivator.getTranslatedKeyMessage().getString() + "] telekinesis", 8, height - 55, 0x999999);
    }
}

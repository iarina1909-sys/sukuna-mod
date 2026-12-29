package com.reaper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;

/** Client side: soul bar, Eye of the Death highlight and the telekinesis keys. */
public final class ReaperClient {
    private static boolean active, tk, holding;
    private static int souls;
    private static final Set<Integer> GLOWED = new HashSet<>();

    public static void accept(ReaperMod.State s) {
        active = s.active();
        souls = s.souls();
        tk = s.tk();
        holding = s.holding();
    }

    static void hud(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.player == null || mc.options.hideGui) return;
        g.fill(7, height - 23, 90, height - 16, 0xFF000000);
        g.fill(8, height - 22, 8 + (int) (81 * Math.min(1f, souls / 5000f)), height - 17, 0xFF9A4BFF);
        g.drawString(mc.font, "Souls " + souls + "/5000", 8, height - 33, 0xFFFFFF);
        g.drawString(mc.font, "Telekinesis: " + (tk ? (holding ? "ON, holding" : "ON") : "off") + "  [Shift+" + mc.options.keyLoadHotbarActivator.getTranslatedKeyMessage().getString() + "]",
                8, height - 45, tk ? 0xC9A0FF : 0x999999);
    }

    private static void clearGlow(Minecraft mc) {
        if (mc.level != null)
            for (int id : GLOWED) {
                Entity e = mc.level.getEntity(id);
                if (e != null) e.setGlowingTag(false);
            }
        GLOWED.clear();
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void key(InputEvent.Key e) {
            Minecraft mc = Minecraft.getInstance();
            if (e.getAction() != 1 || mc.screen != null || !active || mc.player == null) return;
            if (mc.options.keyLoadHotbarActivator.matches(e.getKey(), e.getScanCode()) && Screen.hasShiftDown())
                ReaperMod.CHANNEL.sendToServer(new ReaperMod.Action(0));
        }

        @SubscribeEvent
        public static void click(InputEvent.InteractionKeyMappingTriggered e) {
            if (!e.isAttack() || !active || !tk) return;
            e.setCanceled(true);
            e.setSwingHand(false);
            ReaperMod.CHANNEL.sendToServer(new ReaperMod.Action(1));
        }

        /** Eye of the Death: damaged living things with less than 4 hearts glow, only for the reaper. */
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            Minecraft mc = Minecraft.getInstance();
            if (e.phase != TickEvent.Phase.END || mc.level == null || mc.player == null || mc.player.tickCount % 5 != 0) return;
            if (!active) { if (!GLOWED.isEmpty()) clearGlow(mc); return; }
            Set<Integer> keep = new HashSet<>();
            for (Entity en : mc.level.entitiesForRendering()) {
                if (!(en instanceof LivingEntity le) || en instanceof ArmorStand || le == mc.player || !le.isAlive()) continue;
                if (le.getHealth() >= 8.0F || le.getHealth() >= le.getMaxHealth()) continue;
                if (GLOWED.contains(le.getId())) { le.setGlowingTag(true); keep.add(le.getId()); }
                else if (!le.hasGlowingTag()) { le.setGlowingTag(true); keep.add(le.getId()); }
            }
            for (int id : GLOWED)
                if (!keep.contains(id)) {
                    Entity en = mc.level.getEntity(id);
                    if (en != null) en.setGlowingTag(false);
                }
            GLOWED.clear();
            GLOWED.addAll(keep);
        }

        @SubscribeEvent
        public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
            GLOWED.clear();
            active = false;
            tk = false;
            holding = false;
        }
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void overlay(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("hud", (gui, graphics, partial, width, height) -> ReaperClient.hud(graphics, width, height));
        }
    }
}

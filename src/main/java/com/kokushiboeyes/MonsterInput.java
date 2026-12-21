package com.kokushiboeyes;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Vanilla "Save toolbar" key switches the left click to the tentacles; in that mode the click is sent to the server instead. */
@Mod.EventBusSubscriber(modid = "kokushiboorigin", value = Dist.CLIENT)
public final class MonsterInput {
    private static boolean monster() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && MonsterRender.MONSTERS.contains(mc.player.getId());
    }

    /** Origins' own primary / secondary skill keys, looked up by name. */
    static KeyMapping origins(boolean primary) {
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) {
            String n = k.getName();
            if (n.contains("origins") && n.endsWith(primary ? "primary_active" : "secondary_active")) return k;
        }
        return null;
    }

    private static String name(KeyMapping k) { return k == null ? "?" : k.getTranslatedKeyMessage().getString(); }

    static String hint() {
        Minecraft mc = Minecraft.getInstance();
        String p = name(origins(true)), s = name(origins(false)), x = name(mc.options.keyLoadHotbarActivator);
        return "Monster skills: [" + p + "] Impaling Thorns, [" + s + "] Predator Lunge, Shift+[" + p + "] Devouring Vortex, Shift+[" + s
                + "] Blood Frenzy, [" + x + "] Crescent Tempest, [" + name(mc.options.keySaveHotbarActivator) + "] tentacle mode";
    }

    @SubscribeEvent
    public static void key(InputEvent.Key e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getAction() != 1 || mc.screen != null || !monster()) return;
        int k = e.getKey(), sc = e.getScanCode();
        boolean shift = Screen.hasShiftDown();
        KeyMapping pr = origins(true), se = origins(false);
        if (mc.options.keySaveHotbarActivator.matches(k, sc)) SixEyesMod.CHANNEL.sendToServer(new SixEyesMod.Toggle());
        else if (pr != null && pr.matches(k, sc)) SixEyesMod.CHANNEL.sendToServer(new SixEyesMod.Skill(shift ? 2 : 0));
        else if (se != null && se.matches(k, sc)) SixEyesMod.CHANNEL.sendToServer(new SixEyesMod.Skill(shift ? 3 : 1));
        else if (mc.options.keyLoadHotbarActivator.matches(k, sc)) SixEyesMod.CHANNEL.sendToServer(new SixEyesMod.Skill(4));
    }

    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (!e.isAttack() || !MonsterRender.tentacleMode || !monster()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        SixEyesMod.CHANNEL.sendToServer(new SixEyesMod.Attack(Minecraft.getInstance().player.isShiftKeyDown()));
    }
}

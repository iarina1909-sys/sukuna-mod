package com.kokushiboeyes;

import net.minecraft.client.Minecraft;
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

    @SubscribeEvent
    public static void key(InputEvent.Key e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getAction() != 1 || mc.screen != null || !monster()) return;
        if (mc.options.keySaveHotbarActivator.matches(e.getKey(), e.getScanCode()))
            SixEyesMod.CHANNEL.sendToServer(new SixEyesMod.Toggle());
    }

    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (!e.isAttack() || !MonsterRender.tentacleMode || !monster()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        SixEyesMod.CHANNEL.sendToServer(new SixEyesMod.Attack(Minecraft.getInstance().player.isShiftKeyDown()));
    }
}

package com.kokushiboeyes;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** N turns the six eyes on and off. */
@Mod.EventBusSubscriber(modid = "kokushiboorigin", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Keys {
    private static final KeyMapping TOGGLE = new KeyMapping("Шість очей вкл/викл", InputConstants.KEY_H, "Kokushibo");

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent e) {
        e.register(TOGGLE);
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent t) -> {
            var player = Minecraft.getInstance().player;
            if (t.phase != TickEvent.Phase.END || player == null) return;
            while (TOGGLE.consumeClick()) {
                if (!SixEyesView.active) {
                    player.displayClientMessage(Component.literal("Шість очей: origin Кокушібо не знайдено"), true);
                    continue;
                }
                SixEyesView.enabled = !SixEyesView.enabled;
                player.displayClientMessage(Component.literal("Шість очей: " + (SixEyesView.enabled ? "увімкнено" : "вимкнено")), true);
            }
        });
    }
}

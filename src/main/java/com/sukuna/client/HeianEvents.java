package com.sukuna.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Swaps the player model for the Heian Sukuna body while the Sukuna origin is active. */
public final class HeianEvents {
    private static HeianRenderer renderer;
    private static boolean inside;

    @Mod.EventBusSubscriber(modid = "sukuna", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers e) {
            renderer = new HeianRenderer(e.getContext());
        }
    }

    @Mod.EventBusSubscriber(modid = "sukuna", value = Dist.CLIENT)
    public static final class Render {
        @SubscribeEvent
        public static void player(RenderPlayerEvent.Pre e) {
            if (inside || renderer == null || !ClientState.isSukuna(e.getEntity().getId())) return;
            e.setCanceled(true);
            inside = true;
            try {
                renderer.render((AbstractClientPlayer) e.getEntity(), e.getEntity().getYRot(), e.getPartialTick(), e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight());
            } finally {
                inside = false;
            }
        }

        @SubscribeEvent
        public static void arm(RenderArmEvent e) {
            if (renderer == null || !ClientState.isSukuna(e.getPlayer().getId())) return;
            e.setCanceled(true);
            if (e.getArm() == HumanoidArm.RIGHT) renderer.renderRightHand(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), e.getPlayer());
            else renderer.renderLeftHand(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), e.getPlayer());
        }
    }
}

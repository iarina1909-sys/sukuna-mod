package com.sukuna.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.sukuna.SukunaMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "sukuna", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    static final KeyMapping PRIMARY = key("skill_a", InputConstants.KEY_J);
    static final KeyMapping SECONDARY = key("skill_b", InputConstants.KEY_K);
    static final KeyMapping EYES = key("eyes_toggle", InputConstants.KEY_H);
    static final KeyMapping MODE_KEY = key("mode_key", InputConstants.KEY_U);
    static final KeyMapping INCANT_KEY = key("incantation_key", InputConstants.KEY_I);
    static final KeyMapping FLASH_KEY = key("flash_key", InputConstants.KEY_O);
    static final KeyMapping DOMAIN_KEY = key("domain_key", InputConstants.KEY_Y);
    static final KeyMapping GRAB_KEY = key("grab_key", InputConstants.KEY_M);

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.sukuna." + name, code, "key.categories.sukuna");
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent e) {
        e.register(PRIMARY);
        e.register(SECONDARY);
        e.register(EYES);
        e.register(MODE_KEY);
        e.register(INCANT_KEY);
        e.register(FLASH_KEY);
        e.register(DOMAIN_KEY);
        e.register(GRAB_KEY);
    }

    @SubscribeEvent
    public static void renderers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(SukunaMod.DOMAIN.get(), DomainRenderer::new);
    }

    @SubscribeEvent
    public static void overlay(RegisterGuiOverlaysEvent e) {
        e.registerAboveAll("hud", (gui, graphics, partial, width, height) -> ClientEvents.hud(graphics, width, height));
    }

    @SubscribeEvent
    public static void particles(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(SukunaMod.SLASH_H.get(), s -> provider(s, 0F, 1.6F, 5));
        e.registerSpriteSet(SukunaMod.SLASH_D1.get(), s -> provider(s, 0.7F, 1.6F, 5));
        e.registerSpriteSet(SukunaMod.SLASH_D2.get(), s -> provider(s, -0.7F, 1.6F, 5));
        e.registerSpriteSet(SukunaMod.BLACK_FLASH.get(), s -> provider(s, 0F, 0.6F, 10));
    }

    private static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites, float roll, float size, int life) {
        return (type, level, x, y, z, dx, dy, dz) -> {
            Glow p = new Glow(level, x, y, z);
            p.pickSprite(sprites);
            p.setup(roll, size, life);
            return p;
        };
    }

    static class Glow extends TextureSheetParticle {
        Glow(ClientLevel level, double x, double y, double z) {
            super(level, x, y, z);
            this.gravity = 0;
            this.hasPhysics = false;
        }

        void setup(float angle, float size, int life) {
            this.roll = angle;
            this.oRoll = angle;
            this.quadSize = size;
            this.lifetime = life;
        }

        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
        @Override protected int getLightColor(float partial) { return 15728880; }
    }
}

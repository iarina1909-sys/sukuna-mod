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

    private static net.minecraft.client.KeyMapping find(String suffix, KeyMapping fallback) {
        for (KeyMapping m : net.minecraft.client.Minecraft.getInstance().options.keyMappings)
            if (m.getName().contains("origins") && m.getName().endsWith(suffix)) return m;
        return fallback;
    }

    /** Origins' own "Primary Active Ability" key (own fallback key if Origins has none). */
    static KeyMapping primary() { return find("primary_active", PRIMARY); }

    /** Origins' own "Secondary Active Ability" key. */
    static KeyMapping secondary() { return find("secondary_active", SECONDARY); }

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.sukuna." + name, code, "key.categories.sukuna");
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent e) {
        e.register(PRIMARY);
        e.register(SECONDARY);
        e.register(EYES);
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
        e.registerSpriteSet(SukunaMod.SLASH_H.get(), s -> provider(s, 0F, 2.6F, 6));
        e.registerSpriteSet(SukunaMod.SLASH_D1.get(), s -> provider(s, 0.5F, 2.6F, 6));
        e.registerSpriteSet(SukunaMod.SLASH_D2.get(), s -> provider(s, -0.5F, 2.6F, 6));
        e.registerSpriteSet(SukunaMod.BLACK_FLASH.get(), s -> provider(s, 0F, 0.6F, 10));
    }

    private static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites, float roll, float size, int life) {
        return (type, level, x, y, z, dx, dy, dz) -> {
            Glow p = new Glow(level, x, y, z);
            p.pickSprite(sprites);
            p.setup(roll + (level.random.nextFloat() - 0.5F) * 0.5F, size * (0.7F + level.random.nextFloat() * 0.7F), life);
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

        @Override public void tick() {
            super.tick();
            this.alpha = Math.max(0F, 1F - (float) this.age / this.lifetime);
        }

        @Override public float getQuadSize(float partial) {
            float t = (this.age + partial) / this.lifetime;
            return this.quadSize * (0.85F + 0.3F * Math.min(1F, t * 3F)); // snaps out fast
        }

        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
        @Override protected int getLightColor(float partial) { return 15728880; }
    }
}

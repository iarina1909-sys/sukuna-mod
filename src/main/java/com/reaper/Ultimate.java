package com.reaper;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The ultimate form, entered with the Soul of the Reaper: 90 s of power, free abilities and short cooldowns. */
@Mod.EventBusSubscriber(modid = "reaper")
public final class Ultimate {
    static final int DURATION = 90 * 20;
    private static final Map<UUID, Long> END = new ConcurrentHashMap<>();

    static boolean active(ServerPlayer p) {
        Long end = END.get(p.getUUID());
        return end != null && end > p.level().getGameTime();
    }

    /** Cooldowns are four times shorter in the ultimate form. */
    static int cooldown(ServerPlayer p, int ticks) { return active(p) ? ticks / 4 : ticks; }

    static boolean start(ServerPlayer p) {
        if (!ReaperEvents.ACTIVE.contains(p.getUUID())) return false;
        if (active(p)) { ReaperEvents.say(p, "You are already in the ultimate form"); return false; }
        END.put(p.getUUID(), p.level().getGameTime() + DURATION);
        ReaperEvents.setSouls(p, ReaperEvents.MAX_SOULS);
        p.setHealth(p.getMaxHealth());
        ServerLevel l = p.serverLevel();
        l.playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.8F, 1.4F);
        l.playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 2.0F, 0.6F);
        l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 120, 0.6, 1.0, 0.6, 0.12);
        l.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1, p.getZ(), 60, 0.8, 1.0, 0.8, 0.08);
        ReaperEvents.say(p, "ULTIMATE FORM");
        ReaperEvents.sync(p);
        return true;
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        Long end = END.get(p.getUUID());
        if (end == null) return;
        long now = p.level().getGameTime();
        if (end <= now || !ReaperEvents.ACTIVE.contains(p.getUUID())) {
            END.remove(p.getUUID());
            ReaperEvents.say(p, "The ultimate form fades");
            return;
        }
        if (!p.isAlive()) return;
        if (p.tickCount % 10 == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 2, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 2, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 1, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 30, 1, false, false));
            ReaperEvents.setSouls(p, ReaperEvents.MAX_SOULS);
        }
        if (p.tickCount % 2 == 0) {
            ServerLevel l = p.serverLevel();
            l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 0.2, p.getZ(), 3, 0.4, 0.1, 0.4, 0.02);
            l.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1.0, p.getZ(), 1, 0.5, 0.8, 0.5, 0.02);
        }
        if ((end - now) == 200) ReaperEvents.say(p, "Ultimate form: 10 s left");
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) END.remove(p.getUUID());
    }
}

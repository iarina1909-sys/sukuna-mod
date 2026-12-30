package com.reaper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Soul Killer (Secondary key): a scythe strike, then a tentacle bursts from behind the target and pierces it. */
@Mod.EventBusSubscriber(modid = "reaper")
public final class SoulKiller {
    static final int COST = 50, COOLDOWN_TICKS = 19 * 20;
    private static final Map<UUID, Long> COOLDOWN = new ConcurrentHashMap<>();
    private static final ArrayList<Pending> PENDING = new ArrayList<>();

    private static final class Pending {
        int left;
        final Runnable run;
        Pending(int left, Runnable run) { this.left = left; this.run = run; }
    }

    static int cooldownLeft(ServerPlayer p) {
        return (int) Math.max(0, COOLDOWN.getOrDefault(p.getUUID(), 0L) - p.level().getGameTime());
    }

    static void use(ServerPlayer p) {
        if (Ultimate.active(p)) return;
        UUID u = p.getUUID();
        if (!ReaperEvents.ACTIVE.contains(u) || !p.isAlive() || p.isSpectator()) return;
        long now = p.level().getGameTime();
        long ready = COOLDOWN.getOrDefault(u, 0L);
        if (ready > now) { ReaperEvents.say(p, "Soul Killer: " + ((ready - now) / 20 + 1) + " s"); return; }
        LivingEntity t = SoulPrison.lookTarget(p, 4.5, false);
        if (t == null) { ReaperEvents.say(p, "Soul Killer: no target in reach"); return; }
        if (!ReaperEvents.spend(p, COST)) return;
        COOLDOWN.put(u, now + COOLDOWN_TICKS);
        ServerLevel l = p.serverLevel();
        p.swing(InteractionHand.MAIN_HAND, true);
        arc(l, p);
        t.invulnerableTime = 0;
        t.hurt(p.damageSources().playerAttack(p), 10.0F); // 5 hearts
        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.5F, 0.5F);
        l.playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.2F, 0.8F);
        final int id = t.getId();
        final Vec3 where = t.getBoundingBox().getCenter();
        PENDING.add(new Pending(10, () -> pierce(p, l, id, where)));
        ReaperEvents.sync(p);
    }

    private static void arc(ServerLevel l, ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        for (int i = -5; i <= 5; i++) {
            Vec3 at = eye.add(look.yRot((float) Math.toRadians(i * 14)).scale(2.6)).add(0, -0.4 + (5 - Math.abs(i)) * 0.07, 0);
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.01);
        }
    }

    private static void pierce(ServerPlayer p, ServerLevel l, int id, Vec3 lastSeen) {
        LivingEntity t = l.getEntity(id) instanceof LivingEntity le ? le : null;
        boolean alive = t != null && t.isAlive();
        Vec3 c = t != null ? t.getBoundingBox().getCenter() : lastSeen; // the tentacle also shows if the strike already killed the target
        Vec3 away = new Vec3(c.x - p.getX(), 0, c.z - p.getZ());
        away = away.lengthSqr() < 1.0E-4 ? p.getLookAngle().multiply(1, 0, 1) : away;
        away = away.normalize();
        Vec3 start = c.add(away.scale(2.2)), dir = away.scale(-1); // behind the target, going through it towards the Reaper
        ReaperMod.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(c.x, c.y, c.z, 64, l.dimension())),
                new ReaperMod.Pierce(start.x, start.y, start.z, dir.x, dir.y, dir.z));
        for (int i = 0; i <= 8; i++) {
            Vec3 at = start.add(dir.scale(i * 0.55));
            l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y, at.z, 2, 0.1, 0.1, 0.1, 0.02);
        }
        l.playSound(null, BlockPos.containing(c), SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.PLAYERS, 1.4F, 0.9F);
        if (!alive) return;
        t.invulnerableTime = 0;
        t.hurt(p.damageSources().playerAttack(p), 4.0F); // 2 hearts
        if (t instanceof Player) t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0)); // blinds only players, 3 s
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || PENDING.isEmpty()) return;
        for (Pending p : new ArrayList<>(PENDING))
            if (--p.left <= 0) {
                PENDING.remove(p);
                p.run.run();
            }
    }
}

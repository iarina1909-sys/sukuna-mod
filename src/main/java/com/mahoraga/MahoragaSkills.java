package com.mahoraga;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** All skills of Mahoraga: 3 modes in the base form, 2 modes in each awakened form. */
public final class MahoragaSkills {
    static final String[] FORMS = {"MAHORAGA", "ADAPTED MAHORAGA", "ULTIMATE GENERAL"};
    static final String[][] MODES = {{"DIVINE GENERAL", "EXTERMINATOR", "WHEEL"}, {"EIGHT HANDS", "IMMORTAL"}, {"ANNIHILATION", "ETERNITY"}};
    static final String[][][] NAMES = {
            {{"Sword of Extermination", "Divine Rush", "Wheel Turn", "Show adaptations"},
                    {"Triple Slash", "Extermination Wave", "Sword Spin", "Execution"},
                    {"Absolute Guard", "Adapt Burst", "Total Adaptation", "Adaptive Counter"}},
            {{"Sword Rain", "Dharma Slash", "Adaptation Explosion", "Wheel Break"},
                    {"Eternal Guard", "Phenomenon Seal", "Rebirth Wheel", "Mirror Wheel"}},
            {{"Sword Storm", "World Cutter", "Divine Execution", "Adaptation Singularity"},
                    {"Invincible Wheel", "Slow the World", "Wheel Resurrection", "Final Adaptation"}}};
    private static final Random RND = new Random();

    // ------------------------------------------------------------------ helpers
    static boolean valid(ServerPlayer p, LivingEntity x) {
        return x != p && x.isAlive() && !(x instanceof ArmorStand) && !(x instanceof ServerPlayer sp && (sp.isSpectator() || sp.isCreative()));
    }

    static List<LivingEntity> foes(ServerPlayer p, double r) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), x -> valid(p, x) && x.distanceTo(p) <= r);
    }

    static void hit(ServerPlayer p, LivingEntity t, float dmg) {
        MahoragaEvents.inSkill = true;
        t.invulnerableTime = 0;
        t.hurt(p.damageSources().playerAttack(p), dmg);
        MahoragaEvents.inSkill = false;
    }

    static void dispel(LivingEntity t) {
        List<MobEffect> good = new ArrayList<>();
        for (MobEffectInstance m : t.getActiveEffects()) if (m.getEffect().getCategory() == MobEffectCategory.BENEFICIAL) good.add(m.getEffect());
        for (MobEffect m : good) t.removeEffect(m);
    }

    private static boolean boss(LivingEntity x) {
        return x instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon || x instanceof net.minecraft.world.entity.boss.wither.WitherBoss;
    }

    private static Vec3 flat(ServerPlayer p) {
        Vec3 l = p.getLookAngle(), f = new Vec3(l.x, 0, l.z);
        return f.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : f.normalize();
    }

    private static void gold(ServerLevel l, Vec3 at, int n, double spread) {
        l.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.85F, 0.3F), 1.6F), at.x, at.y, at.z, n, spread, spread, spread, 0);
        l.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, Math.max(1, n / 3), spread, spread, spread, 0.02);
    }

    /** A cone in front of the player. */
    private static int arc(ServerPlayer p, double range, double cos, float dmg, boolean dispel) {
        ServerLevel l = p.serverLevel();
        Vec3 look = p.getLookAngle(), eye = p.getEyePosition();
        int n = 0;
        for (LivingEntity t : foes(p, range)) {
            Vec3 to = t.getBoundingBox().getCenter().subtract(eye);
            if (to.normalize().dot(look) < cos) continue;
            if (dispel) dispel(t);
            hit(p, t, dmg);
            t.setDeltaMovement(look.x * 0.6, 0.25, look.z * 0.6);
            t.hurtMarked = true;
            n++;
        }
        for (int i = -4; i <= 4; i++) {
            Vec3 at = eye.add(look.yRot((float) Math.toRadians(i * 13)).scale(Math.min(range, 4.0) * 0.8)).add(0, -0.6, 0);
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            gold(l, at, 3, 0.15);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.5F, 0.5F);
        return n;
    }

    /** A long slash that pierces everything in a band along the look direction. */
    private static int line(ServerPlayer p, double len, double half, float dmg, boolean dispel) {
        ServerLevel l = p.serverLevel();
        Vec3 look = p.getLookAngle(), eye = p.getEyePosition(), end = eye.add(look.scale(len));
        int n = 0;
        for (double t = 1; t <= len; t += 0.8) {
            Vec3 pt = eye.add(look.scale(t)).add(0, -0.4, 0);
            gold(l, pt, 2, Math.min(half, 1.5) * 0.4);
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y, pt.z, 1, half * 0.5, 0.3, half * 0.5, 0);
        }
        for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(half + 1), y -> valid(p, y))) {
            Vec3 c = x.getBoundingBox().getCenter().subtract(eye);
            double t = c.dot(look);
            if (t < 0 || t > len || c.subtract(look.scale(t)).length() > half) continue;
            if (dispel) dispel(x);
            hit(p, x, dmg);
            x.setDeltaMovement(look.x * 0.5, 0.3, look.z * 0.5);
            x.hurtMarked = true;
            n++;
        }
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.PLAYERS, 2.0F, 1.2F);
        return n;
    }

    private static void ring(ServerPlayer p, double r, float dmg, double knock) {
        ServerLevel l = p.serverLevel();
        for (LivingEntity t : foes(p, r)) {
            hit(p, t, dmg);
            Vec3 away = t.position().subtract(p.position()).multiply(1, 0, 1);
            if (away.lengthSqr() > 1.0E-4) t.setDeltaMovement(away.normalize().scale(knock).add(0, 0.5, 0));
            t.hurtMarked = true;
        }
        for (int i = 0; i < 60; i++) {
            double a = i * Math.PI / 30;
            for (double k = 1; k <= r; k += r / 5) gold(l, new Vec3(p.getX() + Math.cos(a) * k, p.getY() + 0.5, p.getZ() + Math.sin(a) * k), 1, 0.05);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2.5F, 0.8F);
    }

    /** Swords of the eight handles fall from the sky. */
    private static void swords(ServerPlayer p, Vec3 center, double radius, int count, int span, float dmg) {
        ServerLevel l = p.serverLevel();
        int[] age = {0};
        MahoragaEvents.TASKS.add(() -> {
            if (age[0]++ >= span || !p.isAlive() || p.level() != l) return true;
            int per = Math.max(1, count / span);
            for (int i = 0; i < per; i++) {
                List<LivingEntity> fs = foes(p, radius + 10);
                Vec3 at;
                if (!fs.isEmpty() && RND.nextInt(3) > 0) at = fs.get(RND.nextInt(fs.size())).position();
                else at = center.add((RND.nextDouble() - 0.5) * radius * 2, 0, (RND.nextDouble() - 0.5) * radius * 2);
                for (int y = 22; y >= 0; y -= 2) gold(l, at.add(0, y, 0), 2, 0.1);
                MahoragaEvents.later(6, () -> {
                    l.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 2, 0.6, 0.3, 0.6, 0);
                    gold(l, at.add(0, 0.5, 0), 20, 0.8);
                    l.playSound(null, BlockPos.containing(at), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.0F, 1.4F);
                    for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(at.x - 3, at.y - 2, at.z - 3, at.x + 3, at.y + 4, at.z + 3), y -> valid(p, y))) hit(p, x, dmg);
                });
            }
            return false;
        });
    }

    private static LivingEntity aimed(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity t : foes(p, range)) {
            var h = t.getBoundingBox().inflate(0.6).clip(eye, eye.add(look.scale(range)));
            if (h.isPresent() && eye.distanceToSqr(h.get()) < bd) { bd = eye.distanceToSqr(h.get()); best = t; }
        }
        return best;
    }

    private static void cleanse(ServerPlayer p) {
        List<MobEffect> bad = new ArrayList<>();
        for (MobEffectInstance m : p.getActiveEffects()) if (m.getEffect().getCategory() == MobEffectCategory.HARMFUL) bad.add(m.getEffect());
        for (MobEffect m : bad) p.removeEffect(m);
    }

    private static void completeAll(ServerPlayer p, MahoragaEvents.Data d) {
        CompoundTag t = MahoragaEvents.adapt(p);
        for (String k : new ArrayList<>(t.getAllKeys())) MahoragaEvents.complete(p, d, k, k);
    }

    // ------------------------------------------------------------------ dispatch
    static void cast(ServerPlayer p, MahoragaEvents.Data d, int kind) {
        int idx = MahoragaEvents.cdIndex(d, kind);
        if (!MahoragaEvents.ready(p, d, idx)) return;
        int cd = run(p, d, d.form * 100 + d.mode * 10 + kind);
        if (cd >= 0) d.cd[idx] = p.level().getGameTime() + cd;
    }

    /** Returns the cooldown in ticks, or -1 when the skill could not be used. */
    private static int run(ServerPlayer p, MahoragaEvents.Data d, int id) {
        ServerLevel l = p.serverLevel();
        long now = l.getGameTime();
        Vec3 look = p.getLookAngle();
        switch (id) {
            // ---- base form, DIVINE GENERAL
            case 0 -> { p.swing(InteractionHand.MAIN_HAND, true); arc(p, 5.5, 0.35, 24.0F, true); return 160; }
            case 1 -> { // Divine Rush
                Vec3 dir = new Vec3(look.x, Math.max(-0.2, Math.min(0.3, look.y)), look.z).normalize();
                java.util.Set<java.util.UUID> done = new java.util.HashSet<>();
                int[] age = {0};
                MahoragaEvents.TASKS.add(() -> {
                    if (age[0]++ >= 8 || !p.isAlive() || p.level() != l) return true;
                    p.setDeltaMovement(dir.scale(1.6));
                    p.hurtMarked = true;
                    p.fallDistance = 0;
                    l.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.5, p.getZ(), 6, 0.3, 0.3, 0.3, 0.05);
                    for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(1.6), x -> valid(p, x)))
                        if (done.add(t.getUUID())) { hit(p, t, 10.0F); t.setDeltaMovement(dir.x, 0.4, dir.z); t.hurtMarked = true; }
                    return false;
                });
                l.playSound(null, p.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.5F, 1.2F);
                return 200;
            }
            default -> { }
        }
        return runMore(p, d, id, l, now, look);
    }

    private static int runMore(ServerPlayer p, MahoragaEvents.Data d, int id, ServerLevel l, long now, Vec3 look) {
        switch (id) {
            case 2 -> { // Wheel Turn
                if (d.last == null) { MahoragaEvents.say(p, "You have not been hurt yet: nothing to adapt to"); return -1; }
                MahoragaEvents.complete(p, d, d.last, d.lastLabel);
                p.heal(16.0F);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 3, false, false));
                return 1200;
            }
            case 3 -> {
                CompoundTag t = MahoragaEvents.adapt(p);
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal("--- The wheel of Mahoraga: " + MahoragaEvents.fullKinds(p) + " complete, " + t.getAllKeys().size() + " kinds ---"));
                for (String k : t.getAllKeys()) p.sendSystemMessage(net.minecraft.network.chat.Component.literal(k + ": " + (int) Math.min(100, t.getFloat(k) / MahoragaEvents.need(p, k) * 100) + "%"));
                return 0;
            }
            // ---- EXTERMINATOR
            case 10 -> { for (int i = 0; i < 3; i++) MahoragaEvents.later(1 + i * 6, () -> arc(p, 6.0, 0.2, 10.0F, false)); p.swing(InteractionHand.MAIN_HAND, true); return 200; }
            case 11 -> { line(p, 25, 2.5, 20.0F, true); return 300; }
            case 12 -> { ring(p, 7, 16.0F, 1.3); return 240; }
            case 13 -> { // Execution: appear behind the aimed target
                LivingEntity t = aimed(p, 15);
                if (t == null) { MahoragaEvents.say(p, "Look at an enemy"); return -1; }
                Vec3 f = flat(p), to = t.position().add(f.scale(1.6));
                gold(l, p.position().add(0, 1, 0), 30, 0.5);
                p.teleportTo(to.x, t.getY(), to.z);
                hit(p, t, 30.0F);
                if (t.isAlive() && !boss(t) && !(t instanceof ServerPlayer) && t.getHealth() < t.getMaxHealth() * 0.3F) t.hurt(t.damageSources().genericKill(), Float.MAX_VALUE);
                gold(l, t.position().add(0, 1, 0), 30, 0.5);
                l.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.5F, 0.6F);
                return 400;
            }
            // ---- WHEEL
            case 20 -> { d.guardUntil = now + 80; l.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.0F, 1.4F); MahoragaEvents.say(p, "Absolute Guard (4 s)"); return 600; }
            case 21 -> { ring(p, 10, Math.max(6, Math.min(60, 3 * MahoragaEvents.fullKinds(p))), 1.6); return 500; }
            case 22 -> { completeAll(p, d); p.heal(20.0F); return 2400; }
            case 23 -> { d.counterUntil = now + 100; MahoragaEvents.say(p, "Adaptive Counter: hits are returned (5 s)"); return 900; }
            // ---- ADAPTED MAHORAGA: EIGHT HANDS
            case 100 -> { swords(p, p.position().add(look.x * 8, 0, look.z * 8), 12, 24, 40, 12.0F); return 400; }
            case 101 -> { line(p, 30, 4.5, 45.0F, true); p.swing(InteractionHand.MAIN_HAND, true); return 500; }
            case 102 -> { ring(p, 14, Math.max(12, Math.min(120, 4 * MahoragaEvents.fullKinds(p))), 2.0); return 800; }
            case 103 -> {
                for (LivingEntity t : foes(p, 15)) {
                    dispel(t);
                    t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2));
                    t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 2));
                    gold(l, t.position().add(0, 1, 0), 15, 0.4);
                }
                l.playSound(null, p.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 3.0F, 0.5F);
                return 600;
            }
            // ---- IMMORTAL
            case 110 -> { d.guardUntil = now + 160; p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 160, 2, false, false)); MahoragaEvents.say(p, "Eternal Guard (8 s)"); return 800; }
            case 111 -> {
                LivingEntity t = aimed(p, 30);
                if (t == null) { MahoragaEvents.say(p, "Look at an enemy"); return -1; }
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 9));
                t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 3));
                if (t instanceof Mob m && !m.isNoAi()) { m.setNoAi(true); MahoragaEvents.later(120, () -> m.setNoAi(false)); }
                gold(l, t.position().add(0, 1, 0), 60, 0.6);
                return 300;
            }
            case 112 -> { p.setHealth(p.getMaxHealth()); cleanse(p); p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 3, false, false)); gold(l, p.position().add(0, 1, 0), 60, 0.8); return 1800; }
            case 113 -> { d.counterUntil = now + 160; MahoragaEvents.say(p, "Mirror Wheel: hits are returned (8 s)"); return 900; }
            // ---- ULTIMATE GENERAL: ANNIHILATION
            case 200 -> { swords(p, p.position(), 20, 80, 100, 12.0F); return 600; }
            case 201 -> { line(p, 60, 7.5, 80.0F, true); p.swing(InteractionHand.MAIN_HAND, true); return 700; }
            case 202 -> {
                for (LivingEntity t : foes(p, 25)) {
                    if (!boss(t) && !(t instanceof ServerPlayer) && t.getHealth() < t.getMaxHealth() * 0.5F) t.hurt(t.damageSources().genericKill(), Float.MAX_VALUE);
                    else hit(p, t, 30.0F);
                    gold(l, t.position().add(0, 1, 0), 20, 0.5);
                }
                l.playSound(null, p.blockPosition(), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 3.0F, 0.6F);
                return 1800;
            }
            case 203 -> {
                for (LivingEntity t : foes(p, 20)) {
                    Vec3 to = p.position().subtract(t.position());
                    t.setDeltaMovement(to.normalize().scale(2.0));
                    t.hurtMarked = true;
                }
                float dmg = Math.max(10, Math.min(100, 5 * MahoragaEvents.fullKinds(p)));
                MahoragaEvents.later(12, () -> ring(p, 6, dmg, 1.0));
                l.playSound(null, p.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 3.0F, 0.6F);
                return 1200;
            }
            // ---- ETERNITY
            case 210 -> { d.guardUntil = now + 300; completeAll(p, d); MahoragaEvents.say(p, "Invincible Wheel (15 s)"); return 1800; }
            case 211 -> {
                for (LivingEntity t : foes(p, 30)) {
                    t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 4));
                    t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 2));
                }
                l.playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 3.0F, 0.5F);
                return 900;
            }
            case 212 -> { d.reviveUntil = now + 1200; MahoragaEvents.say(p, "Wheel Resurrection: you will survive one death (60 s)"); return 3600; }
            case 213 -> { completeAll(p, d); d.boostUntil = now + 400; p.heal(40.0F); MahoragaEvents.say(p, "Final Adaptation: +100% sword damage (20 s)"); return 2400; }
            default -> { return -1; }
        }
    }
}

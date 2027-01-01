package com.reaper;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Soul Prison. Primary key: start capturing the mob you look at (costs 10 souls). A timing mini-game decides it:
 * a cursor sweeps a bar, press the key while it is inside the green zone three times before three misses.
 * The captured mob becomes a puppet that fights for the Reaper; Shift + Primary opens the command menu.
 */
@Mod.EventBusSubscriber(modid = "reaper")
public final class SoulPrison {
    static final String TAG = "reaper_owner";
    static final int COST = 40, COOLDOWN_TICKS = 500, VOID_COST = 20, PERIOD = 24, NEED = 3, MAX_MISSES = 3;
    static final Map<UUID, Set<UUID>> PUPPETS = new ConcurrentHashMap<>();
    private static final Map<UUID, Capture> CAPTURE = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> MODE = new ConcurrentHashMap<>(); // 1 attack all, 2 defend, 3 follow, 4 target
    private static final Map<UUID, Integer> FOCUS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new ConcurrentHashMap<>();
    private static boolean setting;

    private static final class Capture {
        final int mobId;
        final long start, deadline;
        final boolean oldNoAi;
        int progress, strikes;
        double center = 0.5, half;
        Capture(int mobId, long start, boolean oldNoAi, double half) {
            this.mobId = mobId; this.start = start; this.deadline = start + 20 * 20; this.oldNoAi = oldNoAi; this.half = half;
        }
        double cursor(long now) {
            double ph = ((now - start) % PERIOD) / (double) PERIOD;
            return ph < 0.5 ? ph * 2 : 2 - ph * 2;
        }
    }

    // ------------------------------------------------------------------ helpers
    static int count(ServerPlayer p) {
        Set<UUID> s = PUPPETS.get(p.getUUID());
        return s == null ? 0 : s.size();
    }

    static boolean isPuppetOf(Entity e, UUID owner) {
        Set<UUID> s = PUPPETS.get(owner);
        return s != null && s.contains(e.getUUID());
    }

    private static UUID ownerOf(Entity e) {
        if (!(e instanceof Mob) || !e.getPersistentData().contains(TAG)) return null;
        try {
            UUID o = UUID.fromString(e.getPersistentData().getString(TAG));
            return isPuppetOf(e, o) ? o : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    static boolean valid(ServerPlayer p, LivingEntity t) {
        return t != p && t.isAlive() && !(t instanceof ArmorStand) && ownerOf(t) == null
                && !(t instanceof TamableAnimal ta && ta.isOwnedBy(p))
                && !(t instanceof Player o && (o.isCreative() || o.isSpectator()));
    }

    static LivingEntity lookTarget(ServerPlayer p, double range, boolean puppetsOnly) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(range));
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), x -> x != p && x.isAlive())) {
            if (puppetsOnly ? !isPuppetOf(t, p.getUUID()) : (!valid(p, t))) continue;
            var hit = t.getBoundingBox().inflate(0.3).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < bd) { bd = eye.distanceToSqr(hit.get()); best = t; }
        }
        return best;
    }

    private static void setTarget(Mob m, LivingEntity t) {
        setting = true;
        try { m.setTarget(t); } finally { setting = false; }
    }

    private static void mini(ServerPlayer p, boolean active, Capture c, long now) {
        ReaperMod.Mini m = active
                ? new ReaperMod.Mini(true, (int) (now - c.start), PERIOD, (int) (c.center * 1000), (int) (c.half * 1000), c.progress, c.strikes)
                : new ReaperMod.Mini(false, 0, PERIOD, 0, 0, 0, 0);
        ReaperMod.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), m);
    }

    // ------------------------------------------------------------------ capture and the mini-game
    static void primary(ServerPlayer p) {
        if (Ultimate.active(p) && Ultimate.data(p).form != 2) return; // puppet skills exist in the Void Sovereign form only
        UUID u = p.getUUID();
        if (!ReaperEvents.ACTIVE.contains(u) || !p.isAlive()) return;
        long now = p.level().getGameTime();
        Capture c = CAPTURE.get(u);
        if (c != null) { pull(p, c, now); return; }
        if (COOLDOWN.getOrDefault(u, 0L) > now) { ReaperEvents.say(p, "Soul Prison: " + ((COOLDOWN.get(u) - now) / 20 + 1) + " s"); return; }
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(14));
        Mob target = null;
        double bd = Double.MAX_VALUE;
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(14), x -> x.isAlive() && ownerOf(x) == null)) {
            var hit = m.getBoundingBox().inflate(0.3).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < bd) { bd = eye.distanceToSqr(hit.get()); target = m; }
        }
        if (target == null) { ReaperEvents.say(p, "Soul Prison: look at a mob"); return; }
        if (target.getMaxHealth() > 100.0F) { ReaperEvents.say(p, "This soul is too strong (over 50 hearts)"); return; }
        if (!ReaperEvents.spend(p, COST)) return;
        COOLDOWN.put(u, now + COOLDOWN_TICKS); // 25 s from the start of the attempt
        double half = Math.max(0.08, 0.25 - target.getMaxHealth() / 100.0 * 0.12); // stronger mobs: smaller zone
        Capture cap = new Capture(target.getId(), now, target.isNoAi(), half);
        cap.center = 0.25 + p.getRandom().nextDouble() * 0.5;
        CAPTURE.put(u, cap);
        target.setNoAi(true);
        target.getNavigation().stop();
        freeze(p);
        p.level().playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.5F, 0.7F);
        mini(p, true, cap, now);
        ReaperEvents.sync(p);
    }

    private static void freeze(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, 6, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.JUMP, 15, 128, false, false));
    }

    private static void unfreeze(ServerPlayer p) {
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        p.removeEffect(MobEffects.JUMP);
    }

    private static void pull(ServerPlayer p, Capture c, long now) {
        ServerLevel l = p.serverLevel();
        boolean ok = Math.abs(c.cursor(now) - c.center) <= c.half;
        Entity e = l.getEntity(c.mobId);
        if (e != null) l.sendParticles(ok ? ParticleTypes.SOUL : ParticleTypes.SMOKE, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 8, 0.3, 0.3, 0.3, 0.05);
        if (ok) { c.progress++; c.center = 0.15 + p.getRandom().nextDouble() * 0.7; }
        else c.strikes++;
        p.level().playSound(null, p.blockPosition(), ok ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.NOTE_BLOCK_BASS.get(), SoundSource.PLAYERS, 1F, ok ? 1.4F : 0.6F);
        if (c.progress >= NEED) success(p, c, now);
        else if (c.strikes >= MAX_MISSES) end(p, c, true, now);
        else mini(p, true, c, now);
    }

    private static void success(ServerPlayer p, Capture c, long now) {
        UUID u = p.getUUID();
        CAPTURE.remove(u);
        unfreeze(p);
        if (p.serverLevel().getEntity(c.mobId) instanceof Mob m && m.isAlive()) {
            m.setNoAi(c.oldNoAi);
            m.getPersistentData().putString(TAG, u.toString());
            m.setPersistenceRequired();
            PUPPETS.computeIfAbsent(u, k -> ConcurrentHashMap.newKeySet()).add(m.getUUID());
            MODE.putIfAbsent(u, 3);
            setTarget(m, null);
            p.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, m.getX(), m.getY() + 1, m.getZ(), 30, 0.4, 0.6, 0.4, 0.05);
            ReaperEvents.say(p, "Soul captured: " + m.getName().getString());
        }
        mini(p, false, c, now);
        ReaperEvents.sync(p);
    }

    /** Ends a capture without a result: lost (with the penalty) or broken (no penalty). */
    private static void end(ServerPlayer p, Capture c, boolean lost, long now) {
        UUID u = p.getUUID();
        CAPTURE.remove(u);
        unfreeze(p);
        if (p.serverLevel().getEntity(c.mobId) instanceof Mob m) m.setNoAi(c.oldNoAi);
        if (lost) {
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 0));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 0));
            ReaperEvents.say(p, "The soul resisted: Weakness and Slowness");
        } else ReaperEvents.say(p, "Capture broken");
        mini(p, false, c, now);
        ReaperEvents.sync(p);
    }

    // ------------------------------------------------------------------ per tick
    static void tick(ServerPlayer p, ServerLevel l) {
        UUID u = p.getUUID();
        long now = l.getGameTime();
        Capture c = CAPTURE.get(u);
        if (c != null) {
            if (!(l.getEntity(c.mobId) instanceof Mob m) || !m.isAlive() || m.distanceTo(p) > 24) { end(p, c, false, now); }
            else if (now > c.deadline) end(p, c, true, now);
            else {
                if (p.tickCount % 10 == 0) freeze(p);
                m.setDeltaMovement(0, Math.min(0, m.getDeltaMovement().y), 0);
                m.getNavigation().stop();
                if (p.tickCount % 4 == 0) {
                    Vec3 a = p.getEyePosition().add(0, -0.4, 0), b = m.getBoundingBox().getCenter();
                    for (int i = 1; i < 6; i++) {
                        Vec3 at = a.add(b.subtract(a).scale(i / 6.0));
                        l.sendParticles(ParticleTypes.SOUL, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0);
                    }
                }
            }
        }
        if (p.tickCount % 10 == 0) control(p, l);
    }

    private static void control(ServerPlayer p, ServerLevel l) {
        UUID u = p.getUUID();
        Set<UUID> set = PUPPETS.get(u);
        if (set == null || set.isEmpty()) return;
        int mode = MODE.getOrDefault(u, 3);
        LivingEntity focus = null;
        if (mode == 4) {
            if (l.getEntity(FOCUS.getOrDefault(u, -1)) instanceof LivingEntity f && f.isAlive()) focus = f;
            else { MODE.put(u, 3); mode = 3; }
        }
        for (Iterator<UUID> it = set.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            Entity e = l.getEntity(id);
            if (e == null) continue; // unloaded or in another dimension
            if (!(e instanceof Mob m) || !m.isAlive()) { it.remove(); continue; }
            LivingEntity target = null;
            if (mode == 1) {
                double best = Double.MAX_VALUE;
                for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, m.getBoundingBox().inflate(16), x -> x != m && valid(p, x))) {
                    double d = t.distanceToSqr(m);
                    if (d < best) { best = d; target = t; }
                }
            } else if (mode == 2) {
                LivingEntity hurtBy = p.getLastHurtByMob(), hurt = p.getLastHurtMob();
                if (hurtBy != null && hurtBy.isAlive() && valid(p, hurtBy)) target = hurtBy;
                else if (hurt != null && hurt.isAlive() && valid(p, hurt) && p.tickCount - p.getLastHurtMobTimestamp() < 200) target = hurt;
            } else if (mode == 4) target = focus;
            setTarget(m, target);
            if (target != null) {
                m.getNavigation().moveTo(target, 1.15);
                if (m.getAttribute(Attributes.ATTACK_DAMAGE) == null && p.tickCount % 20 == 0
                        && m.distanceTo(target) < 2.2 + m.getBbWidth()) { // peaceful mobs have no attack: they ram
                    target.hurt(m.damageSources().mobAttack(m), 2.0F);
                    m.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                }
            } else {
                if (m.distanceTo(p) > 24) { m.moveTo(p.getX(), p.getY(), p.getZ()); m.getNavigation().stop(); }
                else if (m.distanceTo(p) > 5) m.getNavigation().moveTo(p, 1.2);
            }
            if (p.tickCount % 40 == 0) l.sendParticles(ParticleTypes.SOUL, m.getX(), m.getY() + m.getBbHeight() + 0.2, m.getZ(), 1, 0.1, 0.1, 0.1, 0.01);
        }
    }

    // ------------------------------------------------------------------ commands (the menu)
    static void command(ServerPlayer p, int n) {
        if (Ultimate.active(p) && Ultimate.data(p).form != 2) return;
        UUID u = p.getUUID();
        if (!ReaperEvents.ACTIVE.contains(u) || !p.isAlive()) return;
        if (count(p) == 0 && voided(p) == 0) { ReaperEvents.say(p, "You have no puppets"); return; }
        if (n != 7 && count(p) == 0) { ReaperEvents.say(p, "You have no puppets in the world"); return; }
        switch (n) {
            case 1 -> { MODE.put(u, 1); ReaperEvents.say(p, "Puppets: attack everything"); }
            case 2 -> { MODE.put(u, 2); ReaperEvents.say(p, "Puppets: defend the master"); }
            case 3 -> { MODE.put(u, 3); ReaperEvents.say(p, "Puppets: follow"); }
            case 4 -> {
                LivingEntity t = lookTarget(p, 40, false);
                if (t == null) { ReaperEvents.say(p, "Aim at a target first"); return; }
                FOCUS.put(u, t.getId());
                MODE.put(u, 4);
                ReaperEvents.say(p, "Puppets: attack " + t.getName().getString());
            }
            case 5 -> {
                LivingEntity t = lookTarget(p, 24, true);
                if (!(t instanceof Mob m)) { ReaperEvents.say(p, "Look at one of your puppets"); return; }
                PUPPETS.get(u).remove(m.getUUID());
                p.serverLevel().sendParticles(ParticleTypes.SOUL, m.getX(), m.getY() + 1, m.getZ(), 40, 0.4, 0.7, 0.4, 0.1);
                p.level().playSound(null, m.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.5F, 1.2F);
                m.discard();
                ReaperEvents.setSouls(p, ReaperEvents.souls(p) + 2);
                ReaperEvents.say(p, "Soul destroyed: +2 souls");
            }
            case 6 -> sendToVoid(p);
            case 7 -> recallAll(p);
            default -> { }
        }
        ReaperEvents.sync(p);
    }

    /** Stops a running capture (death, logout, origin lost). The puppets stay: they are saved with the mobs themselves. */
    static void cleanup(ServerPlayer p) {
        UUID u = p.getUUID();
        Capture c = CAPTURE.remove(u);
        if (c != null) {
            unfreeze(p);
            if (p.serverLevel().getEntity(c.mobId) instanceof Mob m) m.setNoAi(c.oldNoAi);
            mini(p, false, c, 0);
        }
    }

    static int cooldownLeft(ServerPlayer p) {
        return (int) Math.max(0, COOLDOWN.getOrDefault(p.getUUID(), 0L) - p.level().getGameTime());
    }

    // ------------------------------------------------------------------ the void: stored puppets
    static int voided(ServerPlayer p) { return p.getPersistentData().getList("reaper_void", 10).size(); }

    private static void sendToVoid(ServerPlayer p) {
        LivingEntity t = lookTarget(p, 24, true);
        if (!(t instanceof Mob m)) { ReaperEvents.say(p, "Look at one of your puppets"); return; }
        CompoundTag tag = new CompoundTag();
        if (!m.save(tag)) { ReaperEvents.say(p, "This puppet cannot be stored"); return; }
        if (!ReaperEvents.spend(p, VOID_COST)) return;
        tag.remove("UUID"); // a fresh identity when it comes back
        ListTag list = p.getPersistentData().getList("reaper_void", 10);
        list.add(tag);
        p.getPersistentData().put("reaper_void", list);
        PUPPETS.get(p.getUUID()).remove(m.getUUID());
        p.serverLevel().sendParticles(ParticleTypes.SOUL, m.getX(), m.getY() + 1, m.getZ(), 30, 0.4, 0.7, 0.4, 0.08);
        p.level().playSound(null, m.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.5F, 0.6F);
        m.discard();
        ReaperEvents.say(p, "Puppet sent to the void (" + voided(p) + " stored)");
    }

    private static void recallAll(ServerPlayer p) {
        ListTag list = p.getPersistentData().getList("reaper_void", 10);
        if (list.isEmpty()) { ReaperEvents.say(p, "The void is empty"); return; }
        ServerLevel l = p.serverLevel();
        int n = 0;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i).copy();
            var opt = EntityType.create(tag, l);
            if (opt.isEmpty()) continue;
            Entity e = opt.get();
            double a = p.getRandom().nextDouble() * Math.PI * 2;
            e.moveTo(p.getX() + Math.cos(a) * 2.5, p.getY(), p.getZ() + Math.sin(a) * 2.5, p.getRandom().nextFloat() * 360F, 0);
            if (l.addFreshEntity(e)) {
                n++;
                l.sendParticles(ParticleTypes.SOUL, e.getX(), e.getY() + 1, e.getZ(), 20, 0.3, 0.6, 0.3, 0.05);
            }
        }
        p.getPersistentData().put("reaper_void", new ListTag());
        p.level().playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.5F, 1.4F);
        ReaperEvents.say(p, "Recalled " + n + " puppets from the void");
    }

    /** Puppets keep their master across death, logout and restarts: the owner is saved in the mob. */
    @SubscribeEvent
    public static void join(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide || !(e.getEntity() instanceof Mob m) || !m.getPersistentData().contains(TAG)) return;
        try {
            PUPPETS.computeIfAbsent(UUID.fromString(m.getPersistentData().getString(TAG)), k -> ConcurrentHashMap.newKeySet()).add(m.getUUID());
        } catch (IllegalArgumentException ex) {
            // not one of ours
        }
    }

    // ------------------------------------------------------------------ events
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void target(LivingChangeTargetEvent e) {
        if (setting || e.getNewTarget() == null) return;
        if (ownerOf(e.getEntity()) != null) e.setCanceled(true); // puppets only attack on command
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hurt(LivingHurtEvent e) {
        LivingEntity v = e.getEntity();
        Entity a = e.getSource().getEntity();
        UUID attackerOwner = a == null ? null : ownerOf(a);
        if (attackerOwner != null && (v.getUUID().equals(attackerOwner) || isPuppetOf(v, attackerOwner))) { e.setCanceled(true); return; }
        if (a instanceof ServerPlayer sp && isPuppetOf(v, sp.getUUID())) { e.setCanceled(true); return; }
        if (v instanceof ServerPlayer rp && CAPTURE.containsKey(rp.getUUID()))
            end(rp, CAPTURE.get(rp.getUUID()), false, rp.level().getGameTime()); // a hit breaks the capture
    }
}

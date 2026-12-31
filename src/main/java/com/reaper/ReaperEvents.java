package com.reaper;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** All the server logic of the Reaper origin. */
@Mod.EventBusSubscriber(modid = "reaper")
public final class ReaperEvents {
    public static final int MAX_SOULS = 5000;
    private static final String SOULS = "reaper_souls";

    static final Set<UUID> ACTIVE = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> FORCED = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> TELE = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> KNOWN = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> CD = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> ANGRY = new ConcurrentHashMap<>();
    private static final Map<UUID, Held> HELD = new ConcurrentHashMap<>();
    private static final Map<Integer, Thrown> THROWN = new HashMap<>();

    private static final class Held {
        final int id;
        final double dist;
        final ArrayDeque<Vec3> hist = new ArrayDeque<>();
        boolean hadGravity = true;
        Held(int id, double dist) { this.id = id; this.dist = dist; }
    }

    private static final class Thrown {
        final UUID thrower;
        final double speed;
        int age;
        Thrown(UUID thrower, double speed) { this.thrower = thrower; this.speed = speed; }
    }

    // ------------------------------------------------------------------ souls
    static int souls(Player p) { return p.getPersistentData().getInt(SOULS); }

    static void setSouls(Player p, int v) { p.getPersistentData().putInt(SOULS, Mth.clamp(v, 0, MAX_SOULS)); }

    static boolean spend(ServerPlayer p, int n) {
        if (souls(p) < n) { say(p, "Not enough souls"); return false; }
        setSouls(p, souls(p) - n);
        return true;
    }

    static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    static void sync(ServerPlayer p) {
        long left = Math.max(0, CD.getOrDefault(p.getUUID(), 0L) - p.level().getGameTime());
        ReaperMod.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new ReaperMod.State(ACTIVE.contains(p.getUUID()), souls(p), TELE.contains(p.getUUID()), (int) left, SoulPrison.count(p), SoulKiller.cooldownLeft(p), SoulPrison.voided(p), SoulPrison.cooldownLeft(p)));
        Ultimate.syncState(p);
    }

    // ------------------------------------------------------------------ per player tick
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        UUID u = p.getUUID();
        if (p.tickCount % 40 == 0 && !FORCED.contains(u)) { // the origin power adds this tag
            boolean has = p.getTags().contains("reaper_heartbeat");
            p.removeTag("reaper_heartbeat");
            if (has) ACTIVE.add(u); else ACTIVE.remove(u);
        }
        if (!ACTIVE.contains(u)) {
            if (TELE.remove(u)) release(p);
            if (KNOWN.remove(u)) { SoulPrison.cleanup(p); sync(p); } // tells the client to hide the bar
            return;
        }
        KNOWN.add(u);
        if (!p.isAlive() || p.isSpectator()) return;
        ServerLevel l = p.serverLevel();

        // Night Moon
        if (p.tickCount % 20 == 0 && l.dimension() == Level.OVERWORLD) {
            long t = l.getDayTime() % 24000;
            if (t >= 13000 && t < 23000) {
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 60, 0, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, false, false));
            }
        }
        // Eye of the Death
        if (p.tickCount % 10 == 0) {
            for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(48),
                    x -> x != p && x.isAlive() && x.getHealth() < 8.0F))
                t.addEffect(new MobEffectInstance(MobEffects.GLOWING, 25, 0, false, false));
        }
        // No Live: golems are hostile
        if (p.tickCount % 20 == 0 && !p.isCreative()) {
            for (Mob m : l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24), x -> (x instanceof IronGolem g && !g.isPlayerCreated()) || x instanceof SnowGolem))
                if (m.getTarget() == null) m.setTarget(p);
        }
        telekinesis(p, l);
        SoulPrison.tick(p, l);
        if (p.tickCount % 10 == 0) sync(p);
    }

    // ------------------------------------------------------------------ telekinesis
    static void setTele(ServerPlayer p, boolean on) {
        if (on) TELE.add(p.getUUID());
        else { TELE.remove(p.getUUID()); release(p); }
    }

    static void toggle(ServerPlayer p) {
        if (Ultimate.active(p)) return; // in the awakened form the M1 cycle is handled by Ultimate
        UUID u = p.getUUID();
        if (!ACTIVE.contains(u) || !p.isAlive()) return;
        long now = p.level().getGameTime();
        long ready = CD.getOrDefault(u, 0L);
        if (ready > now) { say(p, "Telekinesis switch: " + ((ready - now) / 20 + 1) + " s"); return; }
        if (TELE.contains(u)) {
            TELE.remove(u);
            release(p);
            say(p, "Normal left click");
        } else {
            if (souls(p) < 1) { p.sendSystemMessage(Component.literal("Telekinesis needs 1 soul (you have none). Kill something, or use /reaper souls <n> as an operator.")); return; }
            if (!spend(p, 1)) return;
            TELE.add(u);
            say(p, "Telekinesis: hold left click to grab, flick the camera and release to throw");
        }
        CD.put(u, now + 40);
        sync(p);
    }

    static void hold(ServerPlayer p, boolean down) {
        UUID u = p.getUUID();
        if (!ACTIVE.contains(u) || !TELE.contains(u) || !p.isAlive()) return;
        if (!down) { release(p); return; }
        if (HELD.containsKey(u)) return;
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(16));
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16),
                x -> x != p && x.isAlive() && !x.isSpectator() && !(x instanceof EnderDragon) && !(x instanceof WitherBoss))) {
            var hit = t.getBoundingBox().inflate(0.7).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < bd) { bd = eye.distanceToSqr(hit.get()); best = t; }
        }
        if (best == null) { say(p, "Nothing to grab"); return; }
        Held held = new Held(best.getId(), Mth.clamp(best.getBoundingBox().getCenter().distanceTo(eye), 2.5, 12));
        held.hadGravity = !best.isNoGravity();
        best.setNoGravity(true); // it floats while you hold it
        HELD.put(u, held);
        say(p, "Holding " + best.getName().getString());
    }

    private static void telekinesis(ServerPlayer p, ServerLevel l) {
        UUID u = p.getUUID();
        Held h = HELD.get(u);
        if (h != null) {
            if (!(l.getEntity(h.id) instanceof LivingEntity t) || !t.isAlive() || t.distanceTo(p) > 48 || !TELE.contains(u)) {
                if (h.hadGravity && l.getEntity(h.id) instanceof LivingEntity gone) gone.setNoGravity(false);
                HELD.remove(u);
            } else {
                Vec3 dest = p.getEyePosition().add(p.getLookAngle().scale(h.dist)).subtract(0, t.getBbHeight() / 2, 0);
                Vec3 mv = dest.subtract(t.position()).scale(0.6);
                if (mv.length() > 3) mv = mv.normalize().scale(3);
                t.setDeltaMovement(mv);
                t.hurtMarked = true;
                t.fallDistance = 0;
                if (t instanceof Mob m) m.getNavigation().stop();
                h.hist.addLast(t.position());
                if (h.hist.size() > 6) h.hist.removeFirst();
                if (p.tickCount % 4 == 0)
                    l.sendParticles(ParticleTypes.SOUL, t.getX(), t.getY() + t.getBbHeight() / 2, t.getZ(), 2, 0.3, 0.3, 0.3, 0.02);
            }
        }
    }

    private static void release(ServerPlayer p) {
        Held h = HELD.remove(p.getUUID());
        if (h == null || !(p.serverLevel().getEntity(h.id) instanceof LivingEntity t) || !t.isAlive()) return;
        if (h.hadGravity) t.setNoGravity(false);
        Vec3 v = Vec3.ZERO;
        if (h.hist.size() >= 4) v = h.hist.peekLast().subtract(h.hist.peekFirst()).scale(1.0 / (h.hist.size() - 1));
        if (v.length() > 0.45) { // a sharp camera flick: throw
            if (v.length() > 2.5) v = v.normalize().scale(2.5);
            t.setDeltaMovement(v.scale(1.2));
            t.hurtMarked = true;
            THROWN.put(t.getId(), new Thrown(p.getUUID(), v.length()));
            p.level().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1F, 1.4F);
        } else {
            t.setDeltaMovement(t.getDeltaMovement().scale(0.3));
            t.hurtMarked = true;
        }
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || THROWN.isEmpty()) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        Iterator<Map.Entry<Integer, Thrown>> it = THROWN.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            Thrown th = en.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(th.thrower);
            Entity ent = p == null ? null : p.serverLevel().getEntity(en.getKey());
            if (!(ent instanceof LivingEntity t) || !t.isAlive() || ++th.age > 80) { it.remove(); continue; }
            if (th.age >= 2 && (t.horizontalCollision || t.verticalCollision || t.onGround())) {
                it.remove();
                float dmg = (float) Math.min(24, 4 + th.speed * 6);
                ServerLevel l = p.serverLevel();
                l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, t.getX(), t.getY() + 0.5, t.getZ(), 20, 0.4, 0.4, 0.4, 0.05);
                l.playSound(null, t.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.6F, 1.4F);
                for (LivingEntity o : l.getEntitiesOfClass(LivingEntity.class, t.getBoundingBox().inflate(2), x -> x != t && x != p && x.isAlive())) {
                    o.invulnerableTime = 0;
                    o.hurt(p.damageSources().playerAttack(p), dmg / 2);
                }
                t.invulnerableTime = 0;
                t.hurt(p.damageSources().playerAttack(p), dmg);
            }
        }
    }

    // ------------------------------------------------------------------ souls from kills
    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        LivingEntity v = e.getEntity();
        if (v.level().isClientSide) return;
        if (v instanceof ServerPlayer dead && ACTIVE.contains(dead.getUUID())) {
            TELE.remove(dead.getUUID());
            HELD.remove(dead.getUUID());
            SoulPrison.cleanup(dead);
        }
        ServerPlayer killer = e.getSource().getEntity() instanceof ServerPlayer sp && ACTIVE.contains(sp.getUUID()) ? sp : null;
        Thrown th = THROWN.get(v.getId());
        if (killer == null && th != null && ServerLifecycleHooks.getCurrentServer() != null) {
            ServerPlayer p = ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(th.thrower);
            if (p != null && ACTIVE.contains(p.getUUID())) killer = p;
        }
        if (killer == null || v == killer) return;
        boolean awake = Ultimate.active(killer);
        int gain = v instanceof Player || v.getType().is(Tags.EntityTypes.BOSSES) ? (awake ? 1000 : 10) : v instanceof Enemy ? (awake ? 100 : 5) : (awake ? 50 : 1);
        if (awake) killer.heal(4.0F); // the souls feed him
        setSouls(killer, souls(killer) + gain);
        say(killer, "+" + gain + " soul" + (gain > 1 ? "s" : ""));
        sync(killer);
    }

    // ------------------------------------------------------------------ weaknesses
    @SubscribeEvent
    public static void hurt(LivingHurtEvent e) {
        LivingEntity v = e.getEntity();
        Entity a = e.getSource().getEntity();
        if (a instanceof ServerPlayer sp && ACTIVE.contains(sp.getUUID()) && v instanceof Mob m)
            ANGRY.put(m.getUUID(), m.level().getGameTime() + 2400); // a mob you hit stays angry for two minutes
        if (!(v instanceof ServerPlayer rp) || !ACTIVE.contains(rp.getUUID()) || !(a instanceof LivingEntity la)) return;
        // Heaven: Smite hurts him as if he were undead
        if (e.getSource().getDirectEntity() == la) {
            int smite = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SMITE, la.getMainHandItem());
            if (smite > 0) e.setAmount(e.getAmount() + 2.5F * smite);
        }
        // Without Soul: soulless mobs deal double damage
        if (la instanceof IronGolem || la instanceof SnowGolem) e.setAmount(e.getAmount() * 2);
    }

    @SubscribeEvent
    public static void target(LivingChangeTargetEvent e) {
        if (!(e.getNewTarget() instanceof ServerPlayer p) || !ACTIVE.contains(p.getUUID())) return;
        LivingEntity m = e.getEntity();
        if (m instanceof IronGolem || m instanceof SnowGolem || !(m instanceof Enemy)) return;
        if (ANGRY.getOrDefault(m.getUUID(), 0L) > m.level().getGameTime()) return;
        e.setCanceled(true); // No Live: hostile mobs ignore him until he hits them
    }

    @SubscribeEvent
    public static void villagers(PlayerInteractEvent.EntityInteract e) {
        if (e.getEntity() instanceof ServerPlayer p && ACTIVE.contains(p.getUUID()) && e.getTarget() instanceof AbstractVillager) {
            e.setCanceled(true);
            say(p, "Without your soul, villagers do not react to you");
        }
    }

    // ------------------------------------------------------------------ housekeeping and commands
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone e) {
        e.getEntity().getPersistentData().putInt(SOULS, e.getOriginal().getPersistentData().getInt(SOULS));
        e.getEntity().getPersistentData().putInt(Ultimate.TAG, e.getOriginal().getPersistentData().getInt(Ultimate.TAG));
        if (e.getOriginal().getPersistentData().contains("reaper_void", 9))
            e.getEntity().getPersistentData().put("reaper_void", e.getOriginal().getPersistentData().getList("reaper_void", 10).copy());
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID u = e.getEntity().getUUID();
        if (e.getEntity() instanceof ServerPlayer lp) SoulPrison.cleanup(lp);
        ACTIVE.remove(u);
        FORCED.remove(u);
        TELE.remove(u);
        Held lh = HELD.remove(u);
        if (lh != null && lh.hadGravity && e.getEntity().level() instanceof ServerLevel sl && sl.getEntity(lh.id) instanceof LivingEntity g2) g2.setNoGravity(false);
        KNOWN.remove(u);
        CD.remove(u);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("reaper").requires(s -> s.hasPermission(2))
                .then(Commands.literal("on").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    FORCED.add(p.getUUID());
                    ACTIVE.add(p.getUUID());
                    return 1;
                }))
                .then(Commands.literal("auto").executes(c -> {
                    FORCED.remove(c.getSource().getPlayerOrException().getUUID());
                    return 1;
                }))
                .then(Commands.literal("souls").then(Commands.argument("n", IntegerArgumentType.integer(0, MAX_SOULS)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    setSouls(p, IntegerArgumentType.getInteger(c, "n"));
                    sync(p);
                    return 1;
                }))));
    }
}

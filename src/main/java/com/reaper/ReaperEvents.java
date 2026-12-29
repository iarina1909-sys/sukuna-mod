package com.reaper;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server side of the Reaper origin. */
@Mod.EventBusSubscriber(modid = "reaper")
public final class ReaperEvents {
    static final int MAX_SOULS = 5000;
    private static final UUID HP_MOD = UUID.fromString("7a1c4d52-9b0e-4c3a-8f6d-5e2b1a0c9d33");

    static final Set<UUID> ACTIVE = ConcurrentHashMap.newKeySet();
    static final Set<UUID> TK = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Integer> HELD = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> SWITCH_CD = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> CLICK_CD = new ConcurrentHashMap<>();
    private static final Map<UUID, List<int[]>> THROWN = new ConcurrentHashMap<>(); // {entity id, age, hit already}

    // ------------------------------------------------------------------ souls
    static CompoundTag tag(Player p) {
        CompoundTag root = p.getPersistentData();
        if (!root.contains("reaper")) root.put("reaper", new CompoundTag());
        return root.getCompound("reaper");
    }

    static int souls(Player p) { return tag(p).getInt("souls"); }

    private static void addSouls(ServerPlayer p, int n) {
        int now = Math.min(MAX_SOULS, souls(p) + n);
        tag(p).putInt("souls", now);
    }

    static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone e) {
        CompoundTag old = e.getOriginal().getPersistentData();
        if (old.contains("reaper")) e.getEntity().getPersistentData().put("reaper", old.getCompound("reaper").copy());
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID id = e.getEntity().getUUID();
        ACTIVE.remove(id);
        TK.remove(id);
        HELD.remove(id);
        THROWN.remove(id);
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        LivingEntity v = e.getEntity();
        if (v instanceof ServerPlayer vp) { // the reaper dropped from a fight loses the grip
            HELD.remove(vp.getUUID());
            TK.remove(vp.getUUID());
        }
        if (!(e.getSource().getEntity() instanceof ServerPlayer p) || !ACTIVE.contains(p.getUUID()) || v == p || v instanceof ArmorStand) return;
        boolean boss = v instanceof Player || v.getType().is(Tags.EntityTypes.BOSSES)
                || v instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon || v instanceof net.minecraft.world.entity.boss.wither.WitherBoss;
        int gain = boss ? 10 : v instanceof Enemy ? 5 : 1;
        addSouls(p, gain);
        ((ServerLevel) p.level()).sendParticles(ParticleTypes.SOUL, v.getX(), v.getY() + v.getBbHeight() / 2, v.getZ(), 8, 0.3, 0.4, 0.3, 0.05);
        say(p, "+" + gain + " soul" + (gain > 1 ? "s" : ""));
    }

    // ------------------------------------------------------------------ tick
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        UUID id = p.getUUID();
        if (p.tickCount % 40 == 0) {
            boolean has = p.getTags().contains("reaper_heartbeat");
            p.removeTag("reaper_heartbeat");
            if (has) ACTIVE.add(id);
            else if (ACTIVE.remove(id)) { TK.remove(id); HELD.remove(id); }
            AttributeInstance hp = p.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) {
                if (has && hp.getModifier(HP_MOD) == null) // Without Your Soul: 7 hearts
                    hp.addTransientModifier(new AttributeModifier(HP_MOD, "reaper_no_soul", -6.0, AttributeModifier.Operation.ADDITION));
                else if (!has && hp.getModifier(HP_MOD) != null) hp.removeModifier(HP_MOD);
                if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
            }
        }
        if (!ACTIVE.contains(id)) {
            if (p.tickCount % 10 == 0 && TK.contains(id)) TK.remove(id);
            return;
        }
        // Night Moon
        if (p.tickCount % 20 == 0 && p.level().dimension() == Level.OVERWORLD && p.level().isNight()) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 60, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, false, false));
        }
        // No Live: hostile mobs that were not hit lose their interest
        if (p.tickCount % 20 == 0)
            for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m.getTarget() == p && neutral(m, p)))
                m.setTarget(null);
        if (CLICK_CD.containsKey(id)) { int c = CLICK_CD.get(id) - 1; if (c <= 0) CLICK_CD.remove(id); else CLICK_CD.put(id, c); }
        telekinesis(p);
        if (p.tickCount % 10 == 0) sync(p);
    }

    static boolean neutral(Mob m, ServerPlayer p) {
        return m instanceof Enemy && !(m instanceof AbstractGolem) && !m.getPersistentData().getBoolean("reaper_angry_" + p.getUUID());
    }

    private static void sync(ServerPlayer p) {
        if (p.connection == null) return;
        boolean active = ACTIVE.contains(p.getUUID());
        ReaperMod.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new ReaperMod.State(active, souls(p), TK.contains(p.getUUID()), HELD.containsKey(p.getUUID())));
    }

    // ------------------------------------------------------------------ No Live
    @SubscribeEvent
    public static void target(LivingChangeTargetEvent e) {
        if (e.getEntity() instanceof Mob m && e.getNewTarget() instanceof ServerPlayer p && ACTIVE.contains(p.getUUID()) && neutral(m, p))
            e.setCanceled(true);
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || !(e.getEntity() instanceof AbstractGolem g)) return;
        g.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(g, Player.class, 10, true, false,
                t -> t instanceof ServerPlayer sp && ACTIVE.contains(sp.getUUID())));
    }

    // ------------------------------------------------------------------ damage rules
    @SubscribeEvent
    public static void hurt(LivingHurtEvent e) {
        Entity att = e.getSource().getEntity();
        if (att instanceof ServerPlayer p && ACTIVE.contains(p.getUUID()) && e.getEntity() instanceof Mob m)
            m.getPersistentData().putBoolean("reaper_angry_" + p.getUUID(), true); // provoked, it may fight back now
        if (e.getEntity() instanceof ServerPlayer r && ACTIVE.contains(r.getUUID()) && att instanceof LivingEntity le) {
            float a = e.getAmount();
            int smite = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SMITE, le.getMainHandItem()); // Heaven
            if (smite > 0) a += 2.5F * smite;
            if (le instanceof AbstractGolem) a *= 2.0F; // Without Soul
            e.setAmount(a);
        }
    }

    // ------------------------------------------------------------------ Without Your Soul: no villagers
    @SubscribeEvent
    public static void villager(PlayerInteractEvent.EntityInteract e) { noVillagers(e); }

    @SubscribeEvent
    public static void villagerSpecific(PlayerInteractEvent.EntityInteractSpecific e) { noVillagers(e); }

    private static void noVillagers(PlayerInteractEvent.EntityInteract e) {
        if (e.getTarget() instanceof AbstractVillager && e.getEntity() instanceof ServerPlayer p && ACTIVE.contains(p.getUUID())) {
            e.setCanceled(true);
            say(p, "You have no soul: villagers ignore you");
        }
    }

    private static void noVillagers(PlayerInteractEvent.EntityInteractSpecific e) {
        if (e.getTarget() instanceof AbstractVillager && e.getEntity() instanceof ServerPlayer p && ACTIVE.contains(p.getUUID())) e.setCanceled(true);
    }

    // ------------------------------------------------------------------ Telekinesis
    static void action(ServerPlayer p, int id) {
        UUID u = p.getUUID();
        if (!ACTIVE.contains(u) || p.isSpectator()) return;
        if (id == 0) {
            long now = p.level().getGameTime();
            long ready = SWITCH_CD.getOrDefault(u, 0L);
            if (ready > now) { say(p, "Telekinesis cooldown: " + ((ready - now) / 20 + 1) + " s"); return; }
            if (TK.contains(u)) {
                TK.remove(u);
                HELD.remove(u);
                say(p, "Telekinesis off");
            } else {
                if (souls(p) < 1) { say(p, "Not enough souls"); return; }
                tag(p).putInt("souls", souls(p) - 1);
                TK.add(u);
                say(p, "Telekinesis on: M1 grabs, M1 again throws");
            }
            SWITCH_CD.put(u, now + 40);
            sync(p);
            return;
        }
        if (!TK.contains(u) || CLICK_CD.containsKey(u)) return;
        CLICK_CD.put(u, 6);
        Integer h = HELD.get(u);
        if (h != null && p.level().getEntity(h) instanceof LivingEntity held && held.isAlive()) { // throw
            HELD.remove(u);
            Vec3 look = p.getLookAngle();
            held.setDeltaMovement(look.x * 2.0, look.y * 2.0 + 0.2, look.z * 2.0);
            held.hurtMarked = true;
            THROWN.computeIfAbsent(u, k -> new ArrayList<>()).add(new int[]{held.getId(), 0, 0});
            p.level().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1F, 0.7F);
            return;
        }
        HELD.remove(u);
        LivingEntity t = target(p, 20);
        if (t == null) { say(p, "Nothing to grab"); return; }
        HELD.put(u, t.getId());
        say(p, "Grabbed");
    }

    private static LivingEntity target(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(range));
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), e -> e != p && e.isAlive()
                && !(e instanceof ArmorStand) && !(e instanceof Player o && (o.isSpectator() || !p.server.isPvpAllowed())))) {
            var hit = e.getBoundingBox().inflate(0.35).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < bd) { bd = eye.distanceToSqr(hit.get()); best = e; }
        }
        return best;
    }

    private static void telekinesis(ServerPlayer p) {
        UUID u = p.getUUID();
        Integer h = HELD.get(u);
        if (h != null) {
            if (!TK.contains(u) || !(p.level().getEntity(h) instanceof LivingEntity t) || !t.isAlive() || t.distanceTo(p) > 40) {
                HELD.remove(u);
            } else {
                Vec3 dest = p.getEyePosition().add(p.getLookAngle().scale(4.0)).subtract(0, t.getBbHeight() / 2, 0);
                t.setDeltaMovement(dest.subtract(t.position()).scale(0.35));
                t.hurtMarked = true;
                t.fallDistance = 0;
                if (p.tickCount % 4 == 0)
                    ((ServerLevel) p.level()).sendParticles(ParticleTypes.SOUL, t.getX(), t.getY() + t.getBbHeight() / 2, t.getZ(), 2, 0.25, 0.3, 0.25, 0.01);
            }
        }
        List<int[]> list = THROWN.get(u);
        if (list == null) return;
        for (Iterator<int[]> it = list.iterator(); it.hasNext(); ) {
            int[] th = it.next();
            th[1]++;
            if (!(p.level().getEntity(th[0]) instanceof LivingEntity t) || !t.isAlive() || th[1] > 80) { it.remove(); continue; }
            if (th[1] > 2 && (t.onGround() || t.horizontalCollision)) { // impact
                t.hurt(p.damageSources().playerAttack(p), 8.0F);
                ((ServerLevel) p.level()).sendParticles(ParticleTypes.SOUL_FIRE_FLAME, t.getX(), t.getY() + 0.5, t.getZ(), 12, 0.3, 0.3, 0.3, 0.05);
                it.remove();
                continue;
            }
            if (th[2] == 0) // slam into another creature on the way
                for (LivingEntity o : p.level().getEntitiesOfClass(LivingEntity.class, t.getBoundingBox().inflate(0.6), o -> o != t && o != p && o.isAlive() && !(o instanceof ArmorStand))) {
                    o.hurt(p.damageSources().playerAttack(p), 5.0F);
                    th[2] = 1;
                    break;
                }
        }
        if (list.isEmpty()) THROWN.remove(u);
    }
}

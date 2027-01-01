package com.mahoraga;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/**
 * Mahoraga, the Divine General. Passive: Adaptation. Every kind of damage is adapted to: the first hit hurts 25 percent more,
 * the second 40 percent less, the third 75 percent less and from the fourth hit on you are immune. The wheel above your head turns with every step.
 */
@Mod.EventBusSubscriber(modid = "mahoraga")
public final class MahoragaEvents {
    static final String ADAPT = "mahoraga_adapt";
    static final Set<UUID> ACTIVE = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, String> LAST = new ConcurrentHashMap<>();
    private static final Map<UUID, String> LAST_NAME = new ConcurrentHashMap<>();
    private static final Map<UUID, long[]> CD = new ConcurrentHashMap<>();
    private static final List<BooleanSupplier> TASKS = new ArrayList<>();

    // ------------------------------------------------------------------ adaptation
    private static CompoundTag adapt(ServerPlayer p) { return p.getPersistentData().getCompound(ADAPT); }

    private static void saveAdapt(ServerPlayer p, CompoundTag t) { p.getPersistentData().put(ADAPT, t); }

    static int turns(ServerPlayer p) {
        CompoundTag t = adapt(p);
        int n = 0;
        for (String k : t.getAllKeys()) n += Math.min(3, t.getInt(k));
        return n;
    }

    private static int kinds(ServerPlayer p) { return adapt(p).getAllKeys().size(); }

    private static String key(DamageSource s) {
        String k = s.type().msgId();
        if (s.getDirectEntity() != null) k += ":" + BuiltInRegistries.ENTITY_TYPE.getKey(s.getDirectEntity().getType());
        return k;
    }

    private static String label(DamageSource s) {
        if (s.getDirectEntity() != null) return s.getDirectEntity().getName().getString() + " (" + s.type().msgId() + ")";
        return s.type().msgId();
    }

    private static boolean bypass(DamageSource s) { return s.is(DamageTypeTags.BYPASSES_INVULNERABILITY); }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attack(LivingAttackEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !ACTIVE.contains(p.getUUID()) || bypass(e.getSource())) return;
        if (adapt(p).getInt(key(e.getSource())) >= 3) { // the wheel has turned completely: this damage no longer works
            e.setCanceled(true);
            p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 4, 0.3, 0.5, 0.3, 0.02);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hurt(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !ACTIVE.contains(p.getUUID()) || bypass(e.getSource())) return;
        String k = key(e.getSource());
        CompoundTag t = adapt(p);
        int n = t.getInt(k);
        if (n == 0 && t.getAllKeys().size() >= 80) return;
        LAST.put(p.getUUID(), k);
        LAST_NAME.put(p.getUUID(), label(e.getSource()));
        e.setAmount(e.getAmount() * (n == 0 ? 1.25F : n == 1 ? 0.6F : 0.25F)); // first hit hurts more, then less and less
        t.putInt(k, n + 1);
        saveAdapt(p, t);
        turn(p, n + 1, label(e.getSource()));
    }

    private static void turn(ServerPlayer p, int step, String what) {
        ServerLevel l = p.serverLevel();
        l.playSound(null, p.blockPosition(), step >= 3 ? SoundEvents.BELL_BLOCK : SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, step >= 3 ? 2.0F : 1.0F, 0.6F + step * 0.2F);
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            l.sendParticles(ParticleTypes.END_ROD, p.getX() + Math.cos(a) * 0.9, p.getY() + 2.4, p.getZ() + Math.sin(a) * 0.9, 1, 0, 0.05, 0, 0.02);
        }
        if (step >= 3) {
            p.heal(20.0F); // the Reverse Cursed Technique: a completed adaptation heals
            say(p, "The wheel turns: adapted to " + what + " (immune, +10 hearts)");
        } else say(p, "Adapting to " + what + ": " + step + "/3");
        broadcast(p);
        sync(p);
    }

    // ------------------------------------------------------------------ sync
    static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    static void broadcast(ServerPlayer p) {
        MahoragaMod.CHANNEL.send(PacketDistributor.ALL.noArg(), new MahoragaMod.Wheel(p.getUUID(), ACTIVE.contains(p.getUUID()) ? turns(p) + 1 : 0));
    }

    static void sync(ServerPlayer p) {
        long now = p.level().getGameTime();
        long[] c = CD.computeIfAbsent(p.getUUID(), u -> new long[4]);
        MahoragaMod.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new MahoragaMod.State(ACTIVE.contains(p.getUUID()),
                (int) Math.max(0, c[0] - now), (int) Math.max(0, c[1] - now), (int) Math.max(0, c[2] - now), kinds(p), turns(p)));
    }

    // ------------------------------------------------------------------ tick
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        UUID u = p.getUUID();
        if (p.tickCount % 40 == 0) { // the origin power adds this tag
            boolean has = p.getTags().contains("mahoraga_heartbeat");
            p.removeTag("mahoraga_heartbeat");
            boolean was = ACTIVE.contains(u);
            if (has) ACTIVE.add(u); else ACTIVE.remove(u);
            if (has != was) { broadcast(p); sync(p); }
        }
        if (!ACTIVE.contains(u) || !p.isAlive() || p.isSpectator()) return;
        if (p.tickCount % 10 == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 1, false, false));      // Strength II
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 0, false, false)); // Resistance I
        }
        if (p.tickCount % 40 == 5) { // the wheel is reported to everybody now and then (new players, respawns)
            giveSword(p);
            broadcast(p);
            sync(p);
        }
    }

    private static void giveSword(ServerPlayer p) {
        if (p.getInventory().contains(new ItemStack(MahoragaItems.SWORD.get()))) return;
        ItemStack s = new ItemStack(MahoragaItems.SWORD.get());
        s.getOrCreateTag().putBoolean("Unbreakable", true);
        if (!p.getInventory().add(s)) p.drop(s, false);
    }

    @SubscribeEvent
    public static void drops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !ACTIVE.contains(p.getUUID())) return;
        e.getDrops().removeIf(d -> d.getItem().is(MahoragaItems.SWORD.get()));
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone e) {
        if (e.getOriginal().getPersistentData().contains(ADAPT)) e.getEntity().getPersistentData().put(ADAPT, e.getOriginal().getPersistentData().getCompound(ADAPT).copy()); // the wheel remembers after death
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || !(e.getEntity() instanceof ServerPlayer p)) return;
        ServerLevel l = p.serverLevel();
        if (l.getServer() == null) return;
        for (UUID u : ACTIVE) { ServerPlayer o = l.getServer().getPlayerList().getPlayer(u); if (o != null) broadcast(o); }
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        for (BooleanSupplier t : new ArrayList<>(TASKS)) {
            boolean done;
            try { done = t.getAsBoolean(); } catch (RuntimeException ex) { done = true; }
            if (done) TASKS.remove(t);
        }
    }

    // ------------------------------------------------------------------ skills
    private static boolean valid(ServerPlayer p, LivingEntity x) {
        return x != p && x.isAlive() && !(x instanceof ArmorStand) && !(x instanceof ServerPlayer sp && (sp.isSpectator() || sp.isCreative()));
    }

    private static boolean ready(ServerPlayer p, int idx) {
        long now = p.level().getGameTime();
        long[] c = CD.computeIfAbsent(p.getUUID(), u -> new long[4]);
        if (c[idx] > now) { say(p, "Cooldown: " + ((c[idx] - now) / 20 + 1) + " s"); return false; }
        return true;
    }

    private static void cd(ServerPlayer p, int idx, int ticks) { CD.computeIfAbsent(p.getUUID(), u -> new long[4])[idx] = p.level().getGameTime() + ticks; }

    static void key(ServerPlayer p, int kind) {
        if (!ACTIVE.contains(p.getUUID()) || !p.isAlive() || p.isSpectator()) return;
        switch (kind) {
            case 0 -> slash(p);
            case 1 -> rush(p);
            case 2 -> wheel(p);
            case 3 -> list(p);
            default -> { }
        }
        sync(p);
    }

    /** Primary: Sword of Extermination. A wide slash (12 hearts) that strips good effects, extra damage to the undead. */
    private static void slash(ServerPlayer p) {
        if (!ready(p, 0)) return;
        cd(p, 0, 160);
        p.swing(InteractionHand.MAIN_HAND, true);
        ServerLevel l = p.serverLevel();
        Vec3 look = p.getLookAngle(), eye = p.getEyePosition();
        for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(5.5), x -> valid(p, x))) {
            Vec3 to = t.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > 5.5 || to.normalize().dot(look) < 0.35) continue;
            List<MobEffect> good = new ArrayList<>();
            for (MobEffectInstance m : t.getActiveEffects()) if (m.getEffect().getCategory() == MobEffectCategory.BENEFICIAL) good.add(m.getEffect());
            for (MobEffect m : good) t.removeEffect(m);
            t.invulnerableTime = 0;
            t.hurt(p.damageSources().playerAttack(p), t.getMobType() == MobType.UNDEAD ? 36.0F : 24.0F);
            t.setDeltaMovement(look.x * 0.6, 0.25, look.z * 0.6);
            t.hurtMarked = true;
        }
        for (int i = -4; i <= 4; i++) {
            Vec3 at = eye.add(look.yRot((float) Math.toRadians(i * 13)).scale(3.2)).add(0, -0.6, 0);
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            l.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 3, 0.15, 0.15, 0.15, 0.02);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.5F, 0.5F);
        say(p, "Sword of Extermination");
    }

    /** Shift + Primary: Divine Rush. A fast charge that hurts everything on the way (5 hearts). */
    private static void rush(ServerPlayer p) {
        if (!ready(p, 1)) return;
        cd(p, 1, 200);
        ServerLevel l = p.serverLevel();
        Vec3 look = p.getLookAngle();
        Vec3 dir = new Vec3(look.x, Math.max(-0.2, Math.min(0.3, look.y)), look.z).normalize();
        Set<UUID> done = new HashSet<>();
        int[] age = {0};
        l.playSound(null, p.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.5F, 1.2F);
        TASKS.add(() -> {
            if (age[0]++ >= 8 || !p.isAlive() || p.level() != l) return true;
            p.setDeltaMovement(dir.scale(1.6));
            p.hurtMarked = true;
            p.fallDistance = 0;
            l.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.5, p.getZ(), 6, 0.3, 0.3, 0.3, 0.05);
            for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(1.6), x -> valid(p, x)))
                if (done.add(t.getUUID())) {
                    t.invulnerableTime = 0;
                    t.hurt(p.damageSources().playerAttack(p), 10.0F);
                    t.setDeltaMovement(dir.x * 1.0, 0.4, dir.z * 1.0);
                    t.hurtMarked = true;
                }
            return false;
        });
        say(p, "Divine Rush");
    }

    /** Secondary: Wheel Turn. Completes the adaptation to the last damage you took and heals 8 hearts. */
    private static void wheel(ServerPlayer p) {
        String k = LAST.get(p.getUUID());
        if (k == null) { say(p, "You have not been hurt yet: nothing to adapt to"); return; }
        if (!ready(p, 2)) return;
        cd(p, 2, 1200);
        CompoundTag t = adapt(p);
        t.putInt(k, Math.max(3, t.getInt(k)));
        saveAdapt(p, t);
        p.heal(16.0F);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 3, false, false));
        turn(p, 3, LAST_NAME.getOrDefault(p.getUUID(), k));
    }

    /** Shift + Secondary: shows what the wheel has adapted to. Free. */
    private static void list(ServerPlayer p) {
        CompoundTag t = adapt(p);
        if (t.getAllKeys().isEmpty()) { p.sendSystemMessage(Component.literal("The wheel has not adapted to anything yet.")); return; }
        p.sendSystemMessage(Component.literal("--- The wheel of Mahoraga ---"));
        for (String k : t.getAllKeys()) p.sendSystemMessage(Component.literal(k + ": " + (t.getInt(k) >= 3 ? "IMMUNE" : t.getInt(k) + "/3")));
    }
}

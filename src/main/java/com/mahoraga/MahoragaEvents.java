package com.mahoraga;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/**
 * Mahoraga, the Divine General. Core: Adaptation. Every kind of damage (and every harmful effect) is adapted to while it hurts you:
 * the more of it you take, the less it does, until it does nothing at all. The wheel clicks at every quarter.
 */
@Mod.EventBusSubscriber(modid = "mahoraga")
public final class MahoragaEvents {
    static final String ADAPT = "mahoraga_adapt", AWAKE = "mahoraga_awake";
    private static final java.util.UUID HP_MOD = java.util.UUID.fromString("7c1f0a52-3d7e-4b1a-9a55-2e1d2c3b4a77");
    static final java.util.Set<UUID> ACTIVE = ConcurrentHashMap.newKeySet();
    static final Map<UUID, Data> DATA = new ConcurrentHashMap<>();
    static final List<BooleanSupplier> TASKS = new ArrayList<>();
    static boolean inSkill, reflecting;

    static final class Data {
        int form, mode;
        final long[] cd = new long[32];
        long guardUntil, counterUntil, reviveUntil, boostUntil;
        String last, lastLabel;
        final LinkedHashMap<String, String> recent = new LinkedHashMap<>();
    }

    static Data data(ServerPlayer p) {
        return DATA.computeIfAbsent(p.getUUID(), u -> {
            Data d = new Data();
            d.form = p.getPersistentData().getInt(AWAKE);
            return d;
        });
    }

    static int modes(int form) { return form == 0 ? 3 : 2; }

    static int cdIndex(Data d, int kind) { return (d.form == 0 ? 0 : d.form == 1 ? 12 : 20) + d.mode * 4 + kind; }

    static boolean ready(ServerPlayer p, Data d, int idx) {
        long now = p.level().getGameTime();
        if (d.cd[idx] > now) { say(p, "Cooldown: " + ((d.cd[idx] - now) / 20 + 1) + " s"); return false; }
        return true;
    }

    static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    static void later(int ticks, Runnable r) {
        int[] left = {ticks};
        TASKS.add(() -> { if (--left[0] > 0) return false; r.run(); return true; });
    }

    // ------------------------------------------------------------------ adaptation
    static CompoundTag adapt(ServerPlayer p) { return p.getPersistentData().getCompound(ADAPT); }

    private static void saveAdapt(ServerPlayer p, CompoundTag t) { p.getPersistentData().put(ADAPT, t); }

    /** How much of a damage kind has to be taken before it stops working. Awakened forms adapt much faster. */
    static float need(ServerPlayer p, String key) {
        float base = key.startsWith("effect:") ? 6.0F : 30.0F;
        int f = data(p).form;
        return base / (f == 2 ? 8.0F : f == 1 ? 3.0F : 1.0F);
    }

    static int stage(ServerPlayer p, String key, float prog) { return Math.min(4, (int) (prog / need(p, key) * 4.0F)); }

    static int turns(ServerPlayer p) {
        CompoundTag t = adapt(p);
        int n = 0;
        for (String k : t.getAllKeys()) n += stage(p, k, t.getFloat(k));
        return n;
    }

    static int fullKinds(ServerPlayer p) {
        CompoundTag t = adapt(p);
        int n = 0;
        for (String k : t.getAllKeys()) if (t.getFloat(k) >= need(p, k)) n++;
        return n;
    }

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

    static void addProgress(ServerPlayer p, Data d, String k, String label, float amount) {
        CompoundTag t = adapt(p);
        float need = need(p, k), old = t.getFloat(k);
        if (old <= 0 && t.getAllKeys().size() >= 120) return;
        float nw = Math.min(need, old + amount);
        t.putFloat(k, nw);
        saveAdapt(p, t);
        d.recent.remove(k);
        d.recent.put(k, label);
        while (d.recent.size() > 4) d.recent.remove(d.recent.keySet().iterator().next());
        int so = Math.min(4, (int) (old / need * 4.0F)), sn = Math.min(4, (int) (nw / need * 4.0F));
        if (sn > so) click(p, sn, label);
    }

    /** Sets the adaptation of a kind to complete (used by the skills). */
    static void complete(ServerPlayer p, Data d, String k, String label) {
        float need = need(p, k);
        if (adapt(p).getFloat(k) < need) addProgress(p, d, k, label, need);
    }

    private static void click(ServerPlayer p, int step, String what) {
        ServerLevel l = p.serverLevel();
        l.playSound(null, p.blockPosition(), step >= 4 ? SoundEvents.BELL_BLOCK : SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, step >= 4 ? 2.0F : 1.0F, 0.5F + step * 0.2F);
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            l.sendParticles(ParticleTypes.END_ROD, p.getX() + Math.cos(a) * 0.9, p.getY() + 2.4, p.getZ() + Math.sin(a) * 0.9, 1, 0, 0.05, 0, 0.02);
        }
        if (step >= 4) {
            p.heal(20.0F); // the Reverse Cursed Technique: a completed adaptation heals
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI / 20;
                l.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.85F, 0.3F), 1.6F), p.getX() + Math.cos(a) * 1.3, p.getY() + 1.0, p.getZ() + Math.sin(a) * 1.3, 1, 0, 0.3, 0, 0);
            }
            say(p, "THE WHEEL TURNS: adapted to " + what + " (immune, +10 hearts)");
        } else say(p, "Adapting to " + what + ": " + step * 25 + "%");
        broadcast(p);
        sync(p);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attack(LivingAttackEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !ACTIVE.contains(p.getUUID()) || bypass(e.getSource())) return;
        Data d = data(p);
        String k = key(e.getSource());
        if (d.guardUntil > p.level().getGameTime() || adapt(p).getFloat(k) >= need(p, k)) { // guarded, or the wheel has completed this kind
            e.setCanceled(true);
            p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 4, 0.3, 0.5, 0.3, 0.02);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hurt(LivingHurtEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer a && ACTIVE.contains(a.getUUID())) offense(a, e);
        if (!(e.getEntity() instanceof ServerPlayer p) || !ACTIVE.contains(p.getUUID()) || bypass(e.getSource())) return;
        Data d = data(p);
        String k = key(e.getSource());
        float raw = e.getAmount(), prog = adapt(p).getFloat(k);
        if (d.counterUntil > p.level().getGameTime() && !reflecting && e.getSource().getEntity() instanceof LivingEntity at && at != p) { // Mirror: the hit goes back
            reflecting = true;
            at.invulnerableTime = 0;
            at.hurt(p.damageSources().playerAttack(p), raw);
            reflecting = false;
        }
        e.setAmount(raw * (1.0F - Math.min(1.0F, prog / need(p, k))));
        d.last = k;
        d.lastLabel = label(e.getSource());
        addProgress(p, d, k, label(e.getSource()), raw);
    }

    /** Damage dealt by Mahoraga: the sword grows with every completed adaptation, and what he has adapted to takes extra damage. */
    private static void offense(ServerPlayer a, LivingHurtEvent e) {
        if (reflecting) return;
        Data d = data(a);
        float m = 1.0F;
        if (!inSkill && e.getSource().getDirectEntity() == a && a.getMainHandItem().is(MahoragaItems.SWORD.get()))
            m += Math.min(1.0F, 0.05F * fullKinds(a)) + (d.form == 1 ? 0.3F : d.form == 2 ? 0.6F : 0.0F) + (d.boostUntil > a.level().getGameTime() ? 1.0F : 0.0F);
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getEntity().getType()).toString();
        CompoundTag t = adapt(a);
        for (String k : t.getAllKeys())
            if (k.endsWith(":" + type) && t.getFloat(k) >= need(a, k)) { m += d.form == 2 ? 1.0F : d.form == 1 ? 0.75F : 0.5F; break; } // he knows this enemy
        e.setAmount(e.getAmount() * m);
    }

    @SubscribeEvent
    public static void effect(MobEffectEvent.Applicable e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !ACTIVE.contains(p.getUUID()) || e.getEffectInstance().getEffect().getCategory() != MobEffectCategory.HARMFUL) return;
        String k = "effect:" + BuiltInRegistries.MOB_EFFECT.getKey(e.getEffectInstance().getEffect());
        if (adapt(p).getFloat(k) >= need(p, k)) e.setResult(Event.Result.DENY);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void death(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !ACTIVE.contains(p.getUUID())) return;
        Data d = data(p);
        if (d.reviveUntil > p.level().getGameTime() && !bypass(e.getSource())) { // Wheel Resurrection
            e.setCanceled(true);
            d.reviveUntil = 0;
            p.setHealth(p.getMaxHealth());
            p.removeAllEffects();
            p.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 80, 0.5, 1.0, 0.5, 0.5);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 2.0F, 0.8F);
            say(p, "The wheel resurrects you");
        }
    }

    // ------------------------------------------------------------------ sync
    static void broadcast(ServerPlayer p) {
        MahoragaMod.CHANNEL.send(PacketDistributor.ALL.noArg(), new MahoragaMod.Wheel(p.getUUID(), ACTIVE.contains(p.getUUID()) ? turns(p) + 1 : 0, data(p).form));
    }

    static void sync(ServerPlayer p) {
        long now = p.level().getGameTime();
        Data d = data(p);
        int b = cdIndex(d, 0);
        List<String> names = new ArrayList<>();
        List<Integer> pcts = new ArrayList<>();
        CompoundTag t = adapt(p);
        for (Map.Entry<String, String> en : d.recent.entrySet()) {
            names.add(en.getValue());
            pcts.add(Math.min(100, (int) (t.getFloat(en.getKey()) / need(p, en.getKey()) * 100.0F)));
        }
        MahoragaMod.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new MahoragaMod.State(ACTIVE.contains(p.getUUID()), d.form, d.mode,
                (int) Math.max(0, d.cd[b] - now), (int) Math.max(0, d.cd[b + 1] - now), (int) Math.max(0, d.cd[b + 2] - now), (int) Math.max(0, d.cd[b + 3] - now),
                fullKinds(p), names, pcts));
    }

    // ------------------------------------------------------------------ awakening
    static boolean awaken(ServerPlayer p, int form) {
        if (!ACTIVE.contains(p.getUUID())) { say(p, "Only Mahoraga can awaken"); return false; }
        Data d = data(p);
        if (d.form == form) { say(p, "You are already awakened in this form"); return false; }
        d.form = form;
        d.mode = 0;
        p.getPersistentData().putInt(AWAKE, form);
        applyHealth(p, d);
        p.setHealth(p.getMaxHealth());
        ServerLevel l = p.serverLevel();
        for (int i = 0; i < 3; i++) {
            net.minecraft.world.entity.LightningBolt bolt = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(l);
            if (bolt == null) continue;
            bolt.moveTo(p.getX() + (i - 1) * 3, p.getY(), p.getZ() + (i == 1 ? 3 : -2));
            bolt.setVisualOnly(true);
            l.addFreshEntity(bolt);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.5F, 0.6F);
        l.playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 3.0F, 0.5F);
        for (int i = 0; i < 80; i++) {
            double a = i * Math.PI / 40;
            for (int r = 1; r <= 6; r++) l.sendParticles(ParticleTypes.END_ROD, p.getX() + Math.cos(a) * r * 2, p.getY() + 0.2, p.getZ() + Math.sin(a) * r * 2, 1, 0, 0.05, 0, 0.15);
        }
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 60, 20));
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.literal(form == 2 ? "ULTIMATE GENERAL" : "ADAPTED MAHORAGA")
                .withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD)));
        say(p, form == 2 ? "AWAKENING: Ultimate General" : "AWAKENING: Adapted Mahoraga");
        broadcast(p);
        sync(p);
        return true;
    }

    private static double targetHp(Data d) { return d.form == 2 ? 80.0 : d.form == 1 ? 60.0 : 40.0; }

    private static void applyHealth(ServerPlayer p, Data d) {
        AttributeInstance a = p.getAttribute(Attributes.MAX_HEALTH);
        if (a == null) return;
        a.removeModifier(HP_MOD);
        double need = targetHp(d) - a.getValue();
        if (Math.abs(need) > 0.01) a.addTransientModifier(new AttributeModifier(HP_MOD, "mahoraga_awake", need, AttributeModifier.Operation.ADDITION));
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
            if (has != was) {
                AttributeInstance a = p.getAttribute(Attributes.MAX_HEALTH);
                if (!has && a != null) a.removeModifier(HP_MOD);
                broadcast(p);
                sync(p);
            }
        }
        if (!ACTIVE.contains(u) || !p.isAlive() || p.isSpectator()) return;
        Data d = data(p);
        long now = p.level().getGameTime();
        ServerLevel l = p.serverLevel();
        int t = p.tickCount;
        if (t % 10 == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, d.form == 2 ? 3 : d.form == 1 ? 2 : 1, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, d.form == 2 ? 2 : d.form == 1 ? 1 : 0, false, false));
        }
        if (t % 20 == 3) { // adapting to harmful effects, one second of exposure at a time
            List<MobEffect> bad = new ArrayList<>();
            for (MobEffectInstance m : p.getActiveEffects()) if (m.getEffect().getCategory() == MobEffectCategory.HARMFUL) bad.add(m.getEffect());
            for (MobEffect m : bad) {
                String id = BuiltInRegistries.MOB_EFFECT.getKey(m).toString();
                addProgress(p, d, "effect:" + id, "effect " + id, 1.0F);
                if (adapt(p).getFloat("effect:" + id) >= need(p, "effect:" + id)) p.removeEffect(m);
            }
        }
        if (t % 20 == 0) {
            if (Math.abs(p.getMaxHealth() - targetHp(d)) > 0.01F) applyHealth(p, d);
            sync(p);
        }
        if (t % 40 == 5) { giveSword(p); broadcast(p); }
        if (d.form > 0 && t % 3 == 0) {
            l.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 0.1, p.getZ(), 2, 0.5, 0.05, 0.5, 0.02);
            if (d.form == 2) l.sendParticles(ParticleTypes.FLAME, p.getX(), p.getY() + 1.0, p.getZ(), 2, 0.5, 0.8, 0.5, 0.01);
        }
        if (d.guardUntil > now && t % 2 == 0) {
            for (int i = 0; i < 10; i++) {
                double th = l.random.nextDouble() * Math.PI * 2, ph = Math.acos(2 * l.random.nextDouble() - 1);
                l.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.85F, 0.3F), 1.4F), p.getX() + 1.3 * Math.sin(ph) * Math.cos(th), p.getY() + 1.0 + 1.3 * Math.cos(ph), p.getZ() + 1.3 * Math.sin(ph) * Math.sin(th), 1, 0, 0, 0, 0);
            }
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
    public static void clone(PlayerEvent.Clone e) { // the wheel and the awakening survive death
        CompoundTag o = e.getOriginal().getPersistentData(), n = e.getEntity().getPersistentData();
        if (o.contains(ADAPT)) n.put(ADAPT, o.getCompound(ADAPT).copy());
        if (o.contains(AWAKE)) n.putInt(AWAKE, o.getInt(AWAKE));
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || !(e.getEntity() instanceof ServerPlayer p)) return;
        DATA.remove(p.getUUID());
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

    // ------------------------------------------------------------------ keys
    static void key(ServerPlayer p, int kind) {
        if (!ACTIVE.contains(p.getUUID()) || !p.isAlive() || p.isSpectator()) return;
        Data d = data(p);
        if (kind == 5) { // switch mode
            d.mode = (d.mode + 1) % modes(d.form);
            String mn = MahoragaSkills.MODES[d.form][d.mode];
            say(p, "Mode: " + mn);
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(4, 22, 8));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.literal(mn).withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD)));
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.5F, 1.0F + d.mode * 0.2F);
            sync(p);
            return;
        }
        if (kind < 0 || kind > 3) return;
        MahoragaSkills.cast(p, d, kind);
        sync(p);
    }
}

package com.reaper;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The ultimate (awakened) form, entered with the Soul of the Reaper. It changes the skills:
 * two modes (Creator / Destructive-Death) switched with the Save toolbar key, a new M1 cycle, wings,
 * 30 hearts, Strength II, Resistance III, +10 souls per second and the Sword of the Seven Worlds.
 */
@Mod.EventBusSubscriber(modid = "reaper")
public final class Ultimate {
    static final int DURATION = 30 * 60 * 20; // my choice: the awakening lasts 30 minutes
    static final ResourceKey<Level> DOMAIN = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("reaper", "domain"));
    private static final UUID HP_MOD = UUID.fromString("5a1f0c7e-9b0e-4d0a-8a55-6f1d2c3b4a10");
    static final Map<UUID, Data> DATA = new ConcurrentHashMap<>();

    record Snap(ResourceKey<Level> dim, double x, double y, double z, float yRot, float xRot, float hp) { }

    static final class Data {
        long end, dragonEnd, jawUntil;
        int mode, m1, lastFlags = -1;
        boolean dragon, dmgOn = true;
        final long[] cd = new long[16];
        final ArrayDeque<Snap> hist = new ArrayDeque<>();
        UltSkills.Domain domain;
    }

    static Data data(ServerPlayer p) { return DATA.get(p.getUUID()); }

    static boolean active(ServerPlayer p) {
        Data d = DATA.get(p.getUUID());
        return d != null && d.end > p.level().getGameTime();
    }

    /** Below 10 hearts every attack of the Reaper moves in slow motion. */
    static boolean slow(ServerPlayer p) { return active(p) && p.getHealth() < 20.0F; }

    static int slowT(ServerPlayer p, int ticks) { return slow(p) ? ticks * 2 : ticks; }

    static boolean ready(ServerPlayer p, Data d, int idx) {
        long now = p.level().getGameTime();
        if (d.cd[idx] > now) { ReaperEvents.say(p, "Cooldown: " + ((d.cd[idx] - now) / 20 + 1) + " s"); return false; }
        return true;
    }

    static void cd(ServerPlayer p, Data d, int idx, int ticks) { d.cd[idx] = p.level().getGameTime() + ticks; }

    private static int rem(ServerPlayer p, Data d, int idx) { return (int) Math.max(0, d.cd[idx] - p.level().getGameTime()); }

    static int flags(ServerPlayer p, Data d) {
        long now = p.level().getGameTime();
        return (d.end > now ? 1 : 0) | (d.dragon ? 2 : 0) | (now < d.jawUntil ? 4 : 0);
    }

    // ------------------------------------------------------------------ start / end
    static boolean start(ServerPlayer p) {
        if (!ReaperEvents.ACTIVE.contains(p.getUUID())) return false;
        if (active(p)) { ReaperEvents.say(p, "You are already awakened"); return false; }
        Data d = new Data();
        d.end = p.level().getGameTime() + DURATION;
        DATA.put(p.getUUID(), d);
        applyHealth(p);
        p.setHealth(p.getMaxHealth());
        ItemStack sword = new ItemStack(ReaperItems.SWORD.get());
        if (!p.getInventory().add(sword)) p.drop(sword, false);
        ServerLevel l = p.serverLevel();
        l.playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.8F, 1.4F);
        l.playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 2.0F, 0.6F);
        l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 120, 0.6, 1.0, 0.6, 0.12);
        l.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1, p.getZ(), 60, 0.8, 1.0, 0.8, 0.08);
        ReaperEvents.say(p, "AWAKENING: Creator mode");
        ReaperEvents.sync(p);
        broadcast(p, d);
        return true;
    }

    static void end(ServerPlayer p, String msg) {
        Data d = DATA.remove(p.getUUID());
        if (d == null) return;
        if (d.dragon) UltSkills.restoreFlight(p);
        AttributeInstance a = p.getAttribute(Attributes.MAX_HEALTH);
        if (a != null) a.removeModifier(HP_MOD);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        Item sword = ReaperItems.SWORD.get();
        p.getInventory().clearOrCountMatchingItems(s -> s.is(sword), -1, p.inventoryMenu.getCraftSlots());
        if (msg != null) ReaperEvents.say(p, msg);
        ReaperMod.CHANNEL.send(PacketDistributor.ALL.noArg(), new ReaperMod.UBroadcast(p.getUUID(), 0));
        ReaperEvents.sync(p);
    }

    private static void applyHealth(ServerPlayer p) {
        AttributeInstance a = p.getAttribute(Attributes.MAX_HEALTH);
        if (a == null) return;
        a.removeModifier(HP_MOD);
        double need = 60.0 - a.getValue(); // 30 hearts in total
        a.addTransientModifier(new AttributeModifier(HP_MOD, "reaper_ultimate", need, AttributeModifier.Operation.ADDITION));
    }

    // ------------------------------------------------------------------ sync
    static void broadcast(ServerPlayer p, Data d) {
        int f = flags(p, d);
        if (f == d.lastFlags) return;
        d.lastFlags = f;
        ReaperMod.CHANNEL.send(PacketDistributor.ALL.noArg(), new ReaperMod.UBroadcast(p.getUUID(), f));
    }

    static void syncState(ServerPlayer p) {
        Data d = DATA.get(p.getUUID());
        ReaperMod.UState s;
        if (d == null) s = new ReaperMod.UState(false, 0, 0, false, false, false, 0, 0, 0, 0, 0);
        else {
            long now = p.level().getGameTime();
            int[] c = d.mode == 0 ? new int[]{rem(p, d, 0), rem(p, d, 1), rem(p, d, 2), rem(p, d, 3)}
                    : new int[]{rem(p, d, 4), rem(p, d, 5), rem(p, d, 6), 0};
            s = new ReaperMod.UState(true, d.mode, d.m1, d.dragon, p.level().dimension() == DOMAIN, d.dmgOn, c[0], c[1], c[2], c[3], (int) Math.max(0, d.end - now));
        }
        ReaperMod.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), s);
    }

    // ------------------------------------------------------------------ keys from the client
    static void key(ServerPlayer p, int kind) {
        if (!active(p) || !p.isAlive() || p.isSpectator()) return;
        Data d = data(p);
        switch (kind) {
            case 4 -> { d.dmgOn = !d.dmgOn; ReaperEvents.say(p, "Domain damage: " + (d.dmgOn ? "ON" : "OFF")); ReaperEvents.sync(p); return; }
            case 5 -> {
                if (d.dragon) { ReaperEvents.say(p, "Return to the human form first"); return; }
                d.mode ^= 1;
                ReaperEvents.say(p, d.mode == 0 ? "Mode: CREATOR" : "Mode: DESTRUCTIVE / DEATH");
                ReaperEvents.sync(p);
                return;
            }
            case 6 -> { cycleM1(p, d); return; }
            case 7 -> { UltSkills.claw(p, d); return; }
            default -> { }
        }
        if (kind >= 10 && kind <= 15) { if (d.mode == 0 && !d.dragon) UltSkills.menu(p, d, kind - 10); return; }
        if (d.dragon) { UltSkills.dragonKey(p, d, kind); return; }
        if (d.mode == 0) {
            switch (kind) {
                case 0 -> UltSkills.creatorBlocks(p, d);
                case 2 -> UltSkills.multiverse(p, d);
                case 3 -> UltSkills.mistake(p, d);
                default -> { }
            }
        } else {
            switch (kind) {
                case 0 -> UltSkills.domain(p, d);
                case 1 -> UltSkills.worldDestruction(p, d);
                case 2 -> UltSkills.startDragon(p, d);
                default -> { }
            }
        }
        ReaperEvents.sync(p);
    }

    /** M1: telekinesis -> dragon claws -> normal, 1 s cooldown, free. */
    private static void cycleM1(ServerPlayer p, Data d) {
        if (d.dragon) return;
        if (!ready(p, d, 11)) return;
        cd(p, d, 11, 20);
        d.m1 = (d.m1 + 1) % 3;
        ReaperEvents.setTele(p, d.m1 == 1);
        ReaperEvents.say(p, d.m1 == 1 ? "M1: telekinesis (hold to grab)" : d.m1 == 2 ? "M1: dragon claws" : "M1: normal");
        ReaperEvents.sync(p);
    }

    // ------------------------------------------------------------------ per player tick
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        Data d = DATA.get(p.getUUID());
        if (d == null) return;
        long now = p.level().getGameTime();
        if (d.end <= now || !ReaperEvents.ACTIVE.contains(p.getUUID())) { end(p, "The awakening fades"); return; }
        if (!p.isAlive()) return;
        int t = p.tickCount;
        if (t % 10 == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 1, false, false));      // Strength II
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 2, false, false)); // Resistance III
        }
        if (t % 20 == 0) {
            ReaperEvents.setSouls(p, ReaperEvents.souls(p) + 10); // 10 souls per second
            if (Math.abs(p.getMaxHealth() - 60.0F) > 0.01F) applyHealth(p);
            ReaperEvents.sync(p);
        }
        if (t % 5 == 0) {
            d.hist.addLast(new Snap(p.level().dimension(), p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.getHealth()));
            while (d.hist.size() > 20) d.hist.removeFirst();
            broadcast(p, d);
        }
        if (d.dragon) {
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
            p.fallDistance = 0;
            if (now >= d.dragonEnd) UltSkills.endDragon(p, d, "You return to the human form");
        }
        if (d.end - now == 200) ReaperEvents.say(p, "The awakening ends in 10 s");
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) end(p, null);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) end(p, null);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer joined) || joined.getServer() == null) return;
        for (ServerPlayer o : joined.getServer().getPlayerList().getPlayers()) {
            Data d = DATA.get(o.getUUID());
            if (d != null) ReaperMod.CHANNEL.send(PacketDistributor.PLAYER.with(() -> joined), new ReaperMod.UBroadcast(o.getUUID(), flags(o, d)));
        }
    }

    @SubscribeEvent
    public static void drops(LivingDropsEvent e) {
        Item sword = ReaperItems.SWORD.get();
        e.getDrops().removeIf(it -> it.getItem().is(sword));
    }

    @SubscribeEvent
    public static void toss(ItemTossEvent e) {
        if (!e.getEntity().getItem().is(ReaperItems.SWORD.get())) return;
        e.setCanceled(true);
        e.getPlayer().getInventory().add(e.getEntity().getItem().copy());
    }
}

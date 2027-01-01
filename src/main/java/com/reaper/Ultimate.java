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
    static final String TAG = "reaper_awake"; // 1 = Reaper Monarch form, 2 = Void Sovereign form; kept forever
    static final ResourceKey<Level> DOMAIN = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("reaper", "domain"));
    private static final UUID HP_MOD = UUID.fromString("5a1f0c7e-9b0e-4d0a-8a55-6f1d2c3b4a10");
    static final Map<UUID, Data> DATA = new ConcurrentHashMap<>();

    record Snap(ResourceKey<Level> dim, double x, double y, double z, float yRot, float xRot, float hp) { }

    static final class Data {
        long dragonEnd, jawUntil, eclipseEnd;
        int form = 1, mode, m1, lastFlags = -1;
        boolean dragon, dmgOn = true;
        final long[] cd = new long[24];
        final ArrayDeque<Snap> hist = new ArrayDeque<>();
        UltSkills.Domain domain;
    }

    static Data data(ServerPlayer p) { return DATA.get(p.getUUID()); }

    static boolean active(ServerPlayer p) { return DATA.containsKey(p.getUUID()); }

    static double targetHp(Data d) { return d.form == 2 ? 80.0 : 60.0; }

    static Item weapon(int form) { return form == 2 ? ReaperItems.VOID_SCYTHE.get() : ReaperItems.SWORD.get(); }

    static boolean flies(Data d) { return d.dragon || d.form == 2; }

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
        return 1 | (d.dragon ? 2 : 0) | (now < d.jawUntil ? 4 : 0) | (d.form == 2 ? 8 : 0)
                | (d.form == 1 && d.mode == 0 ? 16 : 0) | (d.form == 2 && d.mode == 1 ? 32 : 0);
    }

    // ------------------------------------------------------------------ start / end
    static boolean start(ServerPlayer p, int form) {
        if (!ReaperEvents.ACTIVE.contains(p.getUUID())) return false;
        Data old = data(p);
        if (old != null && old.form == form) { ReaperEvents.say(p, "You are already awakened in this form"); return false; }
        if (old != null) end(p, null, false); // switching forms
        Data d = new Data();
        d.form = form;
        DATA.put(p.getUUID(), d);
        p.getPersistentData().putInt(TAG, form);
        applyHealth(p, d);
        p.setHealth(p.getMaxHealth());
        giveWeapon(p, d);
        ServerLevel l = p.serverLevel();
        for (int i = 0; i < 3; i++) { // thunder around the new monarch (no damage)
            net.minecraft.world.entity.LightningBolt bolt = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(l);
            if (bolt == null) continue;
            bolt.moveTo(p.getX() + (i - 1) * 3, p.getY(), p.getZ() + (i == 1 ? 3 : -2));
            bolt.setVisualOnly(true);
            l.addFreshEntity(bolt);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.2F, 0.7F);
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 2.0F, 0.5F);
        l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 200, 0.8, 1.2, 0.8, 0.2);
        l.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1, p.getZ(), 80, 1.0, 1.2, 1.0, 0.1);
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 60, 20));
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                net.minecraft.network.chat.Component.literal(form == 2 ? "VOID SOVEREIGN" : "MONARCH OF DEATH").withStyle(form == 2 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.DARK_RED, net.minecraft.ChatFormatting.BOLD)));
        for (int i = 0; i < 80; i++) { // a shockwave ring
            double a = i * Math.PI / 40;
            for (int r = 1; r <= 6; r++) l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX() + Math.cos(a) * r * 2, p.getY() + 0.2, p.getZ() + Math.sin(a) * r * 2, 1, 0, 0.05, 0, 0.15);
        }
        ReaperEvents.say(p, form == 2 ? "AWAKENING: Void Sovereign" : "AWAKENING: Monarch of Death (Creator mode)");
        ReaperEvents.sync(p);
        broadcast(p, d);
        return true;
    }

    private static void giveWeapon(ServerPlayer p, Data d) {
        Item w = weapon(d.form);
        if (p.getInventory().contains(new ItemStack(w))) return;
        ItemStack s = new ItemStack(w);
        if (!p.getInventory().add(s)) p.drop(s, false);
    }

    /** Brings the awakening back after a death, a relog or a restart. */
    static void restore(ServerPlayer p) {
        int form = p.getPersistentData().getInt(TAG);
        if (form <= 0 || DATA.containsKey(p.getUUID())) return;
        Data d = new Data();
        d.form = form;
        DATA.put(p.getUUID(), d);
        applyHealth(p, d);
        giveWeapon(p, d);
        ReaperEvents.sync(p);
        broadcast(p, d);
    }

    /** @param clear true when the awakening is really over (not a death, relog or form switch) */
    static void end(ServerPlayer p, String msg, boolean clear) {
        Data d = DATA.remove(p.getUUID());
        if (clear) p.getPersistentData().remove(TAG);
        if (d == null) return;
        if (flies(d)) UltSkills.restoreFlight(p);
        AttributeInstance a = p.getAttribute(Attributes.MAX_HEALTH);
        if (a != null) a.removeModifier(HP_MOD);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        Item w1 = ReaperItems.SWORD.get(), w2 = ReaperItems.VOID_SCYTHE.get();
        p.getInventory().clearOrCountMatchingItems(s -> s.is(w1) || s.is(w2), -1, p.inventoryMenu.getCraftSlots());
        if (msg != null) ReaperEvents.say(p, msg);
        ReaperMod.CHANNEL.send(PacketDistributor.ALL.noArg(), new ReaperMod.UBroadcast(p.getUUID(), 0));
        ReaperEvents.sync(p);
    }

    private static void applyHealth(ServerPlayer p, Data d) {
        AttributeInstance a = p.getAttribute(Attributes.MAX_HEALTH);
        if (a == null) return;
        a.removeModifier(HP_MOD);
        double need = targetHp(d) - a.getValue(); // 30 hearts (40 in the Void Sovereign form) in total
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
        if (d == null) s = new ReaperMod.UState(false, 0, 0, 0, false, false, false, 0, 0, 0, 0);
        else {
            int[] c = d.form == 2 ? (d.mode == 0 ? new int[]{rem(p, d, 12), rem(p, d, 13), rem(p, d, 14), rem(p, d, 15)} : new int[]{rem(p, d, 16), rem(p, d, 17), rem(p, d, 18), rem(p, d, 19)})
                    : d.mode == 0 ? new int[]{rem(p, d, 0), rem(p, d, 1), rem(p, d, 2), rem(p, d, 3)}
                    : new int[]{rem(p, d, 4), rem(p, d, 5), rem(p, d, 6), 0};
            s = new ReaperMod.UState(true, d.form, d.mode, d.m1, d.dragon, p.level().dimension() == DOMAIN, d.dmgOn, c[0], c[1], c[2], c[3]);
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
                String mn = d.form == 2 ? (d.mode == 0 ? "VOID" : "WORLD") : (d.mode == 0 ? "CREATOR" : "DESTRUCTIVE / DEATH");
                ReaperEvents.say(p, "Mode: " + mn);
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(4, 22, 8));
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(net.minecraft.network.chat.Component.literal(mn)
                        .withStyle(d.form == 2 ? (d.mode == 0 ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GREEN) : (d.mode == 0 ? net.minecraft.ChatFormatting.GOLD : net.minecraft.ChatFormatting.DARK_RED), net.minecraft.ChatFormatting.BOLD)));
                p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.5F, d.mode == 0 ? 1.4F : 0.6F);
                p.serverLevel().sendParticles(d.mode == 0 ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 60, 0.6, 1.0, 0.6, 0.15);
                ReaperEvents.sync(p);
                return;
            }
            case 6 -> { cycleM1(p, d); return; }
            case 7 -> { UltSkills.claw(p, d); return; }
            default -> { }
        }
        if (kind >= 50 && kind <= 78) {
            if (d.form != 2 || d.dragon) return;
            if (kind <= 58) { if (d.mode == 1) UltSkills3.worldMenu(p, d, kind - 50); }
            else if (kind >= 61 && kind <= 68) { if (d.mode == 1) UltSkills3.worldMenu2(p, d, kind - 60); }
            else if (kind >= 71) sovereign(p, d, kind - 70);
            ReaperEvents.sync(p);
            return;
        }
        if (kind >= 10 && kind <= 45) { if (d.form == 1 && d.mode == 0 && !d.dragon) UltSkills.menu(p, d, kind - 10); return; }
        if (d.form == 2) {
            if (d.mode == 0) {
                switch (kind) {
                    case 0 -> UltSkills.rift(p, d);
                    case 1 -> UltSkills.shadowStep(p, d);
                    case 2 -> UltSkills.eclipse(p, d);
                    case 3 -> UltSkills.reaping(p, d);
                    default -> { }
                }
            } else {
                switch (kind) {
                    case 0 -> UltSkills2.gravity(p, d);
                    case 1 -> UltSkills2.slice(p, d);
                    case 2 -> UltSkills2.cataclysm(p, d);
                    case 3 -> UltSkills2.reset(p, d);
                    default -> { }
                }
            }
            ReaperEvents.sync(p);
            return;
        }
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

    /** Void Sovereign: Domain Expansion and Soul Prison puppets, available in both modes (middle mouse menu). */
    private static void sovereign(ServerPlayer p, Data d, int n) {
        switch (n) {
            case 1 -> UltSkills.domain(p, d);
            case 2 -> { d.dmgOn = !d.dmgOn; ReaperEvents.say(p, "Domain damage: " + (d.dmgOn ? "ON" : "OFF")); }
            case 3 -> SoulPrison.primary(p);
            case 4, 5, 6, 7 -> SoulPrison.command(p, n - 3);
            case 8 -> SoulPrison.command(p, 5);
            default -> { }
        }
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
        if (p.tickCount > 100 && !ReaperEvents.ACTIVE.contains(p.getUUID())) { end(p, "The awakening fades (you are not a Reaper)", true); return; }
        if (!p.isAlive()) return;
        int t = p.tickCount;
        ServerLevel l = p.serverLevel();
        if (t % 10 == 0) {
            if (d.form == 2) {
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 2, false, false));      // Strength III
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 1, false, false)); // Resistance II
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0, false, false));
            } else {
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 1, false, false));      // Strength II
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 2, false, false)); // Resistance III
            }
            p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 40, 0, false, false));
            // the aura of a monarch: everything close to him is weakened and slowed
            for (net.minecraft.world.entity.LivingEntity x : l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(8), y -> UltSkills.valid(p, y))) {
                x.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, true, false));
                x.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, true, false));
            }
        }
        if (t % 100 == 0) p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 320, 0, false, false));
        if (t % 3 == 0) { // dark flames around the body
            if (d.form == 2) {
                l.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1.0, p.getZ(), 4, 0.5, 0.9, 0.5, 0.05);
                l.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 0.1, p.getZ(), 1, 0.5, 0.05, 0.5, 0.01);
            } else if (d.mode == 0) { // the Creator: golden light instead of dark flames
                l.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 0.1, p.getZ(), 3, 0.5, 0.05, 0.5, 0.02);
                l.sendParticles(ParticleTypes.ENCHANT, p.getX(), p.getY() + 1.6, p.getZ(), 5, 0.7, 0.9, 0.7, 0.4);
                l.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1.0F, 0.85F, 0.3F), 1.5F), p.getX(), p.getY() + 1.0, p.getZ(), 2, 0.5, 0.9, 0.5, 0);
            } else {
                l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 0.1, p.getZ(), 3, 0.5, 0.05, 0.5, 0.02);
                l.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1.0, p.getZ(), 2, 0.5, 0.8, 0.5, 0.01);
            }
        }
        p.fallDistance = 0;
        if (d.form == 1 && d.mode == 0 && t % 40 == 0) // a pillar of creation light
            for (int y = 0; y < 26; y++) l.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + y, p.getZ(), 1, 0.15, 0, 0.15, 0);
        double ph = t * 0.07; // magic circle under the feet and orbiting souls
        if (t % 2 == 0) {
            float[] cc = d.form == 2 ? (d.mode == 1 ? new float[]{0.4F, 1.0F, 0.5F} : new float[]{0.3F, 0.9F, 1.0F})
                    : (d.mode == 0 ? new float[]{1.0F, 0.8F, 0.2F} : new float[]{0.9F, 0.1F, 0.2F});
            net.minecraft.core.particles.ParticleOptions col = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(cc[0], cc[1], cc[2]), 1.2F);
            for (int i = 0; i < 18; i++) {
                double a = ph + i * Math.PI / 9;
                l.sendParticles(col, p.getX() + Math.cos(a) * 2.2, p.getY() + 0.05, p.getZ() + Math.sin(a) * 2.2, 1, 0, 0, 0, 0);
            }
            for (int i = 0; i < 6; i++) { // hexagram
                double a = -ph + i * Math.PI / 3, b = -ph + (i + 2) * Math.PI / 3;
                for (double s = 0; s < 1; s += 0.25)
                    l.sendParticles(col, p.getX() + Math.cos(a) * 2.2 * (1 - s) + Math.cos(b) * 2.2 * s, p.getY() + 0.05, p.getZ() + Math.sin(a) * 2.2 * (1 - s) + Math.sin(b) * 2.2 * s, 1, 0, 0, 0, 0);
            }
            for (int i = 0; i < 6; i++) {
                double a = ph * 2 + i * Math.PI / 3;
                l.sendParticles(ParticleTypes.SOUL, p.getX() + Math.cos(a) * 1.4, p.getY() + 1.0 + Math.sin(ph * 3 + i) * 0.5, p.getZ() + Math.sin(a) * 1.4, 1, 0, 0, 0, 0);
            }
        }
        if (p.getDeltaMovement().horizontalDistanceSqr() > 0.01 && p.onGround())
            l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 0.1, p.getZ(), 2, 0.2, 0.02, 0.2, 0.01);
        if (t % 20 == 10) { // a god shakes off curses
            java.util.List<net.minecraft.world.effect.MobEffect> bad = new java.util.ArrayList<>();
            for (MobEffectInstance m : p.getActiveEffects()) if (m.getEffect().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL) bad.add(m.getEffect());
            for (var m : bad) p.removeEffect(m);
        }
        if (t % 20 == 0) {
            ReaperEvents.setSouls(p, ReaperEvents.souls(p) + (d.form == 2 ? 500 : 10)); // 10 souls per second (500 in the Void Sovereign form)
            if (Math.abs(p.getMaxHealth() - targetHp(d)) > 0.01F) applyHealth(p, d);
            ReaperEvents.sync(p);
        }
        if (t % 40 == 0) giveWeapon(p, d);
        if (t % 5 == 0) {
            d.hist.addLast(new Snap(p.level().dimension(), p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.getHealth()));
            while (d.hist.size() > 20) d.hist.removeFirst();
            broadcast(p, d);
        }
        if (flies(d)) {
            if (!p.getAbilities().mayfly) { p.getAbilities().mayfly = true; p.onUpdateAbilities(); }
            if (d.dragon && now >= d.dragonEnd) UltSkills.endDragon(p, d, "You return to the human form");
        }
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) end(p, null, false); // the awakening itself survives death
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) restore(p);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) end(p, null, false);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer joined) || joined.getServer() == null) return;
        restore(joined);
        for (ServerPlayer o : joined.getServer().getPlayerList().getPlayers()) {
            Data d = DATA.get(o.getUUID());
            if (d != null) ReaperMod.CHANNEL.send(PacketDistributor.PLAYER.with(() -> joined), new ReaperMod.UBroadcast(o.getUUID(), flags(o, d)));
        }
    }

    @SubscribeEvent
    public static void drops(LivingDropsEvent e) {
        Item w1 = ReaperItems.SWORD.get(), w2 = ReaperItems.VOID_SCYTHE.get();
        e.getDrops().removeIf(it -> it.getItem().is(w1) || it.getItem().is(w2));
    }

    @SubscribeEvent
    public static void toss(ItemTossEvent e) {
        if (!e.getEntity().getItem().is(ReaperItems.SWORD.get()) && !e.getEntity().getItem().is(ReaperItems.VOID_SCYTHE.get())) return;
        e.setCanceled(true);
        e.getPlayer().getInventory().add(e.getEntity().getItem().copy());
    }
}

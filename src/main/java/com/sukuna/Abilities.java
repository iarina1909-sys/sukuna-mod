package com.sukuna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class Abilities {
    public static final int PRIMARY = 0, SECONDARY = 1, MODE = 2, FLASH = 3, INCANT = 4, HUGA = 5, DOMAIN = 6, GRAB = 7;
    /** animation ids shared with the client */
    public static final int A_SLASH = 1, A_PUNCH = 2, A_KICK = 3, A_BARRAGE = 4, A_GRAB = 5, A_DOMAIN = 6, A_ARROW = 7;

    private static final float WEAK = 0.6F;   // dirt, grass, sand, leaves
    private static final float HARD = 5.0F;   // stone, wood, ores

    private static final class Task { long at; Runnable run; Task(long a, Runnable r) { at = a; run = r; } }
    private static final List<Task> TASKS = new ArrayList<>();
    private static long clock;

    static void later(int ticks, Runnable r) { TASKS.add(new Task(clock + ticks, r)); }

    static void tickTasks() {
        clock++;
        List<Task> due = new ArrayList<>();
        TASKS.removeIf(t -> { if (t.at <= clock) { due.add(t); return true; } return false; });
        due.forEach(t -> t.run.run());
    }

    // ---------------------------------------------------------------- input
    public static void handle(ServerPlayer p, int action, boolean shift) {
        if (!SukunaData.isActive(p) || !p.isAlive() || p.isSpectator()) return;
        boolean melee = SukunaData.melee(p);
        int fingers = SukunaData.fingers(p);
        boolean real = SukunaData.trueForm(p);
        switch (action) {
            case MODE -> {
                if (ready(p, "mode") && pay(p, 5)) {
                    SukunaData.setCooldown(p, "mode", 5);
                    SukunaData.tag(p).putBoolean("melee", !melee);
                    say(p, !melee ? "Режим: рукопашний бій" : "Режим: розрізи");
                }
            }
            case FLASH -> {
                if (!melee) say(p, "Black flash: тільки в рукопашному режимі");
                else if (ready(p, "flash")) {
                    SukunaData.setCooldown(p, "flash", 500);
                    SukunaData.tag(p).putLong("flashUntil", p.level().getGameTime() + 500);
                    say(p, "§cBlack flash: 25 секунд");
                }
            }
            case INCANT -> incant(p);
            case PRIMARY -> {
                if (melee) {
                    if (real) seriousPunch(p); else kick(p);
                } else if (shift && fingers >= 3) domain(p);
                else if (SukunaData.incantation(p) == 3) twinMeteor(p);
                else if (SukunaData.incantation(p) == 1) dragonScale(p);
                else if (real) maxDismantle(p);
                else dismantle(p);
            }
            case SECONDARY -> {
                if (melee) {
                    if (shift && fingers >= 3) grab(p);
                    else if (real) flashKick(p);
                    else barrage(p);
                } else if (SukunaData.incantation(p) == 2) recoil(p);
                else if (real) strongCleave(p);
                else cleave(p);
            }
            case DOMAIN -> {
                if (melee) say(p, "Domain Expansion: перейди в режим розрізів");
                else if (fingers < 3) say(p, "Domain Expansion: потрібно 3 пальці (є " + fingers + ")");
                else domain(p);
            }
            case GRAB -> {
                if (!melee) say(p, "Grab: перейди в рукопашний режим");
                else if (fingers < 3) say(p, "Grab: потрібно 3 пальці (є " + fingers + ")");
                else grab(p);
            }
            case HUGA -> huga(p);
            default -> { }
        }
        ServerEvents.sync(p);
    }

    private static void incant(ServerPlayer p) {
        int f = SukunaData.fingers(p);
        if (f < 15) { say(p, "Incantation: потрібно 15 пальців (є " + f + ")"); return; }
        if (SukunaData.melee(p)) { say(p, "Incantation: тільки в режимі розрізів"); return; }
        if (!ready(p, "incant")) return;
        int max = f >= 20 ? 3 : 2, cur = SukunaData.incantation(p);
        int next = cur >= max ? 0 : cur + 1;
        SukunaData.tag(p).putInt("incantation", next);
        if (next == 0) { say(p, "Incantation скинуто"); return; }
        String word = next == 1 ? "scale of the dragon" : next == 2 ? "Recoil" : "twin meteor";
        p.server.getPlayerList().broadcastSystemMessage(Component.literal("§4§l«" + word + "»"), false);
    }

    private static void breakIncantation(ServerPlayer p, int cooldown) {
        SukunaData.tag(p).putInt("incantation", 0);
        SukunaData.setCooldown(p, "incant", cooldown);
    }

    // ---------------------------------------------------------------- slash mode
    private static void dismantle(ServerPlayer p) {
        if (!ready(p, "dismantle") || !pay(p, 16)) return;
        SukunaData.setCooldown(p, "dismantle", 25 + p.getRandom().nextInt(6));
        anim(p, A_SLASH);
        slashFan(p, 6, 4, SukunaMod.SLASH_D1.get());
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        for (LivingEntity t : inFront(p, 6, 4, 2)) {
            // where does the look ray pass the target: head or body?
            double dist = t.getBoundingBox().getCenter().subtract(eye).dot(look);
            double aimY = eye.y + look.y * dist;
            boolean head = aimY >= t.getY() + t.getBbHeight() * 0.72;
            hit(p, t, head ? 10.0F : 6.0F);
            bleed(t);
            if (head && !t.isAlive()) dropHead(t);
        }
        breakInFront(p, 6, 4, 1, WEAK);
    }

    private static void cleave(ServerPlayer p) {
        if (!ready(p, "cleave") || !pay(p, 18)) return;
        SukunaData.setCooldown(p, "cleave", 23);
        anim(p, A_SLASH);
        for (int i = 0; i < 2; i++) later(i * 6, () -> {
            slashFan(p, 2, 2, SukunaMod.SLASH_D2.get());
            for (LivingEntity t : inFront(p, 2, 2, 2)) { hit(p, t, 4.0F); bleed(t); }
        });
    }

    private static void dragonScale(ServerPlayer p) {
        if (!ready(p, "scale") || !pay(p, 40)) return;
        SukunaData.setCooldown(p, "scale", 50);
        breakIncantation(p, 80);
        List<ParticleOptions> kinds = List.of(SukunaMod.SLASH_H.get(), SukunaMod.SLASH_D1.get(), SukunaMod.SLASH_D2.get());
        for (int i = 0; i < 3; i++) {
            ParticleOptions kind = kinds.get(i);
            later(i * 20, () -> {
                anim(p, A_SLASH);
                slashFan(p, 10, 4, kind);
                for (LivingEntity t : inFront(p, 10, 4, 3)) { hit(p, t, 4.0F); bleed(t); }
                breakInFront(p, 10, 4, 1, WEAK);
            });
        }
    }

    private static void recoil(ServerPlayer p) {
        if (!ready(p, "recoil") || !pay(p, 45)) return;
        SukunaData.setCooldown(p, "recoil", 45);
        breakIncantation(p, 100);
        anim(p, A_SLASH);
        ServerLevel l = p.serverLevel();
        for (int i = 0; i < 26; i++) {
            double x = p.getX() + (p.getRandom().nextDouble() - 0.5) * 8;
            double y = p.getY() + p.getRandom().nextDouble() * 3;
            double z = p.getZ() + (p.getRandom().nextDouble() - 0.5) * 8;
            particle(l, randomSlash(p), x, y, z);
        }
        for (LivingEntity t : around(p, 4)) { hit(p, t, 16.0F); bleed(t); }
        sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 2F, 0.5F);
    }

    private static void twinMeteor(ServerPlayer p) {
        if (!ready(p, "meteor") || !pay(p, 200)) return;
        SukunaData.setCooldown(p, "meteor", 240);
        breakIncantation(p, 180);
        anim(p, A_SLASH);
        slashFan(p, 14, 15, SukunaMod.SLASH_H.get());
        for (LivingEntity t : inFront(p, 14, 15, 1.5)) { hit(p, t, 34.0F); bleed(t); }
        breakInFront(p, 14, 15, 1, 50.0F);
        sound(p, SoundEvents.WARDEN_SONIC_BOOM, 1.5F, 1.2F);
    }

    private static void maxDismantle(ServerPlayer p) {
        if (!ready(p, "maxdismantle") || !pay(p, 80)) return;
        SukunaData.setCooldown(p, "maxdismantle", 29);
        anim(p, A_SLASH);
        slashFan(p, 8, 5, SukunaMod.SLASH_H.get());
        for (LivingEntity t : inFront(p, 8, 5, 1.5)) { hit(p, t, 14.0F); bleed(t); }
        breakInFront(p, 8, 5, 1, HARD);
    }

    private static void strongCleave(ServerPlayer p) {
        if (!ready(p, "strongcleave") || !pay(p, 97)) return;
        SukunaData.setCooldown(p, "strongcleave", 65);
        anim(p, A_SLASH);
        for (int i = 0; i < 4; i++) later(i * 3, () -> slashFan(p, 5, 3, randomSlash(p)));
        for (LivingEntity t : inFront(p, 5, 3, 3)) { hit(p, t, 26.0F); bleed(t); }
        breakInFront(p, 5, 3, 3, HARD);
    }

    // ---------------------------------------------------------------- domain and fire arrow
    private static void domain(ServerPlayer p) {
        boolean big = SukunaData.fingers(p) >= 15;
        if (!ready(p, "domain") || !pay(p, big ? 666 : 900)) return;
        SukunaData.setCooldown(p, "domain", big ? 350 : 180);
        SukunaData.tag(p).putInt("broken", 0);
        anim(p, A_DOMAIN);
        p.server.getPlayerList().broadcastSystemMessage(Component.literal("§4§l領域展開 — Domain Expansion"), false);
        sound(p, SoundEvents.WITHER_SPAWN, 2F, 0.6F);
        int half = big ? 25 : 10, duration = big ? 120 * 20 : 5 * 20;
        float damage = big ? 2.0F : 1.0F;
        ServerLevel level = p.serverLevel();
        Vec3 c = p.position();
        final float castYaw = p.getYRot();
        final Vec3 flat = new Vec3(-Math.sin(Math.toRadians(castYaw)), 0, Math.cos(Math.toRadians(castYaw)));
        later(30, () -> DomainEntity.spawn(level, c.add(flat.scale(half * 1.6 + 2)), castYaw + 180, half, duration - 30));
        for (int i = 0; i < duration; i += 2) {
            final int tick = i;
            later(i, () -> {
                if (!p.isAlive() || p.hasDisconnected() || p.serverLevel() != level) return;
                Random r = new Random();
                for (int n = 0; n < (big ? 10 : 6); n++) {
                    particle(level, randomSlash(p), c.x + (r.nextDouble() * 2 - 1) * half,
                            c.y + r.nextDouble() * 5, c.z + (r.nextDouble() * 2 - 1) * half);
                }
                if (tick % (big ? 20 : 10) == 0) {
                    AABB box = new AABB(c, c).inflate(half, half, half);
                    for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, box, e -> valid(p, e))) {
                        hit(p, t, damage);
                        bleed(t);
                    }
                    sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 0.8F);
                }
                if (big) {
                    int broken = 0;
                    for (int n = 0; n < 40 && broken < 2; n++) {
                        BlockPos pos = BlockPos.containing(c.x + (r.nextDouble() * 2 - 1) * half,
                                c.y - 1 + r.nextInt(8), c.z + (r.nextDouble() * 2 - 1) * half);
                        if (breakBlock(level, p, pos, HARD, false)) broken++;
                    }
                    int total = SukunaData.tag(p).getInt("broken") + broken;
                    // +10 ash for every 10 broken blocks
                    while (total >= 10) {
                        total -= 10;
                        SukunaData.tag(p).putInt("ash", Math.min(100, SukunaData.ash(p) + 10));
                    }
                    SukunaData.tag(p).putInt("broken", total);
                }
            });
        }
    }

    private static void huga(ServerPlayer p) {
        if (SukunaData.melee(p) || SukunaData.fingers(p) < 15 || SukunaData.ash(p) < 100 || !ready(p, "huga")) return;
        SukunaData.setCooldown(p, "huga", 350);
        SukunaData.tag(p).putInt("ash", 0);
        anim(p, A_ARROW);
        p.server.getPlayerList().broadcastSystemMessage(Component.literal("§6§l«Fūga» 🔥"), false);
        sound(p, SoundEvents.BLAZE_SHOOT, 2F, 0.5F);
        ServerLevel l = p.serverLevel();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        for (int i = 1; i <= 10; i++) {
            final Vec3 at = eye.add(look.scale(i));
            later(i * 2, () -> l.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 40, 0.15, 0.15, 0.15, 0.03));
        }
        later(22, () -> explode(p, l, eye.add(look.scale(10))));
    }

    private static void explode(ServerPlayer p, ServerLevel l, Vec3 at) {
        l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 6, 4, 1, 4, 0);
        l.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 600, 5, 3, 5, 0.2);
        l.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4F, 0.7F);
        BlockPos c = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-10, -4, -10), c.offset(10, 6, 10))) {
            double dx = pos.getX() - c.getX(), dy = (pos.getY() - c.getY()) * 1.8, dz = pos.getZ() - c.getZ();
            if (dx * dx + dy * dy + dz * dz > 100) continue;
            breakBlock(l, p, pos.immutable(), HARD, false);
            if (p.getRandom().nextInt(6) == 0 && l.getBlockState(pos).isAir() && !l.getBlockState(pos.below()).isAir())
                l.setBlockAndUpdate(pos, BaseFireBlock.getState(l, pos));
        }
        for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(10), e -> valid(p, e))) {
            hit(p, t, 20.0F);
            t.setSecondsOnFire(8);
        }
    }

    // ---------------------------------------------------------------- melee
    private static float flashBonus(ServerPlayer p, LivingEntity t, float damage) {
        if (p.level().getGameTime() < SukunaData.tag(p).getLong("flashUntil") && p.getRandom().nextInt(100) == 0) {
            ServerLevel l = p.serverLevel();
            l.sendParticles(SukunaMod.BLACK_FLASH.get(), t.getX(), t.getY(0.6), t.getZ(), 30, 0.8, 0.8, 0.8, 0);
            sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 1F, 1.8F);
            say(p, "§4§lBLACK FLASH!");
            return damage * 2;
        }
        return damage;
    }

    private static void strike(ServerPlayer p, LivingEntity t, float damage) {
        hit(p, t, flashBonus(p, t, damage));
        t.clearFire(); // melee must never leave the target burning
        ((ServerLevel) t.level()).sendParticles(ParticleTypes.CRIT, t.getX(), t.getY(0.6), t.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
    }

    private static void kick(ServerPlayer p) {
        if (!ready(p, "kick") || !pay(p, 4)) return;
        SukunaData.setCooldown(p, "kick", 20);
        anim(p, A_KICK);
        for (LivingEntity t : inFront(p, 2, 1.5, 2)) {
            strike(p, t, 4.0F);
            t.setDeltaMovement(t.getDeltaMovement().x, 0.75, t.getDeltaMovement().z);
            t.hurtMarked = true;
        }
    }

    private static void barrage(ServerPlayer p) {
        if (!ready(p, "barrage") || SukunaData.energy(p) < 2) { if (SukunaData.energy(p) < 2) say(p, "Мало проклятої енергії"); return; }
        SukunaData.setCooldown(p, "barrage", 27);
        anim(p, A_BARRAGE);
        for (int i = 0; i < 7; i++) {
            final int n = i;
            later(i * 4, () -> {
                if (!p.isAlive() || !SukunaData.spend(p, 2)) return;
                p.swing(n % 2 == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, true);
                sound(p, SoundEvents.PLAYER_ATTACK_STRONG, 1F, 1.2F);
                for (LivingEntity t : inFront(p, 2, 1.5, 2)) {
                    strike(p, t, 1.0F);
                    if (n == 6) push(p, t, 0.9);
                }
            });
        }
    }

    private static void grab(ServerPlayer p) {
        if (!ready(p, "grab")) return;
        List<LivingEntity> list = inFront(p, 2, 1.5, 2);
        if (list.isEmpty() || !pay(p, 25)) return;
        SukunaData.setCooldown(p, "grab", 28);
        anim(p, A_GRAB);
        LivingEntity t = list.get(0);
        Vec3 look = p.getLookAngle();
        t.teleportTo(p.getX() + look.x, p.getY() + 1.5, p.getZ() + look.z);
        later(8, () -> {
            if (!t.isAlive()) return;
            t.teleportTo(p.getX() + look.x, p.getY(), p.getZ() + look.z);
            BlockPos under = t.blockPosition().below();
            for (BlockPos pos : BlockPos.betweenClosed(under.offset(-1, 0, -1), under.offset(1, 0, 1)))
                breakBlock(p.serverLevel(), p, pos.immutable(), HARD, false);
            strike(p, t, 4.0F);
            sound(p, SoundEvents.GENERIC_EXPLODE, 1F, 1.3F);
        });
        for (int i = 0; i < 2; i++) later(14 + i * 6, () -> {
            slashFan(p, 10, 3, randomSlash(p));
            if (t.isAlive() && t.distanceTo(p) <= 10) { hit(p, t, 3.0F); bleed(t); }
        });
    }

    private static void seriousPunch(ServerPlayer p) {
        if (!ready(p, "punch") || !pay(p, 60)) return;
        SukunaData.setCooldown(p, "punch", 28);
        anim(p, A_PUNCH);
        for (LivingEntity t : inFront(p, 2, 1, 1)) { strike(p, t, 14.0F); push(p, t, 1.0); }
        sound(p, SoundEvents.GENERIC_EXPLODE, 0.8F, 1.5F);
    }

    private static void flashKick(ServerPlayer p) {
        if (!ready(p, "flashkick") || !pay(p, 204)) return;
        SukunaData.setCooldown(p, "flashkick", 160);
        anim(p, A_KICK);
        for (LivingEntity t : inFront(p, 2.5, 1, 1)) {
            ((ServerLevel) t.level()).sendParticles(SukunaMod.BLACK_FLASH.get(), t.getX(), t.getY(0.6), t.getZ(), 40, 1, 1, 1, 0);
            strike(p, t, 30.0F);
            push(p, t, 2.6);
        }
        sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 1F, 1.5F);
    }

    // ---------------------------------------------------------------- helpers
    static boolean valid(ServerPlayer p, Entity e) {
        return e != p && e.isAlive() && !(e instanceof ArmorStand) && !(e.isSpectator());
    }

    /** Living entities inside a box that follows the view direction. */
    static List<LivingEntity> inFront(ServerPlayer p, double length, double width, double height) {
        Vec3 eye = p.getEyePosition(), f = p.getLookAngle();
        Vec3 r = right(p), u = r.cross(f);
        List<LivingEntity> out = p.serverLevel().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(length + width), e -> valid(p, e) && p.hasLineOfSight(e));
        out.removeIf(e -> {
            Vec3 d = e.getBoundingBox().getCenter().subtract(eye);
            double pad = e.getBbWidth() / 2;
            double along = d.dot(f);
            return along < -pad || along > length + pad
                    || Math.abs(d.dot(r)) > width / 2 + pad
                    || Math.abs(d.dot(u)) > height / 2 + e.getBbHeight() / 2;
        });
        out.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));
        return out;
    }

    static LivingEntity lookTarget(ServerPlayer p, double range) {
        List<LivingEntity> l = inFront(p, range, 1, 1);
        return l.isEmpty() ? null : l.get(0);
    }

    private static List<LivingEntity> around(ServerPlayer p, double half) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(half, 2, half), e -> valid(p, e));
    }

    private static Vec3 right(ServerPlayer p) {
        double yaw = Math.toRadians(p.getYRot());
        return new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
    }

    static void hit(ServerPlayer p, LivingEntity t, float damage) {
        if (SukunaData.fingers(p) >= 3) damage *= 1.1F;
        t.invulnerableTime = 0;
        t.hurt(p.damageSources().playerAttack(p), damage);
    }

    private static void bleed(LivingEntity t) {
        if (t.isAlive()) t.addEffect(new MobEffectInstance(SukunaMod.BLEEDING.get(), 61, 0));
        if (t.level() instanceof ServerLevel sl) { // two thin crossing cuts on the wound
            double cy = t.getY() + t.getBbHeight() * 0.55;
            sl.sendParticles(SukunaMod.SLASH_D1.get(), t.getX(), cy, t.getZ(), 1, 0, 0, 0, 0);
            sl.sendParticles(SukunaMod.SLASH_D2.get(), t.getX(), cy, t.getZ(), 1, 0, 0, 0, 0);
        }
    }

    private static void push(ServerPlayer p, LivingEntity t, double strength) {
        Vec3 look = p.getLookAngle();
        t.setDeltaMovement(look.x * strength, 0.35, look.z * strength);
        t.hurtMarked = true;
    }

    private static void dropHead(LivingEntity t) {
        EntityType<?> type = t.getType();
        ItemStack head = type == EntityType.ZOMBIE ? new ItemStack(Items.ZOMBIE_HEAD)
                : type == EntityType.SKELETON ? new ItemStack(Items.SKELETON_SKULL)
                : type == EntityType.WITHER_SKELETON ? new ItemStack(Items.WITHER_SKELETON_SKULL)
                : type == EntityType.CREEPER ? new ItemStack(Items.CREEPER_HEAD)
                : type == EntityType.PIGLIN ? new ItemStack(Items.PIGLIN_HEAD)
                : type == EntityType.PLAYER ? new ItemStack(Items.PLAYER_HEAD) : ItemStack.EMPTY;
        if (head.isEmpty()) return;
        if (type == EntityType.PLAYER) head.getOrCreateTag().putString("SkullOwner", t.getScoreboardName());
        t.spawnAtLocation(head);
    }

    private static boolean breakBlock(ServerLevel l, ServerPlayer p, BlockPos pos, float maxHardness, boolean drop) {
        BlockState s = l.getBlockState(pos);
        if (s.isAir() || !s.getFluidState().isEmpty() || l.getBlockEntity(pos) != null || !p.mayInteract(l, pos)) return false;
        float h = s.getDestroySpeed(l, pos);
        if (h < 0 || h > maxHardness) return false;
        if (p.getRandom().nextInt(4) == 0)
            l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, 8, .3, .3, .3, 0);
        if (drop) return l.destroyBlock(pos, true, p);
        return l.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    private static void breakInFront(ServerPlayer p, int length, int width, int height, float maxHardness) {
        Vec3 eye = p.getEyePosition(), f = p.getLookAngle(), r = right(p), u = r.cross(f);
        for (double d = 1; d <= length; d += 0.7)
            for (double w = -width / 2.0; w <= width / 2.0; w += 0.7)
                for (int h = 0; h < height; h++) {
                    Vec3 at = eye.add(f.scale(d)).add(r.scale(w)).add(u.scale(h - (height - 1) / 2.0));
                    breakBlock(p.serverLevel(), p, BlockPos.containing(at), maxHardness, true);
                }
    }

    private static ParticleOptions randomSlash(ServerPlayer p) {
        int i = p.getRandom().nextInt(3);
        return i == 0 ? SukunaMod.SLASH_H.get() : i == 1 ? SukunaMod.SLASH_D1.get() : SukunaMod.SLASH_D2.get();
    }

    private static void particle(ServerLevel l, ParticleOptions type, double x, double y, double z) {
        l.sendParticles(type, x, y, z, 1, 0, 0, 0, 0);
    }

    private static void slashFan(ServerPlayer p, double length, double width, ParticleOptions type) {
        // thin anime-style cut lines scattered through the area instead of a regular grid of crescents
        Vec3 eye = p.getEyePosition(), f = p.getLookAngle(), r = right(p);
        int n = (int) Math.max(5, Math.min(18, length * width / 6));
        for (int i = 0; i < n; i++) {
            double d = 1.2 + p.getRandom().nextDouble() * (length - 1.2);
            double w = (p.getRandom().nextDouble() - 0.5) * width;
            double h = (p.getRandom().nextDouble() - 0.5) * 1.8;
            Vec3 at = eye.add(f.scale(d)).add(r.scale(w));
            ParticleOptions kind = i % 3 == 0 ? randomSlash(p) : type;
            later(i % 4, () -> {
                particle(p.serverLevel(), kind, at.x, at.y - 0.3 + h, at.z);
                if (p.getRandom().nextInt(3) == 0)
                    p.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, at.x, at.y - 0.3 + h, at.z, 2, 0.15, 0.15, 0.15, 0.02);
            });
        }
        sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.7F);
    }

    static void anim(ServerPlayer p, int id) {
        p.swing(InteractionHand.MAIN_HAND, true);
        Network.anim(p, id);
    }

    private static void sound(ServerPlayer p, SoundEvent s, float volume, float pitch) {
        p.level().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, volume, pitch);
    }

    private static boolean ready(ServerPlayer p, String key) {
        long left = SukunaData.cooldownLeft(p, key);
        if (left > 0) say(p, "Перезарядка: " + (left / 20 + 1) + " с");
        return left == 0;
    }

    private static boolean pay(ServerPlayer p, int cost) {
        if (SukunaData.spend(p, cost)) return true;
        say(p, "Мало проклятої енергії");
        return false;
    }

    static void say(ServerPlayer p, String s) { p.displayClientMessage(Component.literal(s), true); }
}

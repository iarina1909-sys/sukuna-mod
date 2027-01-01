package com.reaper;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Shadow Monarch mode of the Void Sovereign and the second page of the Creator Menu. */
@Mod.EventBusSubscriber(modid = "reaper")
public final class UltSkills2 {
    private static void bolt(ServerLevel l, Vec3 at) {
        net.minecraft.world.entity.LightningBolt b = EntityType.LIGHTNING_BOLT.create(l);
        if (b == null) return;
        b.moveTo(at.x, at.y, at.z);
        b.setVisualOnly(true);
        l.addFreshEntity(b);
    }

    private static final Random RND = new Random();

    // ------------------------------------------------------------------ WORLD mode of the Void Sovereign
    /** Primary: Gravity Collapse. Everything nearby is lifted, then the world slams it down. */
    static void gravity(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 16) || !ReaperEvents.spend(p, 700)) return;
        Ultimate.cd(p, d, 16, 500);
        ServerLevel l = p.serverLevel();
        List<LivingEntity> foes = l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(15), x -> UltSkills.valid(p, x));
        for (LivingEntity x : foes) x.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 60, 3, false, false));
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        l.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 3.0F, 0.5F);
        ReaperEvents.say(p, "Gravity Collapse");
        int[] age = {0};
        UltSkills.TASKS.add(() -> {
            int a = age[0]++;
            if (a < 60) {
                if (a % 3 == 0)
                    for (int i = 0; i < 20; i++) {
                        double ang = i * Math.PI / 10 + a * 0.2;
                        l.sendParticles(new DustParticleOptions(new Vector3f(0.5F, 1.0F, 0.6F), 1.6F), p.getX() + Math.cos(ang) * 15, p.getY() + 0.3 + a * 0.08, p.getZ() + Math.sin(ang) * 15, 1, 0, 0, 0, 0);
                    }
                return false;
            }
            for (LivingEntity x : foes) {
                if (!x.isAlive()) continue;
                x.removeEffect(MobEffects.LEVITATION);
                x.setDeltaMovement(0, -3.0, 0);
                x.hurtMarked = true;
                UltSkills.hit(p, x, 25.0F);
                l.sendParticles(ParticleTypes.EXPLOSION, x.getX(), x.getY(), x.getZ(), 2, 0.4, 0.2, 0.4, 0);
            }
            l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.0F, 0.6F);
            return true;
        });
    }

    /** Shift+Primary: Realm Slice. A line cut through the world, hits twice. */
    static void slice(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 17) || !ReaperEvents.spend(p, 900)) return;
        Ultimate.cd(p, d, 17, 400);
        ServerLevel l = p.serverLevel();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(35));
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        for (double t = 1; t <= 35; t += 0.5) {
            Vec3 pt = eye.add(look.scale(t)).add(0, -0.4, 0);
            l.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.05, 0.3, 0.05, 0);
            l.sendParticles(new DustParticleOptions(new Vector3f(0.0F, 0.0F, 0.0F), 2.0F), pt.x, pt.y, pt.z, 2, 0.05, 0.4, 0.05, 0);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 3.0F, 0.4F);
        ReaperEvents.say(p, "Realm Slice");
        for (int pass = 0; pass < 2; pass++) {
            float dmg = pass == 0 ? 28.0F : 12.0F;
            UltSkills.later(pass == 0 ? 1 : 12, () -> {
                for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(3), y -> UltSkills.valid(p, y))) {
                    Vec3 c = x.getBoundingBox().getCenter().subtract(eye);
                    double t = c.dot(look);
                    if (t < 0 || t > 35 || c.subtract(look.scale(t)).length() > 2.5) continue;
                    UltSkills.hit(p, x, dmg);
                    l.sendParticles(ParticleTypes.SWEEP_ATTACK, x.getX(), x.getY() + 1, x.getZ(), 2, 0.3, 0.3, 0.3, 0);
                }
            });
        }
    }

    /** Secondary: Cataclysm. Meteors fall on the area for 8 seconds. */
    static void cataclysm(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 18) || !ReaperEvents.spend(p, 1500)) return;
        Ultimate.cd(p, d, 18, 900);
        ServerLevel l = p.serverLevel();
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 3.0F, 0.5F);
        ReaperEvents.say(p, "Cataclysm (8 s)");
        int[] age = {0};
        UltSkills.TASKS.add(() -> {
            int a = age[0]++;
            if (a >= 160 || !p.isAlive() || p.level() != l) return true;
            if (a % 5 != 0) return false;
            for (int k = 0; k < 2; k++) {
                List<LivingEntity> foes = l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24), x -> UltSkills.valid(p, x));
                Vec3 at = !foes.isEmpty() && RND.nextInt(3) > 0 ? foes.get(RND.nextInt(foes.size())).position()
                        : p.position().add((RND.nextDouble() - 0.5) * 30, 0, (RND.nextDouble() - 0.5) * 30);
                for (int y = 26; y >= 0; y -= 2) {
                    l.sendParticles(ParticleTypes.LARGE_SMOKE, at.x + y * 0.15, at.y + y, at.z, 1, 0.1, 0.1, 0.1, 0);
                    l.sendParticles(ParticleTypes.FLAME, at.x + y * 0.15, at.y + y, at.z, 3, 0.2, 0.2, 0.2, 0.01);
                }
                UltSkills.later(10, () -> {
                    l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.5, at.z, 1, 0, 0, 0, 0);
                    l.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.5, at.z, 20, 1.5, 0.5, 1.5, 0);
                    l.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2.0F, 0.7F);
                    for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(at.x - 4, at.y - 2, at.z - 4, at.x + 4, at.y + 4, at.z + 4), y -> UltSkills.valid(p, y))) {
                        UltSkills.hit(p, x, 12.0F);
                        x.setSecondsOnFire(5);
                    }
                });
            }
            return false;
        });
    }

    /** Shift+Secondary: World Reset. Heals, cleanses and resets the other cooldowns. */
    static void reset(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 19) || !ReaperEvents.spend(p, 1500)) return;
        Ultimate.cd(p, d, 19, 1800);
        ServerLevel l = p.serverLevel();
        p.setHealth(p.getMaxHealth());
        List<net.minecraft.world.effect.MobEffect> bad = new ArrayList<>();
        for (MobEffectInstance m : p.getActiveEffects()) if (m.getEffect().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL) bad.add(m.getEffect());
        for (var m : bad) p.removeEffect(m);
        for (int i = 12; i <= 18; i++) d.cd[i] = 0;
        p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 4));
        for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(12), y -> UltSkills.valid(p, y))) {
            Vec3 away = x.position().subtract(p.position()).multiply(1, 0, 1);
            if (away.lengthSqr() > 1.0E-4) x.setDeltaMovement(away.normalize().scale(1.6).add(0, 0.5, 0));
            x.hurtMarked = true;
            x.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
        }
        for (int i = 0; i < 80; i++) {
            double ang = i * Math.PI / 40;
            for (int r = 1; r <= 6; r++) l.sendParticles(ParticleTypes.END_ROD, p.getX() + Math.cos(ang) * r * 2, p.getY() + 0.3, p.getZ() + Math.sin(ang) * r * 2, 1, 0, 0.1, 0, 0.1);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 2.0F, 0.7F);
        ReaperEvents.say(p, "World Reset: health restored, cooldowns reset");
    }

    // ------------------------------------------------------------------ Creator Menu page 2
    static void sun(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 c = p.position().add(0, 12, 0);
        l.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 3.0F, 0.5F);
        ReaperEvents.say(p, "Create Sun (15 s)");
        int[] age = {0};
        UltSkills.TASKS.add(() -> {
            int a = age[0]++;
            if (a >= 300) { l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 2, 1, 1, 1, 0); return true; }
            for (int i = 0; i < 40; i++) {
                double th = RND.nextDouble() * Math.PI * 2, ph = Math.acos(2 * RND.nextDouble() - 1), r = 2.2;
                l.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.8F, 0.1F), 2.5F), c.x + r * Math.sin(ph) * Math.cos(th), c.y + r * Math.cos(ph), c.z + r * Math.sin(ph) * Math.sin(th), 1, 0, 0, 0, 0);
            }
            l.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 8, 1.2, 1.2, 1.2, 0.05);
            if (a % 20 == 0)
                for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(c.x - 16, c.y - 30, c.z - 16, c.x + 16, c.y + 8, c.z + 16), y -> UltSkills.valid(p, y))) {
                    if (x.distanceToSqr(c) > 18 * 18) continue;
                    UltSkills.hit(p, x, 6.0F);
                    x.setSecondsOnFire(5);
                }
            return false;
        });
    }

    static void storm(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        if (l.dimension() == Level.OVERWORLD) l.setWeatherParameters(0, 400, true, true);
        ReaperEvents.say(p, "Create Storm (10 s)");
        int[] age = {0};
        UltSkills.TASKS.add(() -> {
            int a = age[0]++;
            if (a >= 200 || !p.isAlive() || p.level() != l) return true;
            if (a % 8 == 0) {
                List<LivingEntity> fs = l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24), x -> UltSkills.valid(p, x));
                for (int k = 0; k < 2 && !fs.isEmpty(); k++) {
                    LivingEntity t = fs.remove(RND.nextInt(fs.size()));
                    bolt(l, t.position());
                    UltSkills.hit(p, t, 8.0F);
                    t.setSecondsOnFire(4);
                }
            }
            return false;
        });
    }

    static void mountain(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 f = UltSkills.flat(p);
        BlockPos base = BlockPos.containing(p.position().add(f.scale(9)));
        List<BlockPos> placed = new ArrayList<>();
        for (int dx = -6; dx <= 6; dx++)
            for (int dz = -6; dz <= 6; dz++) {
                int h = 7 - Math.max(Math.abs(dx), Math.abs(dz));
                for (int y = 0; y < h; y++) {
                    BlockPos pos = base.offset(dx, y, dz);
                    if (UltSkills.replaceable(l, pos)) { l.setBlock(pos, (y == h - 1 ? Blocks.COBBLESTONE : Blocks.STONE).defaultBlockState(), 3); placed.add(pos); }
                }
            }
        for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(base.getX() - 6.5, base.getY() - 1, base.getZ() - 6.5, base.getX() + 7.5, base.getY() + 9, base.getZ() + 7.5), y -> y != p)) {
            int dx = Mth.floor(x.getX()) - base.getX(), dz = Mth.floor(x.getZ()) - base.getZ();
            if (Math.abs(dx) > 6 || Math.abs(dz) > 6) continue;
            double top = base.getY() + 7 - Math.max(Math.abs(dx), Math.abs(dz));
            if (x instanceof ServerPlayer sp) sp.teleportTo(x.getX(), top, x.getZ()); else x.moveTo(x.getX(), top, x.getZ());
            if (UltSkills.valid(p, x)) { UltSkills.hit(p, x, 8.0F); x.setDeltaMovement(0, 0.9, 0); x.hurtMarked = true; }
        }
        l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5, 4, 3, 1, 3, 0);
        l.playSound(null, base, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.0F, 0.5F);
        UltSkills.later(400, () -> {
            for (BlockPos pos : placed) if (l.getBlockState(pos).is(Blocks.STONE) || l.getBlockState(pos).is(Blocks.COBBLESTONE)) l.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        });
        ReaperEvents.say(p, "Create Mountain (20 s)");
    }

    static void life(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        BlockPos c = p.blockPosition();
        for (int i = 0; i < 60; i++)
            BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), l, c.offset(RND.nextInt(21) - 10, RND.nextInt(5) - 2, RND.nextInt(21) - 10), p);
        EntityType<?>[] animals = {EntityType.COW, EntityType.SHEEP, EntityType.PIG, EntityType.CHICKEN, EntityType.COW, EntityType.SHEEP};
        for (int i = 0; i < animals.length; i++) {
            Entity e = animals[i].create(l);
            if (e == null) continue;
            double ang = i * Math.PI / 3;
            e.moveTo(p.getX() + Math.cos(ang) * 4, p.getY(), p.getZ() + Math.sin(ang) * 4, RND.nextFloat() * 360, 0);
            l.addFreshEntity(e);
        }
        for (ServerPlayer sp : l.players())
            if (sp.distanceTo(p) <= 12) {
                sp.heal(20.0F);
                sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 2));
            }
        for (int i = 0; i < 60; i++) {
            double ang = i * Math.PI / 30;
            l.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX() + Math.cos(ang) * 8, p.getY() + 0.5, p.getZ() + Math.sin(ang) * 8, 2, 0.2, 0.6, 0.2, 0);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 2.0F, 0.8F);
        ReaperEvents.say(p, "Create Life");
    }

    // ------------------------------------------------------------------ Creator Menu page 3
    static void dome(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        BlockPos c = p.blockPosition();
        List<BlockPos> placed = new ArrayList<>();
        for (int dx = -9; dx <= 9; dx++)
            for (int dy = -1; dy <= 9; dy++)
                for (int dz = -9; dz <= 9; dz++) {
                    double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (dist < 8.0 || dist > 9.0) continue;
                    BlockPos pos = c.offset(dx, dy, dz);
                    if (UltSkills.replaceable(l, pos)) { l.setBlock(pos, Blocks.GLASS.defaultBlockState(), 3); placed.add(pos); }
                }
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 800, 2));
        l.playSound(null, c, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.0F, 1.2F);
        UltSkills.later(800, () -> { for (BlockPos pos : placed) if (l.getBlockState(pos).is(Blocks.GLASS)) l.setBlock(pos, Blocks.AIR.defaultBlockState(), 3); });
        ReaperEvents.say(p, "Create Dome: a glass sanctuary for 40 s (Resistance III)");
    }

    static void colossus(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        net.minecraft.world.entity.animal.IronGolem g = EntityType.IRON_GOLEM.create(l);
        if (g == null) return;
        Vec3 f = UltSkills.flat(p);
        g.moveTo(p.getX() + f.x * 3, p.getY(), p.getZ() + f.z * 3, p.getYRot(), 0);
        g.setPlayerCreated(true);
        AttributeInstance hp = g.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(300.0);
        g.setHealth(300.0F);
        AttributeInstance dm = g.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dm != null) dm.setBaseValue(30.0);
        g.setGlowingTag(true);
        g.setCustomName(net.minecraft.network.chat.Component.literal("Colossus"));
        g.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 1200, 1));
        l.addFreshEntity(g);
        l.sendParticles(ParticleTypes.END_ROD, g.getX(), g.getY() + 1, g.getZ(), 60, 0.8, 1.5, 0.8, 0.1);
        l.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 2.0F, 0.3F);
        UltSkills.later(1200, () -> { if (g.isAlive()) g.discard(); });
        ReaperEvents.say(p, "Create Colossus: 150 hearts, 30 damage, 60 s");
    }

    /** Encases the enemy you look at in a shell of obsidian for 15 s. build=false only checks that there is a target. */
    static boolean cage(ServerPlayer p, boolean build) {
        ServerLevel l = p.serverLevel();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(25), x -> UltSkills.valid(p, x))) {
            var h = t.getBoundingBox().inflate(0.6).clip(eye, eye.add(look.scale(25)));
            if (h.isPresent() && eye.distanceToSqr(h.get()) < bd) { bd = eye.distanceToSqr(h.get()); best = t; }
        }
        if (best == null) return false;
        if (!build) return true;
        BlockPos c = best.blockPosition();
        List<BlockPos> placed = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++)
            for (int dy = -1; dy <= 3; dy++)
                for (int dz = -2; dz <= 2; dz++) {
                    boolean shell = Math.abs(dx) == 2 || Math.abs(dz) == 2 || dy == -1 || dy == 3;
                    if (!shell) continue;
                    BlockPos pos = c.offset(dx, dy, dz);
                    if (UltSkills.replaceable(l, pos)) { l.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 3); placed.add(pos); }
                }
        l.playSound(null, c, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 2.0F, 0.5F);
        UltSkills.later(300, () -> { for (BlockPos pos : placed) if (l.getBlockState(pos).is(Blocks.OBSIDIAN)) l.setBlock(pos, Blocks.AIR.defaultBlockState(), 3); });
        ReaperEvents.say(p, "Create Cage (15 s)");
        return true;
    }

    static void blessing(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        for (ServerPlayer sp : l.players())
            if (sp.distanceTo(p) <= 15) {
                sp.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1200, 1));
                sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1200, 1));
                sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 1200, 0));
                sp.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 4));
                l.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1, sp.getZ(), 40, 0.5, 1.0, 0.5, 0.1);
            }
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 2.0F, 1.2F);
        ReaperEvents.say(p, "Creator's Blessing: Strength II, Speed II, Regeneration for 60 s");
    }
}

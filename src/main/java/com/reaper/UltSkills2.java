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
    static final String SHADOW = "reaper_shadow";
    private static final Random RND = new Random();
    private static final List<Mob> SHADOWS = new ArrayList<>();

    private record Dead(ResourceKey<Level> dim, EntityType<?> type, Vec3 pos, long time) { }
    private static final List<Dead> DEAD = new ArrayList<>();

    static boolean isShadow(Entity e) { return e.getPersistentData().contains(SHADOW); }

    private static boolean boss(Entity x) {
        return x instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon || x instanceof net.minecraft.world.entity.boss.wither.WitherBoss;
    }

    // ------------------------------------------------------------------ shadows
    private static boolean spawnShadow(ServerPlayer p, ServerLevel l, EntityType<?> type, Vec3 at) {
        Entity en = type.create(l);
        Mob m = en instanceof Mob mm && mm.getAttribute(Attributes.ATTACK_DAMAGE) != null && !boss(en) ? mm : null;
        if (m == null) {
            Entity w = EntityType.WITHER_SKELETON.create(l);
            if (!(w instanceof Mob wm)) return false;
            m = wm;
        }
        final Mob mob = m;
        mob.moveTo(at.x, at.y, at.z, p.getYRot(), 0);
        mob.finalizeSpawn(l, l.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.COMMAND, null, null);
        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(60.0);
        mob.setHealth(60.0F);
        AttributeInstance dm = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dm != null) dm.setBaseValue(Math.max(10.0, dm.getBaseValue()));
        mob.getPersistentData().putString(SHADOW, p.getUUID().toString());
        mob.targetSelector.getAvailableGoals().clear();
        mob.setPersistenceRequired();
        mob.setGlowingTag(true);
        mob.setCustomName(net.minecraft.network.chat.Component.literal("Shadow"));
        mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 70, 0, false, false));
        l.addFreshEntity(mob);
        SHADOWS.add(mob);
        l.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y + 1, at.z, 25, 0.4, 0.8, 0.4, 0.05);
        l.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1, at.z, 25, 0.4, 0.8, 0.4, 0.2);
        int[] age = {0};
        UltSkills.TASKS.add(() -> {
            int a = age[0]++;
            if (!mob.isAlive() || mob.level() != l) { SHADOWS.remove(mob); return true; }
            if (a >= 1200) { // the shadow fades after 60 s
                l.sendParticles(ParticleTypes.SQUID_INK, mob.getX(), mob.getY() + 1, mob.getZ(), 20, 0.3, 0.6, 0.3, 0.05);
                mob.discard();
                SHADOWS.remove(mob);
                return true;
            }
            if (a % 10 != 0) return false;
            ServerPlayer owner = l.getServer() == null ? null : l.getServer().getPlayerList().getPlayer(p.getUUID());
            if (owner == null || !owner.isAlive()) return false;
            if (owner.level() != l) { mob.discard(); SHADOWS.remove(mob); return true; }
            if (mob.distanceToSqr(owner) > 24 * 24) {
                mob.moveTo(owner.getX() + RND.nextDouble() * 2 - 1, owner.getY(), owner.getZ() + RND.nextDouble() * 2 - 1);
                mob.getNavigation().stop();
                mob.setTarget(null);
                return false;
            }
            LivingEntity tgt = owner.getLastHurtMob();
            if (tgt == null || !UltSkills.valid(owner, tgt) || tgt.distanceToSqr(mob) > 32 * 32) tgt = owner.getLastHurtByMob();
            if (tgt == null || !UltSkills.valid(owner, tgt) || tgt.distanceToSqr(mob) > 32 * 32) {
                LivingEntity best = null;
                double bd = Double.MAX_VALUE;
                for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(16), y -> y instanceof Enemy && UltSkills.valid(owner, y))) {
                    double dd = x.distanceToSqr(mob);
                    if (dd < bd) { bd = dd; best = x; }
                }
                tgt = best;
            }
            mob.setTarget(tgt);
            return false;
        });
        return true;
    }

    @SubscribeEvent
    public static void drops(LivingDropsEvent e) { if (isShadow(e.getEntity())) e.setCanceled(true); }

    @SubscribeEvent
    public static void xp(LivingExperienceDropEvent e) { if (isShadow(e.getEntity())) e.setCanceled(true); }

    @SubscribeEvent
    public static void died(LivingDeathEvent e) {
        LivingEntity x = e.getEntity();
        if (x.level().isClientSide || !(x instanceof Mob) || isShadow(x) || boss(x)) return;
        long now = x.level().getGameTime();
        DEAD.add(new Dead(x.level().dimension(), x.getType(), x.position(), now));
        DEAD.removeIf(dd -> now - dd.time() > 300);
        while (DEAD.size() > 60) DEAD.remove(0);
    }

    // ------------------------------------------------------------------ Shadow Monarch skills
    /** Primary: Shadow Army. */
    static void army(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 16)) return;
        SHADOWS.removeIf(m -> !m.isAlive());
        String id = p.getUUID().toString();
        int owned = 0;
        for (Mob m : SHADOWS) if (id.equals(m.getPersistentData().getString(SHADOW))) owned++;
        int n = Math.min(5, 12 - owned);
        if (n <= 0) { ReaperEvents.say(p, "The shadow army is full (12)"); return; }
        if (!ReaperEvents.spend(p, 500)) return;
        Ultimate.cd(p, d, 16, 400);
        ServerLevel l = p.serverLevel();
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        for (int i = 0; i < n; i++) {
            double ang = i * Math.PI * 2 / n;
            spawnShadow(p, l, i == 4 ? EntityType.IRON_GOLEM : EntityType.WITHER_SKELETON, p.position().add(Math.cos(ang) * 2.8, 0, Math.sin(ang) * 2.8));
        }
        l.playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.0F, 1.5F);
        ReaperEvents.say(p, "Shadow Army: arise (60 s)");
    }

    /** Shift+Primary: Time Stop. */
    static void timeStop(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 17) || !ReaperEvents.spend(p, 2000)) return;
        Ultimate.cd(p, d, 17, 2400);
        ServerLevel l = p.serverLevel();
        l.playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 3.0F, 0.5F);
        l.playSound(null, p.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 2.0F, 2.0F);
        ReaperEvents.say(p, "ZA WARUDO: time stops (5 s)");
        List<Mob> aiMobs = new ArrayList<>();
        Map<Projectile, Vec3> proj = new HashMap<>();
        int[] age = {0};
        UltSkills.TASKS.add(() -> {
            int a = age[0]++;
            boolean over = a >= 100 || !p.isAlive() || p.level() != l;
            if (over) {
                for (Mob m : aiMobs) if (m.isAlive()) m.setNoAi(false);
                for (Map.Entry<Projectile, Vec3> en : proj.entrySet()) {
                    Projectile pr = en.getKey();
                    if (pr.isRemoved()) continue;
                    pr.setNoGravity(false);
                    pr.setDeltaMovement(en.getValue());
                    pr.hurtMarked = true;
                }
                l.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 3.0F, 1.5F);
                return true;
            }
            AABB box = p.getBoundingBox().inflate(30);
            for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, box, y -> UltSkills.valid(p, y))) {
                if (x instanceof Mob m) {
                    if (!m.isNoAi() && !aiMobs.contains(m)) { m.setNoAi(true); aiMobs.add(m); }
                    m.setDeltaMovement(Vec3.ZERO);
                } else if (x instanceof ServerPlayer) {
                    x.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 6, 9, false, false));
                    x.addEffect(new MobEffectInstance(MobEffects.JUMP, 6, 128, false, false));
                }
            }
            for (Projectile pr : l.getEntitiesOfClass(Projectile.class, box, y -> true)) {
                if (!proj.containsKey(pr)) { proj.put(pr, pr.getDeltaMovement()); pr.setNoGravity(true); }
                pr.setDeltaMovement(Vec3.ZERO);
                pr.hurtMarked = true;
            }
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 10, 2, false, false));
            if (a % 4 == 0)
                for (int i = 0; i < 24; i++) {
                    double ang = i * Math.PI / 12 + a * 0.05;
                    l.sendParticles(new DustParticleOptions(new Vector3f(0.6F, 0.6F, 0.7F), 1.6F), p.getX() + Math.cos(ang) * 12, p.getY() + 1 + (i % 3), p.getZ() + Math.sin(ang) * 12, 1, 0, 0, 0, 0);
                }
            return false;
        });
    }

    /** Secondary: Phantom Blades. */
    static void blades(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 18)) return;
        ServerLevel l = p.serverLevel();
        if (l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(25), x -> UltSkills.valid(p, x)).isEmpty()) { ReaperEvents.say(p, "No targets"); return; }
        if (!ReaperEvents.spend(p, 1200)) return;
        Ultimate.cd(p, d, 18, 600);
        ReaperEvents.say(p, "Phantom Blades");
        l.playSound(null, p.blockPosition(), SoundEvents.ILLUSIONER_PREPARE_BLINDNESS, SoundSource.PLAYERS, 2.0F, 1.2F);
        int[] age = {0};
        UltSkills.TASKS.add(() -> {
            int a = age[0]++;
            if (!p.isAlive() || p.level() != l) return true;
            if (a < 40) {
                for (int i = 0; i < 16; i++) {
                    double ang = a * 0.25 + i * Math.PI / 8, rad = 2.6 + a * 0.01;
                    Vec3 b = new Vec3(p.getX() + Math.cos(ang) * rad, p.getY() + 1.3 + Math.sin(a * 0.2 + i) * 0.4, p.getZ() + Math.sin(ang) * rad);
                    l.sendParticles(new DustParticleOptions(new Vector3f(0.4F, 0.9F, 1.0F), 1.6F), b.x, b.y, b.z, 2, 0.02, 0.1, 0.02, 0);
                    l.sendParticles(ParticleTypes.END_ROD, b.x, b.y + 0.2, b.z, 1, 0, 0.1, 0, 0);
                }
                return false;
            }
            List<LivingEntity> foes = l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(25), x -> UltSkills.valid(p, x));
            foes.sort((x, y) -> Double.compare(x.distanceToSqr(p), y.distanceToSqr(p)));
            for (int i = 0; i < 16 && !foes.isEmpty(); i++) {
                LivingEntity t = foes.get(i % foes.size());
                double ang = 39 * 0.25 + i * Math.PI / 8;
                Vec3 s = new Vec3(p.getX() + Math.cos(ang) * 3.0, p.getY() + 1.3, p.getZ() + Math.sin(ang) * 3.0);
                Vec3 e = t.position().add(0, t.getBbHeight() / 2, 0);
                for (int k = 0; k <= 10; k++) {
                    Vec3 pt = s.lerp(e, k / 10.0);
                    l.sendParticles(ParticleTypes.CRIT, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
                    l.sendParticles(new DustParticleOptions(new Vector3f(0.4F, 0.9F, 1.0F), 1.3F), pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
                }
                UltSkills.hit(p, t, 10.0F);
                l.sendParticles(ParticleTypes.SWEEP_ATTACK, e.x, e.y, e.z, 1, 0, 0, 0, 0);
            }
            l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 2.0F, 0.6F);
            return true;
        });
    }

    /** Shift+Secondary: Arise. */
    static void arise(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 19)) return;
        ServerLevel l = p.serverLevel();
        long now = l.getGameTime();
        List<Dead> near = new ArrayList<>();
        for (Dead dd : DEAD) if (dd.dim() == l.dimension() && now - dd.time() <= 300 && dd.pos().distanceToSqr(p.position()) <= 400) near.add(dd);
        if (near.isEmpty()) { ReaperEvents.say(p, "Arise: nothing has died nearby"); return; }
        if (!ReaperEvents.spend(p, 600)) return;
        Ultimate.cd(p, d, 19, 600);
        int n = 0;
        for (Dead dd : near) {
            if (n >= 8) break;
            DEAD.remove(dd);
            if (spawnShadow(p, l, dd.type(), dd.pos())) n++;
        }
        l.playSound(null, p.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 2.0F, 0.5F);
        ReaperEvents.say(p, "ARISE: " + n + " shadows");
    }

    // ------------------------------------------------------------------ Creator Menu page 2
    private static void bolt(ServerLevel l, Vec3 at) {
        net.minecraft.world.entity.LightningBolt b = EntityType.LIGHTNING_BOLT.create(l);
        if (b == null) return;
        b.moveTo(at.x, at.y, at.z);
        b.setVisualOnly(true);
        l.addFreshEntity(b);
    }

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
}

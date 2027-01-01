package com.reaper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** The skills of the ultimate form: Creator mode, Destructive / Death mode and the dragon form. */
@Mod.EventBusSubscriber(modid = "reaper")
public final class UltSkills {
    static final Random RND = new Random();
    static final List<BooleanSupplier> TASKS = new ArrayList<>();
    private static final List<Wall> WALLS = new ArrayList<>();
    private static final List<Cloud> CLOUDS = new ArrayList<>();
    private static final BlockState WALL_BLOCK = Blocks.AMETHYST_BLOCK.defaultBlockState();

    private static BlockState wallState() {
        int r = RND.nextInt(6);
        return (r < 4 ? Blocks.AMETHYST_BLOCK : r == 4 ? Blocks.OBSIDIAN : Blocks.CRYING_OBSIDIAN).defaultBlockState();
    }

    private static boolean isWall(BlockState s) { return s.is(Blocks.AMETHYST_BLOCK) || s.is(Blocks.OBSIDIAN) || s.is(Blocks.CRYING_OBSIDIAN); }

    // ------------------------------------------------------------------ helpers
    static void later(int ticks, Runnable r) {
        int[] left = {ticks};
        TASKS.add(() -> { if (--left[0] > 0) return false; r.run(); return true; });
    }

    static boolean valid(ServerPlayer p, LivingEntity x) {
        return x != p && x.isAlive() && !(x instanceof ArmorStand) && !(x instanceof net.minecraft.world.entity.animal.IronGolem g && g.isPlayerCreated())
                && !(x instanceof ServerPlayer sp && (sp.isSpectator() || sp.isCreative()));
    }

    static Vec3 flat(ServerPlayer p) {
        Vec3 look = p.getLookAngle(), f = new Vec3(look.x, 0, look.z);
        return f.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : f.normalize();
    }

    static void hit(ServerPlayer p, LivingEntity t, float dmg) {
        t.invulnerableTime = 0;
        t.hurt(p.damageSources().playerAttack(p), dmg);
    }

    static boolean replaceable(Level l, BlockPos pos) {
        BlockState s = l.getBlockState(pos);
        return s.isAir() || s.canBeReplaced();
    }

    static void restoreFlight(ServerPlayer p) {
        p.getAbilities().setFlyingSpeed(0.05F);
        if (p.isCreative() || p.isSpectator()) { p.onUpdateAbilities(); return; }
        p.getAbilities().mayfly = false;
        p.getAbilities().flying = false;
        p.onUpdateAbilities();
    }

    // ------------------------------------------------------------------ M1: claws (human M1 mode 3 and dragon form)
    static void claw(ServerPlayer p, Ultimate.Data d) {
        if (!d.dragon && d.m1 != 2) return;
        long now = p.level().getGameTime();
        if (d.cd[7] > now) return;
        d.cd[7] = now + 10;
        p.swing(InteractionHand.MAIN_HAND, true);
        ServerLevel l = p.serverLevel();
        Vec3 look = p.getLookAngle(), eye = p.getEyePosition();
        for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(4.2), x -> valid(p, x))) {
            Vec3 to = t.getBoundingBox().getCenter().subtract(eye);
            if (to.length() <= 4.2 && to.normalize().dot(look) > 0.55) {
                hit(p, t, 10.0F); // 5 hearts
                t.push(look.x * 0.5, 0.2, look.z * 0.5);
                t.hurtMarked = true;
            }
        }
        for (int i = -2; i <= 2; i++) {
            Vec3 at = eye.add(look.yRot((float) Math.toRadians(i * 16)).scale(2.6)).add(0, -0.5 - i * 0.05, 0);
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            l.sendParticles(new DustParticleOptions(new Vector3f(0.7F, 0.05F, 0.2F), 1.4F), at.x, at.y, at.z, 4, 0.1, 0.1, 0.1, 0);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2F, 0.6F);
    }

    // ------------------------------------------------------------------ CREATOR: Creator Blocks
    static final class Wall {
        final ServerLevel l; final UUID owner; final Direction dir;
        final List<BlockPos> blocks = new ArrayList<>(); final BlockPos base; final Direction side;
        int age; boolean launched; Vec3 move = Vec3.ZERO, vel; int life; final List<Display.BlockDisplay> shown = new ArrayList<>();
        final Set<UUID> hitSet = new HashSet<>(); AABB box;
        Wall(ServerLevel l, UUID owner, Direction dir, BlockPos base) { this.l = l; this.owner = owner; this.dir = dir; this.base = base; this.side = dir.getClockWise(); }
        boolean has(BlockPos pos) { return !launched && blocks.contains(pos); }
    }

    static void creatorBlocks(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 0) || !ReaperEvents.spend(p, 100)) return;
        Ultimate.cd(p, d, 0, 400);
        Vec3 look = p.getLookAngle();
        Direction dir = Direction.getNearest(look.x, 0, look.z);
        Wall w = new Wall(p.serverLevel(), p.getUUID(), dir, p.blockPosition().relative(dir, 3));
        WALLS.add(w);
        p.swing(InteractionHand.MAIN_HAND, true);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 2.0F, 0.5F);
        p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 0.2, p.getZ(), 40, 1.5, 0.1, 1.5, 0.1);
        ReaperEvents.say(p, "Let there be a wall: hit it to throw it (9 x 10 blocks, 7 hearts)");
    }

    private static void wallTick(Wall w) {
        if (w.launched) return;
        w.age++;
        if (w.age <= 10) { // the wall rises layer by layer
            int h = w.age - 1;
            for (int s = -4; s <= 4; s++) {
                BlockPos pos = w.base.relative(w.side, s).above(h);
                if (replaceable(w.l, pos)) {
                    w.l.setBlock(pos, wallState(), 3);
                    w.blocks.add(pos);
                }
                w.l.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0.02);
            }
        }
        if (w.age > 1200) removeWall(w);
    }

    private static void removeWall(Wall w) {
        for (BlockPos pos : w.blocks) if (isWall(w.l.getBlockState(pos))) w.l.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        w.blocks.clear();
        w.launched = true;
        for (Display.BlockDisplay b : w.shown) b.discard();
        w.shown.clear();
        WALLS.remove(w);
    }

    private static void launch(Wall w, ServerPlayer p) {
        Vec3 look = p.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0, look.z);
        dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(w.dir.getStepX(), 0, w.dir.getStepZ()) : dir.normalize();
        double speed = Ultimate.slow(p) ? 0.5 : 1.0;
        w.vel = dir.scale(speed);
        w.life = (int) (45 / speed);
        double minX = 1e9, minY = 1e9, minZ = 1e9, maxX = -1e9, maxY = -1e9, maxZ = -1e9;
        for (BlockPos pos : w.blocks) {
            BlockState st = w.l.getBlockState(pos);
            if (!isWall(st)) continue;
            w.l.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            Display.BlockDisplay b = EntityType.BLOCK_DISPLAY.create(w.l);
            if (b == null) continue;
            CompoundTag tag = new CompoundTag();
            tag.put("block_state", NbtUtils.writeBlockState(st));
            b.load(tag);
            b.setPos(pos.getX(), pos.getY(), pos.getZ());
            w.l.addFreshEntity(b);
            w.shown.add(b);
            minX = Math.min(minX, pos.getX()); minY = Math.min(minY, pos.getY()); minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX() + 1); maxY = Math.max(maxY, pos.getY() + 1); maxZ = Math.max(maxZ, pos.getZ() + 1);
        }
        w.box = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        w.launched = true;
        w.l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.0F, 1.4F);
    }

    private static void flyTick(Wall w) {
        if (w.shown.isEmpty() || w.life-- <= 0) { removeWall(w); return; }
        w.move = w.move.add(w.vel);
        for (Display.BlockDisplay b : w.shown) b.setPos(b.position().add(w.vel));
        AABB now = w.box.move(w.move);
        MinecraftServer sv = w.l.getServer();
        ServerPlayer owner = sv == null ? null : sv.getPlayerList().getPlayer(w.owner);
        for (LivingEntity t : w.l.getEntitiesOfClass(LivingEntity.class, now.inflate(0.4), x -> x.isAlive() && !x.getUUID().equals(w.owner) && !(x instanceof ArmorStand))) {
            if (!w.hitSet.add(t.getUUID())) continue;
            t.invulnerableTime = 0;
            t.hurt(owner != null ? owner.damageSources().playerAttack(owner) : w.l.damageSources().magic(), 14.0F); // 7 hearts
            t.push(w.vel.x * 1.2, 0.4, w.vel.z * 1.2);
            t.hurtMarked = true;
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
        }
        Vec3 c = now.getCenter().add(w.vel.normalize().scale(1.6));
        int solid = 0;
        for (double y : new double[]{now.minY + 0.5, now.getCenter().y, now.maxY - 0.5})
            if (!w.l.getBlockState(BlockPos.containing(c.x, y, c.z)).isAir()) solid++;
        if (solid >= 2) {
            w.l.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 6, 1.5, 1.5, 1.5, 0);
            for (LivingEntity t : w.l.getEntitiesOfClass(LivingEntity.class, new AABB(c.x - 4, c.y - 4, c.z - 4, c.x + 4, c.y + 4, c.z + 4), x -> x.isAlive() && !x.getUUID().equals(w.owner) && !(x instanceof ArmorStand))) {
                t.invulnerableTime = 0;
                t.hurt(owner != null ? owner.damageSources().playerAttack(owner) : w.l.damageSources().magic(), 6.0F); // impact blast: 3 hearts
            }
            w.l.playSound(null, BlockPos.containing(c), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.0F, 1.0F);
            removeWall(w);
        }
    }

    @SubscribeEvent
    public static void leftClick(PlayerInteractEvent.LeftClickBlock e) {
        if (e.getLevel().isClientSide()) return;
        for (Wall w : new ArrayList<>(WALLS)) {
            if (!w.has(e.getPos())) continue;
            e.setCanceled(true);
            if (e.getEntity() instanceof ServerPlayer p && p.getUUID().equals(w.owner)) launch(w, p);
            return;
        }
    }

    @SubscribeEvent
    public static void breaks(BlockEvent.BreakEvent e) {
        if (e.getPlayer() != null && e.getPlayer().level().dimension() == Ultimate.DOMAIN) { e.setCanceled(true); return; } // nothing breaks in the domain
        for (Wall w : WALLS) if (w.has(e.getPos())) { e.setCanceled(true); return; }
    }

    @SubscribeEvent
    public static void explosion(ExplosionEvent.Detonate e) {
        if (e.getLevel().dimension() == Ultimate.DOMAIN) e.getAffectedBlocks().clear();
    }

    // ------------------------------------------------------------------ CREATOR: Creator Menu (Shift + Primary)
    static void menu(ServerPlayer p, Ultimate.Data d, int n) {
        if (!Ultimate.ready(p, d, 1)) return;
        ServerLevel l = p.serverLevel();
        switch (n) {
            case 1 -> { // bridge
                if (!ReaperEvents.spend(p, 150)) return;
                Direction dir = Direction.getNearest(p.getLookAngle().x, 0, p.getLookAngle().z);
                BlockPos start = p.blockPosition().below();
                List<BlockPos> placed = new ArrayList<>();
                for (int i = 1; i <= 40; i++)
                    for (int s = -1; s <= 1; s++) {
                        BlockPos pos = start.relative(dir, i).relative(dir.getClockWise(), s);
                        if (replaceable(l, pos)) { l.setBlock(pos, WALL_BLOCK, 3); placed.add(pos); }
                    }
                later(600, () -> clear(l, placed));
                ReaperEvents.say(p, "Creator Bridge: 40 blocks (30 s)");
            }
            case 2 -> { // tower
                if (!ReaperEvents.spend(p, 100)) return;
                BlockPos base = p.blockPosition().below();
                List<BlockPos> placed = new ArrayList<>();
                for (int y = 0; y < 30; y++)
                    for (int dx = -1; dx <= 1; dx++)
                        for (int dz = -1; dz <= 1; dz++) {
                            BlockPos pos = base.offset(dx, y, dz);
                            if (replaceable(l, pos)) { l.setBlock(pos, WALL_BLOCK, 3); placed.add(pos); }
                        }
                p.teleportTo(p.getX(), base.getY() + 30.0, p.getZ());
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 1000, 0, false, false));
                later(800, () -> clear(l, placed));
                ReaperEvents.say(p, "Creator Tower (40 s)");
            }
            case 3 -> { // shield
                if (!ReaperEvents.spend(p, 200)) return;
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 9));
                l.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 40, 0.6, 0.9, 0.6, 0.05);
                ReaperEvents.say(p, "Creator Shield: 20 extra hearts for 60 s");
            }
            case 4 -> { // restore
                if (!ReaperEvents.spend(p, 300)) return;
                p.setHealth(p.getMaxHealth());
                List<net.minecraft.world.effect.MobEffect> bad = new ArrayList<>();
                for (MobEffectInstance m : p.getActiveEffects()) if (m.getEffect().getCategory() == MobEffectCategory.HARMFUL) bad.add(m.getEffect());
                for (var m : bad) p.removeEffect(m);
                l.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1, p.getZ(), 30, 0.5, 0.8, 0.5, 0.05);
                ReaperEvents.say(p, "Restore");
            }
            case 5 -> { // sunrise
                if (l.dimension() != Level.OVERWORLD) { ReaperEvents.say(p, "Only in the Overworld"); return; }
                if (!ReaperEvents.spend(p, 400)) return;
                long t = l.getDayTime();
                l.setDayTime(t - t % 24000 + (t % 24000 >= 1000 ? 24000 : 0) + 1000);
                l.setWeatherParameters(12000, 0, false, false);
                ReaperEvents.say(p, "Sunrise");
            }
            case 6 -> { // fortress
                if (!ReaperEvents.spend(p, 250)) return;
                BlockPos c = p.blockPosition();
                List<BlockPos> placed = new ArrayList<>();
                for (int dx = -5; dx <= 5; dx++)
                    for (int dz = -5; dz <= 5; dz++)
                        for (int dy = 0; dy <= 5; dy++) {
                            boolean wall = Math.abs(dx) == 5 || Math.abs(dz) == 5 || dy == 5;
                            if (!wall) continue;
                            BlockPos pos = c.offset(dx, dy, dz);
                            if (replaceable(l, pos)) { l.setBlock(pos, WALL_BLOCK, 3); placed.add(pos); }
                        }
                later(1200, () -> clear(l, placed));
                l.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.0F, 0.4F);
                ReaperEvents.say(p, "Creator Fortress (60 s)");
            }
            case 7 -> { // guards
                if (!ReaperEvents.spend(p, 500)) return;
                for (int i = 0; i < 5; i++) {
                    net.minecraft.world.entity.animal.IronGolem g = EntityType.IRON_GOLEM.create(l);
                    if (g == null) continue;
                    double ang = i * Math.PI * 2 / 5;
                    g.moveTo(p.getX() + Math.cos(ang) * 2.5, p.getY(), p.getZ() + Math.sin(ang) * 2.5, p.getYRot(), 0);
                    g.setPlayerCreated(true);
                    g.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1800, 2));
                    g.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 1800, 1));
                    l.addFreshEntity(g);
                    l.sendParticles(ParticleTypes.END_ROD, g.getX(), g.getY() + 1, g.getZ(), 15, 0.4, 0.8, 0.4, 0.05);
                    later(1800, () -> { if (g.isAlive()) g.discard(); });
                }
                ReaperEvents.say(p, "Creator Guards: five strong golems for 90 s");
            }
            case 8 -> { // feast
                if (!ReaperEvents.spend(p, 100)) return;
                p.getFoodData().setFoodLevel(20);
                p.getFoodData().setSaturation(20.0F);
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, 4));
                ReaperEvents.say(p, "Creator Feast");
            }
            case 9 -> { if (!ReaperEvents.spend(p, 700)) return; UltSkills2.sun(p); }
            case 10 -> { if (!ReaperEvents.spend(p, 800)) return; UltSkills2.storm(p); }
            case 11 -> { if (!ReaperEvents.spend(p, 400)) return; UltSkills2.mountain(p); }
            case 12 -> { if (!ReaperEvents.spend(p, 500)) return; UltSkills2.life(p); }
            case 17 -> { if (!ReaperEvents.spend(p, 500)) return; UltSkills2.dome(p); }
            case 18 -> { if (!ReaperEvents.spend(p, 900)) return; UltSkills2.colossus(p); }
            case 19 -> {
                if (!UltSkills2.cage(p, false)) { ReaperEvents.say(p, "Create Cage: look at an enemy"); return; }
                if (!ReaperEvents.spend(p, 400)) return;
                UltSkills2.cage(p, true);
            }
            case 20 -> { if (!ReaperEvents.spend(p, 400)) return; UltSkills2.blessing(p); }
            case 25, 26, 27, 28, 29 -> { if (!UltSkills3.structure(p, n - 24)) return; }
            case 30 -> { if (!UltSkills3.copy(p)) return; }
            case 31 -> { if (!UltSkills3.paste(p)) return; }
            default -> { return; }
        }
        Ultimate.cd(p, d, 1, n > 8 ? 200 : 100);
        ReaperEvents.sync(p);
    }

    private static void clear(ServerLevel l, List<BlockPos> placed) {
        for (BlockPos pos : placed) if (l.getBlockState(pos).is(WALL_BLOCK.getBlock())) l.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    // ------------------------------------------------------------------ CREATOR: Creation Multiverse (Secondary)
    static void multiverse(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 2) || !ReaperEvents.spend(p, 600)) return;
        Ultimate.cd(p, d, 2, 900);
        p.swing(InteractionHand.MAIN_HAND, true);
        ServerLevel l = p.serverLevel();
        l.playSound(null, p.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.0F, 1.5F);
        ReaperEvents.say(p, "Creation Multiverse: seven worlds open around you");
        float[][] colors = {{1, 0.1F, 0.1F}, {1, 0.55F, 0}, {1, 0.9F, 0.1F}, {0.2F, 1, 0.3F}, {0.2F, 0.7F, 1}, {0.4F, 0.3F, 1}, {0.8F, 0.2F, 1}};
        int[] age = {0};
        TASKS.add(() -> {
            if (!p.isAlive() || p.level() != l) return true;
            if (age[0] > 300) { // finale: the seven worlds collapse
                for (int i = 0; i < 60; i++) {
                    float[] c = colors[i % 7];
                    double ang = i * Math.PI / 30;
                    for (int k = 1; k <= 8; k++) l.sendParticles(new DustParticleOptions(new Vector3f(c[0], c[1], c[2]), 2.0F), p.getX() + Math.cos(ang) * k * 2, p.getY() + 1, p.getZ() + Math.sin(ang) * k * 2, 1, 0, 0.1, 0, 0);
                }
                l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.0F, 0.8F);
                for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(14), x -> valid(p, x))) { hit(p, t, 40.0F); t.setSecondsOnFire(6); }
                return true;
            }
            int a = age[0]++;
            for (int i = 0; i < 7; i++) { // seven orbiting worlds
                double ang = a * 0.12 + i * Math.PI * 2 / 7;
                float[] c = colors[i];
                l.sendParticles(new DustParticleOptions(new Vector3f(c[0], c[1], c[2]), 2.0F), p.getX() + Math.cos(ang) * 2.3, p.getY() + 1.1 + Math.sin(a * 0.1 + i) * 0.7, p.getZ() + Math.sin(ang) * 2.3, 2, 0.05, 0.05, 0.05, 0);
            }
            if (a % Ultimate.slowT(p, 10) == 0) {
                List<LivingEntity> foes = l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16), x -> valid(p, x));
                for (int k = 0; k < 5 && !foes.isEmpty(); k++) {
                    LivingEntity t = foes.remove(RND.nextInt(foes.size()));
                    float[] c = colors[RND.nextInt(7)];
                    for (int y = 0; y < 14; y++)
                        l.sendParticles(new DustParticleOptions(new Vector3f(c[0], c[1], c[2]), 2.2F), t.getX(), t.getY() + y * 0.7, t.getZ(), 2, 0.1, 0.1, 0.1, 0);
                    l.sendParticles(ParticleTypes.END_ROD, t.getX(), t.getY() + 1, t.getZ(), 12, 0.3, 0.5, 0.3, 0.08);
                    hit(p, t, 8.0F); // 4 hearts
                }
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ CREATOR: My Mistake (Shift + Secondary)
    static void mistake(ServerPlayer p, Ultimate.Data d) {
        Ultimate.Snap s = d.hist.peekFirst();
        if (s == null || s.dim() != p.level().dimension()) { ReaperEvents.say(p, "Nothing to undo"); return; }
        if (!Ultimate.ready(p, d, 3) || !ReaperEvents.spend(p, 300)) return;
        Ultimate.cd(p, d, 3, 600);
        ServerLevel l = p.serverLevel();
        l.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 60, 0.4, 0.8, 0.4, 0.2);
        for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8), x -> valid(p, x))) { hit(p, t, 10.0F); t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2)); }
        l.sendParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY() + 1, p.getZ(), 6, 1.5, 0.8, 1.5, 0);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20, 4, false, false));
        p.teleportTo(l, s.x(), s.y(), s.z(), s.yRot(), s.xRot());
        p.setHealth(Math.max(p.getHealth(), s.hp()));
        p.fallDistance = 0;
        List<net.minecraft.world.effect.MobEffect> bad = new ArrayList<>();
        for (MobEffectInstance m : p.getActiveEffects()) if (m.getEffect().getCategory() == MobEffectCategory.HARMFUL) bad.add(m.getEffect());
        for (var m : bad) p.removeEffect(m);
        l.sendParticles(ParticleTypes.REVERSE_PORTAL, s.x(), s.y() + 1, s.z(), 60, 0.4, 0.8, 0.4, 0.2);
        l.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.6F);
        ReaperEvents.say(p, "My Mistake: five seconds undone");
    }

    // ------------------------------------------------------------------ DEATH: Domain Expansion: Infinity Shrine
    static final class Domain {
        net.minecraft.resources.ResourceKey<Level> dim; double x, y, z; float yRot, xRot;
        final List<UUID> pulled = new ArrayList<>();
    }

    static void move(Entity e, ServerLevel dest, double x, double y, double z) {
        if (e instanceof ServerPlayer sp) { sp.teleportTo(dest, x, y, z, sp.getYRot(), sp.getXRot()); return; }
        e.changeDimension(dest, new ITeleporter() {
            @Override
            public Entity placeEntity(Entity entity, ServerLevel cur, ServerLevel dst, float yaw, Function<Boolean, Entity> reposition) {
                Entity r = reposition.apply(false);
                r.moveTo(x, y, z, yaw, 0);
                return r;
            }
        });
    }

    static void domain(ServerPlayer p, Ultimate.Data d) {
        MinecraftServer server = p.server;
        ServerLevel dl = server.getLevel(Ultimate.DOMAIN);
        if (dl == null) { ReaperEvents.say(p, "The domain world is missing"); return; }
        if (p.level().dimension() == Ultimate.DOMAIN) { leaveDomain(p, d, server, dl); return; }
        if (!Ultimate.ready(p, d, 4) || !ReaperEvents.spend(p, 1000)) return;
        Ultimate.cd(p, d, 4, 2400);
        ServerLevel from = p.serverLevel();
        Domain dm = new Domain();
        dm.dim = from.dimension(); dm.x = p.getX(); dm.y = p.getY(); dm.z = p.getZ(); dm.yRot = p.getYRot(); dm.xRot = p.getXRot();
        d.domain = dm;
        List<LivingEntity> near = from.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(10),
                x -> x != p && x.isAlive() && !(x instanceof ArmorStand) && x.distanceToSqr(p) <= 100 && !(x instanceof ServerPlayer sp && sp.isSpectator()));
        from.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 80, 1.5, 1.2, 1.5, 0.05);
        from.playSound(null, p.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.5F, 0.6F);
        p.teleportTo(dl, 0.5, 4.0, 0.5, p.getYRot(), 0);
        buildShrine(dl);
        for (LivingEntity t : near) {
            dm.pulled.add(t.getUUID());
            move(t, dl, 0.5 + (RND.nextDouble() - 0.5) * 8, 4.0, 0.5 + (RND.nextDouble() - 0.5) * 8);
        }
        ReaperEvents.say(p, "Domain Expansion: Infinity Shrine");
    }

    /** The Infinity Shrine: a black shrine with pillars and a crying obsidian roof, built once at z = 14. */
    private static void buildShrine(ServerLevel dl) {
        BlockPos o = new BlockPos(0, 4, 14);
        if (dl.getBlockState(o).is(Blocks.POLISHED_BLACKSTONE_BRICKS)) return;
        BlockState brick = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), pillar = Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
        for (int dx = -7; dx <= 7; dx++) for (int dz = -5; dz <= 5; dz++) dl.setBlock(o.offset(dx, 0, dz), brick, 2);
        for (int dx = -6; dx <= 6; dx++) for (int dz = -4; dz <= 4; dz++) dl.setBlock(o.offset(dx, 1, dz), Blocks.BLACKSTONE.defaultBlockState(), 2);
        for (int sx : new int[]{-5, -2, 2, 5}) for (int sz : new int[]{-3, 3})
            for (int y = 2; y <= 7; y++) dl.setBlock(o.offset(sx, y, sz), pillar, 2);
        for (int dx = -7; dx <= 7; dx++) for (int dz = -5; dz <= 5; dz++) dl.setBlock(o.offset(dx, 8, dz), Blocks.BLACKSTONE.defaultBlockState(), 2);
        for (int dx = -5; dx <= 5; dx++) for (int dz = -3; dz <= 3; dz++) dl.setBlock(o.offset(dx, 9, dz), Blocks.BLACKSTONE.defaultBlockState(), 2);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -1; dz <= 1; dz++) dl.setBlock(o.offset(dx, 10, dz), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
        for (int y = 2; y <= 4; y++) dl.setBlock(o.offset(0, y, 0), Blocks.SOUL_LANTERN.defaultBlockState(), 2);
        dl.setBlock(o.offset(0, 2, 0), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
        dl.setBlock(o.offset(0, 3, 0), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
        dl.setBlock(o.offset(0, 4, 0), Blocks.SOUL_LANTERN.defaultBlockState(), 2);
    }

    private static void leaveDomain(ServerPlayer p, Ultimate.Data d, MinecraftServer server, ServerLevel dl) {
        Domain dm = d.domain;
        ServerLevel back = dm == null ? server.overworld() : server.getLevel(dm.dim);
        if (back == null) back = server.overworld();
        double x = dm != null ? dm.x : back.getSharedSpawnPos().getX() + 0.5, y = dm != null ? dm.y : back.getSharedSpawnPos().getY();
        double z = dm != null ? dm.z : back.getSharedSpawnPos().getZ() + 0.5;
        p.teleportTo(back, x, y, z, dm != null ? dm.yRot : p.getYRot(), dm != null ? dm.xRot : 0);
        if (dm != null)
            for (UUID u : dm.pulled) {
                Entity t = dl.getEntity(u);
                if (t != null && t.isAlive()) move(t, back, x + (RND.nextDouble() - 0.5) * 6, y, z + (RND.nextDouble() - 0.5) * 6);
            }
        d.domain = null;
        ReaperEvents.say(p, "You left the domain");
    }

    private static void trueDamage(LivingEntity e) {
        float hp = e.getHealth() - 1.0F; // half a heart, ignores armor, protection and potions
        if (hp <= 0) e.hurt(e.damageSources().genericKill(), Float.MAX_VALUE);
        else { e.setHealth(hp); e.level().broadcastEntityEvent(e, (byte) 2); }
    }

    private static void domainTick(MinecraftServer server) {
        if (server.getTickCount() % 40 != 0) return;
        ServerLevel dl = server.getLevel(Ultimate.DOMAIN);
        if (dl == null) return;
        boolean on = false;
        for (ServerPlayer sp : dl.players()) { Ultimate.Data dd = Ultimate.data(sp); if (dd != null && dd.dmgOn) on = true; }
        if (!on) return;
        for (ServerPlayer sp : dl.players()) if (Ultimate.DATA.containsKey(sp.getUUID())) sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, false));
        List<LivingEntity> all = new ArrayList<>();
        java.util.Map<UUID, Integer> healed = new java.util.HashMap<>();
        for (Entity en : dl.getAllEntities()) if (en instanceof LivingEntity le && le.isAlive() && !(le instanceof ArmorStand)) all.add(le);
        for (LivingEntity le : all) {
            if (le instanceof ServerPlayer sp && (Ultimate.DATA.containsKey(sp.getUUID()) || sp.isCreative() || sp.isSpectator())) continue;
            trueDamage(le);
            for (ServerPlayer o : dl.players()) // the sovereign of the domain drains life (up to 3 hearts per pulse)
                if (Ultimate.DATA.containsKey(o.getUUID()) && healed.merge(o.getUUID(), 1, Integer::sum) <= 6) o.heal(1.0F);
            dl.sendParticles(ParticleTypes.SWEEP_ATTACK, le.getX(), le.getY() + le.getBbHeight() / 2, le.getZ(), 1, 0.3, 0.3, 0.3, 0);
            dl.playSound(null, le.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.6F, 0.6F);
        }
    }

    // ------------------------------------------------------------------ DEATH: World Destruction (Shift + Primary)
    static void worldDestruction(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 5) || !ReaperEvents.spend(p, 1250)) return;
        Ultimate.cd(p, d, 5, 1200);
        ServerLevel l = p.serverLevel();
        Vec3 f = flat(p), r = new Vec3(-f.z, 0, f.x), o = p.position();
        int sf = Ultimate.slow(p) ? 2 : 1;
        p.swing(InteractionHand.MAIN_HAND, true);
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.5F, 0.7F);
        ReaperEvents.say(p, "World Destruction");
        double[] lines = {-6, -4.5, -3, -1.5, 0, 1.5, 3, 4.5, 6};
        int rayTicks = 12 * sf, waitTicks = 16 * sf;
        int[] age = {0};
        TASKS.add(() -> {
            int a = age[0]++;
            if (a < rayTicks) { // purple rays sweep out to 15 blocks
                double from = 18.0 * a / rayTicks, to = 18.0 * (a + 1) / rayTicks;
                for (double b : lines)
                    for (double x = from; x < to; x += 0.5) {
                        Vec3 at = o.add(f.scale(x)).add(r.scale(b)).add(0, 0.3, 0);
                        l.sendParticles(new DustParticleOptions(new Vector3f(0.6F, 0.1F, 1.0F), 2.2F), at.x, at.y, at.z, 2, 0.1, 0.3, 0.1, 0);
                        l.sendParticles(ParticleTypes.WITCH, at.x, at.y + 0.2, at.z, 1, 0.1, 0.3, 0.1, 0.01);
                    }
                if (a == rayTicks - 1) {
                    l.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.5F, 1.5F);
                    for (LivingEntity t : inRegion(l, p, o, f, r)) hit(p, t, 30.0F); // rays: 15 hearts
                }
                return false;
            }
            if (a < rayTicks + waitTicks) { // the area glows before it blows up
                if (a % 4 == 0)
                    for (double b : lines) {
                        Vec3 at = o.add(f.scale(1 + RND.nextDouble() * 17)).add(r.scale(b + (RND.nextDouble() - 0.5))).add(0, 0.2, 0);
                        l.sendParticles(ParticleTypes.PORTAL, at.x, at.y + 0.5, at.z, 6, 0.4, 0.6, 0.4, 0.3);
                    }
                return false;
            }
            for (LivingEntity t : inRegion(l, p, o, f, r)) { // explosion: 20 hearts, then fire and wither
                hit(p, t, 40.0F);
                t.setSecondsOnFire(8);
                t.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));
            }
            boolean destroy = l.dimension() != Ultimate.DOMAIN;
            for (double x : new double[]{2.5, 5.5, 8.5, 11.5, 14.5, 17.5})
                for (double b : new double[]{-5, -2.5, 0, 2.5, 5}) {
                    Vec3 c = o.add(f.scale(x)).add(r.scale(b)).add(0, 0.5, 0);
                    l.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 2, 0.8, 0.8, 0.8, 0);
                    if (destroy) {
                        BlockPos cp = BlockPos.containing(c);
                        for (int dx = -2; dx <= 2; dx++)
                            for (int dy = -2; dy <= 2; dy++)
                                for (int dz = -2; dz <= 2; dz++) {
                                    if (dx * dx + dy * dy + dz * dz > 6) continue;
                                    BlockPos pos = cp.offset(dx, dy, dz);
                                    BlockState st = l.getBlockState(pos);
                                    if (!st.isAir() && st.getDestroySpeed(l, pos) >= 0) l.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                                }
                    }
                }
            for (int i = 0; i < 5; i++) {
                net.minecraft.world.entity.LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(l);
                if (bolt == null) continue;
                Vec3 bc = o.add(f.scale(3 + i * 3)).add(r.scale(i % 2 == 0 ? 3 : -3));
                bolt.moveTo(bc.x, bc.y, bc.z);
                bolt.setVisualOnly(true);
                l.addFreshEntity(bolt);
            }
            Vec3 mid = o.add(f.scale(9));
            l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, mid.x, mid.y + 1, mid.z, 6, 4, 1, 4, 0);
            l.playSound(null, BlockPos.containing(mid), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4.0F, 0.6F);
            return true;
        });
    }

    private static List<LivingEntity> inRegion(ServerLevel l, ServerPlayer p, Vec3 o, Vec3 f, Vec3 r) {
        return l.getEntitiesOfClass(LivingEntity.class, new AABB(o.x - 21, o.y - 4, o.z - 21, o.x + 21, o.y + 7, o.z + 21), x -> {
            if (!valid(p, x)) return false;
            Vec3 rel = x.getBoundingBox().getCenter().subtract(o);
            double a = rel.dot(f), b = rel.dot(r);
            return a >= -1 && a <= 18 && Math.abs(b) <= 6 && rel.y >= -3 && rel.y <= 6;
        });
    }

    // ------------------------------------------------------------------ DEATH: Dragon Return
    static void startDragon(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 6) || !ReaperEvents.spend(p, 4000)) return;
        Ultimate.cd(p, d, 6, 10000);
        d.dragon = true;
        d.dragonEnd = p.level().getGameTime() + 15 * 60 * 20;
        d.m1 = 0;
        ReaperEvents.setTele(p, false);
        p.getAbilities().mayfly = true;
        p.getAbilities().setFlyingSpeed(0.12F); // a dragon is fast in the air
        p.onUpdateAbilities();
        ServerLevel l = p.serverLevel();
        for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(14), x -> valid(p, x))) { // the roar
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3));
            t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1));
        }
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 3.0F, 0.6F);
        l.sendParticles(ParticleTypes.DRAGON_BREATH, p.getX(), p.getY() + 1, p.getZ(), 120, 1.0, 1.0, 1.0, 0.08);
        ReaperEvents.say(p, "Dragon Return: M1 claws, Primary breath, Shift+Primary tail, Secondary bite, Shift+Secondary human form");
        Ultimate.broadcast(p, d);
    }

    static void endDragon(ServerPlayer p, Ultimate.Data d, String msg) {
        if (!d.dragon) return;
        d.dragon = false;
        restoreFlight(p);
        if (msg != null) ReaperEvents.say(p, msg);
        Ultimate.broadcast(p, d);
        ReaperEvents.sync(p);
    }

    static void dragonKey(ServerPlayer p, Ultimate.Data d, int kind) {
        long now = p.level().getGameTime();
        ServerLevel l = p.serverLevel();
        Vec3 look = p.getLookAngle(), eye = p.getEyePosition();
        switch (kind) {
            case 0 -> { // dragon breath
                if (d.cd[8] > now) return;
                d.cd[8] = now + 40;
                d.jawUntil = now + 30;
                Ultimate.broadcast(p, d);
                l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.PLAYERS, 2.0F, 0.8F);
                int step = Ultimate.slowT(p, 2);
                for (int i = 0; i < 11; i++) {
                    Vec3 pt = eye.add(look.scale(2 + i * 1.1));
                    BlockHitResult r = l.clip(new ClipContext(pt, pt.add(0, -8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                    Vec3 g = r.getType() == HitResult.Type.MISS ? pt : r.getLocation().add(0, 0.1, 0);
                    later(1 + i * step, () -> {
                        Cloud c = new Cloud(l, p.getUUID(), g);
                        CLOUDS.add(c);
                        l.sendParticles(ParticleTypes.DRAGON_BREATH, pt.x, pt.y, pt.z, 8, 0.3, 0.3, 0.3, 0.03);
                    });
                }
            }
            case 1 -> { // tail
                if (d.cd[9] > now) return;
                d.cd[9] = now + 20;
                p.swing(InteractionHand.MAIN_HAND, true);
                Vec3 f = flat(p), c = p.position().add(f.scale(-2.4)).add(0, 1, 0);
                for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, new AABB(c.x - 2.8, c.y - 1.5, c.z - 2.8, c.x + 2.8, c.y + 2, c.z + 2.8), x -> valid(p, x))) {
                    hit(p, t, 8.0F); // 4 hearts
                    t.push(-f.x * 1.3, 0.5, -f.z * 1.3);
                    t.hurtMarked = true;
                }
                l.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 4, 1.2, 0.3, 1.2, 0);
                l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.5F, 0.5F);
            }
            case 2 -> { // bite
                if (d.cd[10] > now) return;
                d.cd[10] = now + 20;
                d.jawUntil = now + 12;
                p.swing(InteractionHand.MAIN_HAND, true);
                Ultimate.broadcast(p, d);
                LivingEntity best = null;
                double bd = Double.MAX_VALUE;
                for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(5), x -> valid(p, x))) {
                    var h = t.getBoundingBox().inflate(0.4).clip(eye, eye.add(look.scale(5)));
                    if (h.isPresent() && eye.distanceToSqr(h.get()) < bd) { bd = eye.distanceToSqr(h.get()); best = t; }
                }
                if (best != null) {
                    hit(p, best, 16.0F); // 8 hearts
                    p.heal(6.0F);
                    l.sendParticles(ParticleTypes.CRIT, best.getX(), best.getY() + best.getBbHeight() / 2, best.getZ(), 20, 0.3, 0.4, 0.3, 0.2);
                }
                l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.5F, 0.5F);
            }
            case 3 -> endDragon(p, d, "You return to the human form");
            default -> { }
        }
    }

    static final class Cloud {
        final ServerLevel l; final UUID owner; final Vec3 pos; int age;
        Cloud(ServerLevel l, UUID owner, Vec3 pos) { this.l = l; this.owner = owner; this.pos = pos; }
    }

    private static boolean cloudTick(Cloud c) {
        if (c.age++ > 100) return true;
        c.l.sendParticles(ParticleTypes.DRAGON_BREATH, c.pos.x, c.pos.y + 0.2, c.pos.z, 3, 0.6, 0.1, 0.6, 0.01);
        if (c.age % 10 == 1) { // every cloud hits on its own, so overlapping clouds stack
            MinecraftServer sv = c.l.getServer();
            ServerPlayer owner = sv == null ? null : sv.getPlayerList().getPlayer(c.owner);
            DamageSource src = owner != null ? owner.damageSources().playerAttack(owner) : c.l.damageSources().magic();
            AABB box = new AABB(c.pos.x - 1.6, c.pos.y - 0.6, c.pos.z - 1.6, c.pos.x + 1.6, c.pos.y + 2.2, c.pos.z + 1.6);
            for (LivingEntity t : c.l.getEntitiesOfClass(LivingEntity.class, box, x -> x.isAlive() && !x.getUUID().equals(c.owner) && !(x instanceof ArmorStand))) {
                t.invulnerableTime = 0;
                t.hurt(src, 10.0F); // 5 hearts per hit
                t.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ VOID SOVEREIGN skills
    static void rift(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 12) || !ReaperEvents.spend(p, 800)) return;
        Ultimate.cd(p, d, 12, 800);
        ServerLevel l = p.serverLevel();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        BlockHitResult r = l.clip(new ClipContext(eye, eye.add(look.scale(14)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 c = r.getType() == HitResult.Type.MISS ? eye.add(look.scale(14)) : r.getLocation().subtract(look.scale(0.8));
        int dur = Ultimate.slowT(p, 160);
        int[] age = {0};
        p.swing(InteractionHand.MAIN_HAND, true);
        l.playSound(null, BlockPos.containing(c), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 2.0F, 0.5F);
        ReaperEvents.say(p, "Void Rift");
        TASKS.add(() -> {
            int a = age[0]++;
            if (a >= dur) {
                l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 3, 1.5, 1.5, 1.5, 0);
                l.playSound(null, BlockPos.containing(c), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4.0F, 0.5F);
                for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(c.x - 10, c.y - 10, c.z - 10, c.x + 10, c.y + 10, c.z + 10), y -> valid(p, y))) hit(p, x, 30.0F);
                return true;
            }
            for (int i = 0; i < 14; i++) {
                double ang = a * 0.3 + i * 0.45, rad = 0.8 + (i % 5) * 0.7;
                l.sendParticles(new DustParticleOptions(new Vector3f(0.05F, 0.0F, 0.12F), 2.2F), c.x + Math.cos(ang) * rad, c.y + Math.sin(a * 0.2 + i) * 0.6, c.z + Math.sin(ang) * rad, 1, 0, 0, 0, 0);
            }
            l.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 6, 0.4, 0.4, 0.4, 0.3);
            for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(c.x - 16, c.y - 16, c.z - 16, c.x + 16, c.y + 16, c.z + 16), y -> valid(p, y))) {
                Vec3 to = c.subtract(x.position().add(0, x.getBbHeight() / 2, 0));
                if (to.length() > 0.6) { x.setDeltaMovement(x.getDeltaMovement().scale(0.6).add(to.normalize().scale(0.5))); x.hurtMarked = true; x.fallDistance = 0; }
                if (a % 10 == 0 && to.length() < 3.5) { hit(p, x, 4.0F); x.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 1)); }
            }
            return false;
        });
    }

    static void shadowStep(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 13) || !ReaperEvents.spend(p, 300)) return;
        Ultimate.cd(p, d, 13, 160);
        ServerLevel l = p.serverLevel();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        BlockHitResult r = l.clip(new ClipContext(eye, eye.add(look.scale(20)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        double dist = r.getType() == HitResult.Type.MISS ? 20 : Math.max(0, eye.distanceTo(r.getLocation()) - 1.0);
        Vec3 from = p.position();
        Vec3 dest = from.add(look.scale(dist));
        while (dist > 0 && !l.noCollision(p, p.getBoundingBox().move(dest.subtract(from)))) { dist -= 1; dest = from.add(look.scale(dist)); }
        Set<UUID> done = new HashSet<>();
        for (double i = 0; i <= dist; i += 1.0) {
            Vec3 pt = from.add(look.scale(i)).add(0, 1, 0);
            l.sendParticles(ParticleTypes.REVERSE_PORTAL, pt.x, pt.y, pt.z, 6, 0.3, 0.6, 0.3, 0.1);
            l.sendParticles(new DustParticleOptions(new Vector3f(0.1F, 0.0F, 0.2F), 2.0F), pt.x, pt.y, pt.z, 4, 0.3, 0.6, 0.3, 0);
            for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(pt.x - 1.5, pt.y - 1.5, pt.z - 1.5, pt.x + 1.5, pt.y + 1.5, pt.z + 1.5), y -> valid(p, y)))
                if (done.add(x.getUUID())) hit(p, x, 8.0F);
        }
        final Vec3 origin = from;
        later(20, () -> { // the shadow you left behind explodes
            l.sendParticles(ParticleTypes.EXPLOSION, origin.x, origin.y + 1, origin.z, 4, 1, 0.6, 1, 0);
            l.sendParticles(ParticleTypes.REVERSE_PORTAL, origin.x, origin.y + 1, origin.z, 40, 0.6, 0.8, 0.6, 0.2);
            l.playSound(null, BlockPos.containing(origin), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.5F, 1.4F);
            for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(origin.x - 3, origin.y - 2, origin.z - 3, origin.x + 3, origin.y + 3, origin.z + 3), y -> valid(p, y))) hit(p, x, 10.0F);
        });
        p.teleportTo(dest.x, dest.y, dest.z);
        for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new AABB(dest.x - 4, dest.y - 2, dest.z - 4, dest.x + 4, dest.y + 3, dest.z + 4), y -> valid(p, y))) hit(p, x, 12.0F);
        l.sendParticles(ParticleTypes.SWEEP_ATTACK, dest.x, dest.y + 1, dest.z, 8, 1.5, 0.5, 1.5, 0);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20, 4, false, false));
        l.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.5F, 0.5F);
        ReaperEvents.say(p, "Shadow Step");
    }

    static void eclipse(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 14) || !ReaperEvents.spend(p, 1500)) return;
        Ultimate.cd(p, d, 14, 1800);
        ServerLevel l = p.serverLevel();
        d.eclipseEnd = l.getGameTime() + 400;
        l.playSound(null, p.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 3.0F, 0.4F);
        ReaperEvents.say(p, "Eclipse: darkness falls (20 s, 40% lifesteal)");
        int[] age = {0};
        TASKS.add(() -> {
            int a = age[0]++;
            if (a >= 400 || !p.isAlive() || p.level() != l) return true;
            for (int i = 0; i < 12; i++)
                l.sendParticles(ParticleTypes.SQUID_INK, p.getX() + (RND.nextDouble() - 0.5) * 24, p.getY() + RND.nextDouble() * 8, p.getZ() + (RND.nextDouble() - 0.5) * 24, 1, 0, -0.1, 0, 0.02);
            if (a % 10 == 0) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 1, false, false));
                for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(20), y -> valid(p, y))) {
                    x.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
                    x.addEffect(x instanceof net.minecraft.world.entity.player.Player ? new MobEffectInstance(MobEffects.DARKNESS, 60, 0) : new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
                }
            }
            if (a % 20 == 5) { // lightning from the dark
                List<LivingEntity> fs = l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(20), y -> valid(p, y));
                if (!fs.isEmpty()) {
                    LivingEntity t = fs.get(RND.nextInt(fs.size()));
                    net.minecraft.world.entity.LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(l);
                    if (bolt != null) { bolt.moveTo(t.getX(), t.getY(), t.getZ()); bolt.setVisualOnly(true); l.addFreshEntity(bolt); }
                    hit(p, t, 4.0F);
                }
            }
            return false;
        });
    }

    /** During the Eclipse the Void Sovereign heals for 40 percent of the damage he deals. */
    /** The Sword of the Seven Worlds: Wither II, lifesteal and an execution under 15 percent health. */
    @SubscribeEvent
    public static void swordHit(LivingHurtEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer sp) || e.getSource().getDirectEntity() != sp) return;
        Ultimate.Data d = Ultimate.data(sp);
        if (d == null || !sp.getMainHandItem().is(Ultimate.weapon(d.form))) return;
        LivingEntity t = e.getEntity();
        sp.heal(e.getAmount() * 0.1F);
        t.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 1));
        boolean boss = t instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon || t instanceof net.minecraft.world.entity.boss.wither.WitherBoss;
        if (!boss && !(t instanceof net.minecraft.world.entity.player.Player) && t.getHealth() - e.getAmount() < t.getMaxHealth() * 0.15F) e.setAmount(t.getHealth() + 1000.0F);
    }

    @SubscribeEvent
    public static void lifesteal(LivingHurtEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer sp)) return;
        Ultimate.Data d = Ultimate.data(sp);
        if (d != null && d.eclipseEnd > sp.level().getGameTime()) sp.heal(e.getAmount() * 0.4F);
    }

    static void reaping(ServerPlayer p, Ultimate.Data d) {
        if (!Ultimate.ready(p, d, 15) || !ReaperEvents.spend(p, 1000)) return;
        Ultimate.cd(p, d, 15, 900);
        ServerLevel l = p.serverLevel();
        p.swing(InteractionHand.MAIN_HAND, true);
        int kills = 0;
        for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(14), y -> valid(p, y) && y.distanceTo(p) <= 14)) {
            boolean boss = x instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon || x instanceof net.minecraft.world.entity.boss.wither.WitherBoss;
            boolean pl = x instanceof net.minecraft.world.entity.player.Player;
            if (!boss && !pl && x.getHealth() < x.getMaxHealth() * 0.40F) { // execution
                x.hurt(x.damageSources().genericKill(), Float.MAX_VALUE);
                kills++;
                p.heal(6.0F);
            } else hit(p, x, boss || pl ? Math.max(10.0F, x.getMaxHealth() * 0.3F) : 20.0F);
        }
        if (kills > 0) ReaperEvents.setSouls(p, ReaperEvents.souls(p) + 50 * kills);
        for (int i = 0; i < 36; i++) {
            double ang = i * Math.PI / 18;
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, p.getX() + Math.cos(ang) * 6, p.getY() + 1, p.getZ() + Math.sin(ang) * 6, 1, 0, 0, 0, 0);
            l.sendParticles(ParticleTypes.SOUL, p.getX() + Math.cos(ang) * 3, p.getY() + 0.5, p.getZ() + Math.sin(ang) * 3, 2, 0.1, 0.3, 0.1, 0.05);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 2.0F, 0.6F);
        ReaperEvents.say(p, "Reaping Strike" + (kills > 0 ? ": " + kills + " executed (+" + 50 * kills + " souls)" : ""));
    }

    // ------------------------------------------------------------------ server tick
    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        for (BooleanSupplier t : new ArrayList<>(TASKS)) {
            boolean done;
            try { done = t.getAsBoolean(); } catch (RuntimeException ex) { done = true; }
            if (done) TASKS.remove(t);
        }
        for (Wall w : new ArrayList<>(WALLS)) { if (w.launched) flyTick(w); else wallTick(w); }
        for (Cloud c : new ArrayList<>(CLOUDS)) if (cloudTick(c)) CLOUDS.remove(c);
        if (e.getServer() != null) domainTick(e.getServer());
    }
}

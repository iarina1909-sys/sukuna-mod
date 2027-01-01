package com.reaper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Permanent structures and blueprints (Creator Menu page 4) and the World Menu of the WORLD mode. */
public final class UltSkills3 {
    private static final Random RND = new Random();
    private record Blk(int dx, int dy, int dz, BlockState state) { }
    private static final Map<UUID, List<Blk>> BLUEPRINT = new HashMap<>();

    private static void put(ServerLevel l, BlockPos pos, BlockState s) { if (UltSkills.replaceable(l, pos)) l.setBlock(pos, s, 2); }

    private static void force(ServerLevel l, BlockPos pos, BlockState s) {
        BlockState c = l.getBlockState(pos);
        if (c.getDestroySpeed(l, pos) >= 0 && !c.hasBlockEntity()) l.setBlock(pos, s, 2);
    }

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private static BlockPos target(ServerPlayer p, double dist) {
        Vec3 eye = p.getEyePosition();
        BlockHitResult r = p.serverLevel().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(dist)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        return r.getType() == HitResult.Type.MISS ? null : r.getBlockPos();
    }

    private static BlockState bricks() {
        int r = RND.nextInt(6);
        return (r == 0 ? Blocks.MOSSY_STONE_BRICKS : r == 1 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
    }

    // ------------------------------------------------------------------ structures
    static boolean structure(ServerPlayer p, int n) {
        int[] cost = {0, 300, 800, 500, 600, 200};
        if (!ReaperEvents.spend(p, cost[n])) return false;
        ServerLevel l = p.serverLevel();
        Vec3 f = UltSkills.flat(p);
        Direction toward = Direction.getNearest(f.x, 0, f.z).getOpposite();
        Direction side = toward.getClockWise();
        int dist = switch (n) { case 2 -> 17; case 3 -> 16; case 4 -> 20; case 5 -> 0; default -> 7; };
        BlockPos o = BlockPos.containing(p.position().add(f.scale(dist)));
        int y0 = o.getY();
        switch (n) {
            case 1 -> {
                for (int dx = -3; dx <= 3; dx++)
                    for (int dz = -3; dz <= 3; dz++) {
                        force(l, o.offset(dx, -1, dz), Blocks.SPRUCE_PLANKS.defaultBlockState());
                        boolean edge = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                        for (int dy = 0; dy <= 3; dy++) {
                            BlockPos pos = o.offset(dx, dy, dz);
                            if (edge) {
                                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                                boolean window = (dy == 1 || dy == 2) && (dx == 0 || dz == 0);
                                force(l, pos, corner ? Blocks.OAK_LOG.defaultBlockState() : window ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
                            } else force(l, pos, AIR);
                        }
                    }
                for (int k = 0; k < 4; k++)
                    for (int dx = -(4 - k); dx <= 4 - k; dx++)
                        for (int dz = -(4 - k); dz <= 4 - k; dz++) force(l, o.offset(dx, 4 + k, dz), Blocks.DARK_OAK_PLANKS.defaultBlockState());
                BlockPos door = o.relative(toward, 3);
                l.setBlock(door, AIR, 2);
                l.setBlock(door.above(), AIR, 2);
                put(l, o.offset(0, 0, 0), Blocks.LANTERN.defaultBlockState());
                put(l, o.offset(2, 0, 2), Blocks.CRAFTING_TABLE.defaultBlockState());
                put(l, o.offset(-2, 0, 2), Blocks.FURNACE.defaultBlockState());
                ReaperEvents.say(p, "Creator House");
            }
            case 2 -> {
                for (int dx = -10; dx <= 10; dx++)
                    for (int dz = -10; dz <= 10; dz++) {
                        force(l, o.offset(dx, -1, dz), Blocks.COBBLESTONE.defaultBlockState());
                        boolean edge = Math.abs(dx) == 10 || Math.abs(dz) == 10;
                        for (int dy = 0; dy <= 8; dy++) {
                            BlockPos pos = o.offset(dx, dy, dz);
                            if (edge && dy <= 6) force(l, pos, bricks());
                            else if (edge && dy == 7 && (dx + dz) % 2 == 0) force(l, pos, bricks());
                            else if (dy <= 8) force(l, pos, AIR);
                        }
                    }
                for (int sx = -10; sx <= 10; sx += 20)
                    for (int sz = -10; sz <= 10; sz += 20)
                        for (int dx = -2; dx <= 2; dx++)
                            for (int dz = -2; dz <= 2; dz++) {
                                boolean ring = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                                for (int dy = 0; dy <= 12; dy++) {
                                    BlockPos pos = o.offset(sx + dx, dy, sz + dz);
                                    if (ring && dy <= 10) force(l, pos, bricks());
                                    else if (ring && dy == 11 && (dx + dz) % 2 == 0) force(l, pos, bricks());
                                    else if (!ring && dy == 6) force(l, pos, Blocks.OAK_PLANKS.defaultBlockState());
                                    else force(l, pos, AIR);
                                }
                            }
                BlockPos gate = o.relative(toward, 10);
                for (int w = -1; w <= 1; w++) for (int dy = 0; dy <= 3; dy++) l.setBlock(gate.relative(side, w).above(dy), AIR, 2);
                for (int w : new int[]{-2, 2}) for (int dy = 0; dy <= 3; dy++) force(l, gate.relative(side, w).above(dy), Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                put(l, o, Blocks.LANTERN.defaultBlockState());
                ReaperEvents.say(p, "Creator Castle");
            }
            case 3 -> {
                for (int k = 0; k <= 10; k++) {
                    int h = 10 - k;
                    for (int dx = -h; dx <= h; dx++)
                        for (int dz = -h; dz <= h; dz++)
                            force(l, o.offset(dx, k, dz), k == 10 ? Blocks.GOLD_BLOCK.defaultBlockState() : k % 3 == 0 ? Blocks.CUT_SANDSTONE.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState());
                }
                for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) force(l, o.offset(dx, -1, dz), Blocks.SANDSTONE.defaultBlockState());
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 0; dy <= 3; dy++) l.setBlock(o.offset(dx, dy, dz), AIR, 2);
                for (int t = 2; t <= 10; t++) for (int dy = 0; dy <= 1; dy++) l.setBlock(o.relative(toward, t).above(dy), AIR, 2);
                l.setBlock(o.offset(0, 0, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 2);
                l.setBlock(o.offset(0, 1, 0), Blocks.LANTERN.defaultBlockState(), 2);
                ReaperEvents.say(p, "Creator Pyramid");
            }
            case 4 -> {
                for (int dx = -16; dx <= 16; dx++)
                    for (int dz = -16; dz <= 16; dz++) {
                        double d = Math.sqrt(dx * dx + dz * dz);
                        if (d > 16.5) continue;
                        if (d <= 13) {
                            force(l, o.offset(dx, -1, dz), Blocks.SMOOTH_STONE.defaultBlockState());
                            for (int dy = 0; dy <= 8; dy++) force(l, o.offset(dx, dy, dz), AIR);
                        } else if (d <= 14.5) {
                            for (int dy = 0; dy <= 4; dy++) force(l, o.offset(dx, dy, dz), bricks());
                        } else {
                            int hgt = d <= 15.5 ? 3 : 1;
                            for (int dy = 0; dy <= hgt; dy++) force(l, o.offset(dx, dy, dz), Blocks.STONE_BRICK_SLAB.defaultBlockState().is(Blocks.AIR) ? bricks() : bricks());
                        }
                    }
                BlockPos gate = o.relative(toward, 14);
                for (int w = -1; w <= 1; w++) for (int dy = 0; dy <= 3; dy++) for (int t = -1; t <= 1; t++) l.setBlock(gate.relative(side, w).relative(toward, t).above(dy), AIR, 2);
                ReaperEvents.say(p, "Creator Arena");
            }
            default -> {
                BlockPos c = p.blockPosition();
                int top = 0;
                for (int i = 0; i < 120; i++) {
                    double ang = i * Math.PI / 14;
                    int y = i / 3;
                    top = y;
                    for (double r = 2.0; r <= 4.0; r += 0.5) {
                        BlockPos pos = c.offset((int) Math.round(Math.cos(ang) * r), y, (int) Math.round(Math.sin(ang) * r));
                        force(l, pos, bricks());
                    }
                }
                for (int y = 0; y <= top; y++) force(l, c.offset(0, y, 0), Blocks.STONE_BRICKS.defaultBlockState());
                for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) if (dx * dx + dz * dz <= 16) force(l, c.offset(dx, top + 1, dz), Blocks.STONE_BRICKS.defaultBlockState());
                p.teleportTo(p.getX(), c.getY() + 1.0, p.getZ());
                ReaperEvents.say(p, "Creator Stairs");
            }
        }
        l.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 2.0F, 0.4F);
        l.sendParticles(ParticleTypes.END_ROD, o.getX() + 0.5, o.getY() + 2, o.getZ() + 0.5, 80, 3, 2, 3, 0.1);
        return true;
    }

    // ------------------------------------------------------------------ blueprints
    static boolean copy(ServerPlayer p) {
        BlockPos h = target(p, 40);
        if (h == null) { ReaperEvents.say(p, "Blueprint: look at a block"); return false; }
        if (!ReaperEvents.spend(p, 100)) return false;
        ServerLevel l = p.serverLevel();
        List<Blk> list = new ArrayList<>();
        for (int dx = -5; dx <= 5; dx++)
            for (int dy = 1; dy <= 11; dy++)
                for (int dz = -5; dz <= 5; dz++) {
                    BlockState s = l.getBlockState(h.offset(dx, dy, dz));
                    if (s.isAir() || s.hasBlockEntity() || s.getDestroySpeed(l, h) < 0) continue;
                    list.add(new Blk(dx, dy, dz, s));
                }
        BLUEPRINT.put(p.getUUID(), list);
        l.sendParticles(ParticleTypes.ENCHANT, h.getX() + 0.5, h.getY() + 3, h.getZ() + 0.5, 100, 3, 3, 3, 0.5);
        ReaperEvents.say(p, "Blueprint copied: " + list.size() + " blocks");
        return true;
    }

    static boolean paste(ServerPlayer p) {
        List<Blk> list = BLUEPRINT.get(p.getUUID());
        if (list == null || list.isEmpty()) { ReaperEvents.say(p, "Blueprint: nothing copied yet"); return false; }
        BlockPos h = target(p, 40);
        if (h == null) { ReaperEvents.say(p, "Blueprint: look at a block"); return false; }
        if (!ReaperEvents.spend(p, 300)) return false;
        ServerLevel l = p.serverLevel();
        for (Blk b : list) put(l, h.offset(b.dx(), b.dy(), b.dz()), b.state());
        l.sendParticles(ParticleTypes.END_ROD, h.getX() + 0.5, h.getY() + 3, h.getZ() + 0.5, 100, 3, 3, 3, 0.1);
        l.playSound(null, h, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 2.0F, 0.6F);
        ReaperEvents.say(p, "Blueprint built: " + list.size() + " blocks");
        return true;
    }

    // ------------------------------------------------------------------ World Menu (WORLD mode, middle mouse)
    static void worldMenu(ServerPlayer p, Ultimate.Data d, int n) {
        if (n < 1 || n > 8 || !Ultimate.ready(p, d, 20)) return;
        ServerLevel l = p.serverLevel();
        boolean over = l.dimension() == Level.OVERWORLD;
        switch (n) {
            case 1 -> { if (!over) { ReaperEvents.say(p, "Overworld only"); return; } if (!ReaperEvents.spend(p, 100)) return; l.setWeatherParameters(12000, 0, false, false); ReaperEvents.say(p, "Clear sky"); }
            case 2 -> { if (!over) { ReaperEvents.say(p, "Overworld only"); return; } if (!ReaperEvents.spend(p, 200)) return; l.setWeatherParameters(0, 6000, true, true); ReaperEvents.say(p, "Thunderstorm"); }
            case 3 -> {
                if (!over) { ReaperEvents.say(p, "Overworld only"); return; }
                if (!ReaperEvents.spend(p, 100)) return;
                long t = l.getDayTime();
                l.setDayTime(t - t % 24000 + (t % 24000 >= 1000 ? 24000 : 0) + 1000);
                ReaperEvents.say(p, "Day");
            }
            case 4 -> {
                if (!over) { ReaperEvents.say(p, "Overworld only"); return; }
                if (!ReaperEvents.spend(p, 100)) return;
                long t = l.getDayTime();
                l.setDayTime(t - t % 24000 + (t % 24000 >= 13000 ? 24000 : 0) + 13000);
                ReaperEvents.say(p, "Night");
            }
            case 5 -> {
                if (!ReaperEvents.spend(p, 600)) return;
                BlockPos c = p.blockPosition();
                for (int dx = -10; dx <= 10; dx++)
                    for (int dz = -10; dz <= 10; dz++) {
                        for (int dy = 0; dy <= 14; dy++) force(l, c.offset(dx, dy, dz), AIR);
                        for (int dy = -6; dy <= -1; dy++) put(l, c.offset(dx, dy, dz), dy == -1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState());
                    }
                l.sendParticles(ParticleTypes.CLOUD, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 200, 8, 0.3, 8, 0.1);
                ReaperEvents.say(p, "Flatten");
            }
            case 6 -> {
                if (!ReaperEvents.spend(p, 800)) return;
                BlockPos c = p.blockPosition().above(25);
                for (int dx = -8; dx <= 8; dx++)
                    for (int dz = -8; dz <= 8; dz++) {
                        double dd = Math.sqrt(dx * dx + dz * dz);
                        if (dd > 8) continue;
                        int depth = (int) (6 * (1 - dd / 8)) + 1;
                        for (int k = 0; k <= depth; k++)
                            force(l, c.offset(dx, -k, dz), k == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : k <= 2 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState());
                    }
                BlockPos sap = c.above();
                l.setBlock(sap, Blocks.OAK_SAPLING.defaultBlockState(), 2);
                for (int i = 0; i < 6; i++) BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), l, sap, p);
                l.setBlock(c.offset(3, 1, 0), Blocks.TALL_GRASS.defaultBlockState(), 2);
                l.sendParticles(ParticleTypes.END_ROD, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 150, 6, 2, 6, 0.1);
                ReaperEvents.say(p, "A new island floats 25 blocks above you");
            }
            case 7 -> {
                if (!ReaperEvents.spend(p, 500)) return;
                Vec3 f = UltSkills.flat(p);
                BlockPos c = BlockPos.containing(p.position().add(f.scale(9))).below();
                for (int dx = -7; dx <= 7; dx++)
                    for (int dy = -7; dy <= 0; dy++)
                        for (int dz = -7; dz <= 7; dz++) {
                            if (dx * dx + dy * dy + dz * dz > 49) continue;
                            force(l, c.offset(dx, dy, dz), Blocks.WATER.defaultBlockState());
                        }
                l.sendParticles(ParticleTypes.SPLASH, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 200, 5, 0.5, 5, 0.1);
                ReaperEvents.say(p, "A lake appears");
            }
            default -> {
                BlockPos h = target(p, 40);
                if (h == null) { ReaperEvents.say(p, "Erase: look at a block"); return; }
                if (!ReaperEvents.spend(p, 400)) return;
                for (int dx = -6; dx <= 6; dx++)
                    for (int dy = -6; dy <= 6; dy++)
                        for (int dz = -6; dz <= 6; dz++)
                            if (dx * dx + dy * dy + dz * dz <= 36) force(l, h.offset(dx, dy, dz), AIR);
                l.sendParticles(ParticleTypes.REVERSE_PORTAL, h.getX() + 0.5, h.getY() + 0.5, h.getZ() + 0.5, 200, 3, 3, 3, 0.3);
                l.playSound(null, h, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 2.0F, 0.5F);
                ReaperEvents.say(p, "Erased");
            }
        }
        Ultimate.cd(p, d, 20, 100);
        ReaperEvents.sync(p);
    }

    // ------------------------------------------------------------------ World Menu page 2
    private static int groundY(ServerLevel l, int x, int z, int baseY) {
        for (int y = baseY + 12; y >= baseY - 16; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState s = l.getBlockState(pos);
            if (s.isAir() || !s.getFluidState().isEmpty() || s.canBeReplaced() || s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.tags.BlockTags.LOGS)) continue;
            return y;
        }
        return Integer.MIN_VALUE;
    }

    private static void transmute(ServerPlayer p, int type) {
        ServerLevel l = p.serverLevel();
        BlockPos c = p.blockPosition();
        for (int dx = -12; dx <= 12; dx++)
            for (int dz = -12; dz <= 12; dz++) {
                if (dx * dx + dz * dz > 144) continue;
                int x = c.getX() + dx, z = c.getZ() + dz;
                int gy = groundY(l, x, z, c.getY());
                if (gy == Integer.MIN_VALUE) continue;
                BlockPos top = new BlockPos(x, gy, z);
                switch (type) {
                    case 4 -> { force(l, top, Blocks.SAND.defaultBlockState()); force(l, top.below(), Blocks.SAND.defaultBlockState()); force(l, top.below(2), Blocks.SANDSTONE.defaultBlockState()); if (RND.nextInt(60) == 0) put(l, top.above(), Blocks.DEAD_BUSH.defaultBlockState()); }
                    case 5 -> { force(l, top, Blocks.SNOW_BLOCK.defaultBlockState()); force(l, top.below(), Blocks.DIRT.defaultBlockState()); }
                    case 6 -> {
                        force(l, top, RND.nextInt(12) == 0 ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.NETHERRACK.defaultBlockState());
                        force(l, top.below(), Blocks.NETHERRACK.defaultBlockState());
                        force(l, top.below(2), Blocks.NETHERRACK.defaultBlockState());
                        if (RND.nextInt(25) == 0) put(l, top.above(), Blocks.FIRE.defaultBlockState());
                    }
                    default -> { force(l, top, Blocks.GRASS_BLOCK.defaultBlockState()); force(l, top.below(), Blocks.DIRT.defaultBlockState()); force(l, top.below(2), Blocks.DIRT.defaultBlockState()); if (RND.nextInt(6) == 0) put(l, top.above(), Blocks.GRASS.defaultBlockState()); else if (RND.nextInt(40) == 0) put(l, top.above(), Blocks.POPPY.defaultBlockState()); }
                }
            }
        l.sendParticles(type == 6 ? ParticleTypes.LAVA : type == 5 ? ParticleTypes.SNOWFLAKE : ParticleTypes.CLOUD, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 300, 10, 1, 10, 0.1);
    }

    static void worldMenu2(ServerPlayer p, Ultimate.Data d, int n) {
        if (n < 1 || n > 8 || !Ultimate.ready(p, d, 20)) return;
        ServerLevel l = p.serverLevel();
        BlockPos c = p.blockPosition();
        Vec3 f = UltSkills.flat(p);
        switch (n) {
            case 1 -> {
                if (!ReaperEvents.spend(p, 700)) return;
                BlockPos o = BlockPos.containing(p.position().add(f.scale(15)));
                for (int dx = -14; dx <= 14; dx++)
                    for (int dz = -14; dz <= 14; dz++) {
                        double dd = Math.sqrt(dx * dx + dz * dz);
                        if (dd > 14) continue;
                        int h = (int) (16 * (1 - dd / 14)) + RND.nextInt(2);
                        for (int y = 0; y < h; y++)
                            put(l, o.offset(dx, y, dz), y == h - 1 ? (h >= 11 ? Blocks.SNOW_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState() : Blocks.STONE.defaultBlockState());
                    }
                l.playSound(null, o, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.0F, 0.5F);
                l.sendParticles(ParticleTypes.CLOUD, o.getX() + 0.5, o.getY() + 2, o.getZ() + 0.5, 300, 8, 3, 8, 0.1);
                ReaperEvents.say(p, "A mountain rises");
            }
            case 2 -> {
                if (!ReaperEvents.spend(p, 500)) return;
                Blocks.class.getName();
                net.minecraft.world.level.block.Block[] saps = {Blocks.OAK_SAPLING, Blocks.BIRCH_SAPLING, Blocks.SPRUCE_SAPLING};
                for (int i = 0; i < 18; i++) {
                    int x = c.getX() + RND.nextInt(21) - 10, z = c.getZ() + RND.nextInt(21) - 10;
                    int gy = groundY(l, x, z, c.getY());
                    if (gy == Integer.MIN_VALUE) continue;
                    BlockPos g = new BlockPos(x, gy, z), s = g.above();
                    if (!l.getBlockState(g).is(net.minecraft.tags.BlockTags.DIRT) || !UltSkills.replaceable(l, s)) continue;
                    l.setBlock(s, saps[RND.nextInt(3)].defaultBlockState(), 2);
                    for (int k = 0; k < 8; k++) BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), l, s, p);
                }
                for (int i = 0; i < 60; i++) BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), l, c.offset(RND.nextInt(21) - 10, RND.nextInt(5) - 2, RND.nextInt(21) - 10), p);
                l.sendParticles(ParticleTypes.HAPPY_VILLAGER, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 200, 9, 2, 9, 0.1);
                ReaperEvents.say(p, "A forest grows");
            }
            case 3 -> {
                if (!ReaperEvents.spend(p, 600)) return;
                l.playSound(null, c, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4.0F, 0.4F);
                for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(15), y -> UltSkills.valid(p, y))) {
                    UltSkills.hit(p, x, 15.0F);
                    x.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                    x.setDeltaMovement(0, 0.7, 0);
                    x.hurtMarked = true;
                }
                for (int i = 0; i < 90; i++) {
                    double ang = i * Math.PI / 45;
                    for (int r = 2; r <= 15; r += 3) l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()), p.getX() + Math.cos(ang) * r, p.getY() + 0.3, p.getZ() + Math.sin(ang) * r, 3, 0.2, 0.3, 0.2, 0.2);
                }
                ReaperEvents.say(p, "Earthquake");
            }
            case 4, 5, 6, 7 -> {
                if (!ReaperEvents.spend(p, 400)) return;
                transmute(p, n);
                ReaperEvents.say(p, n == 4 ? "The land turns to desert" : n == 5 ? "The land freezes" : n == 6 ? "The land turns to hell" : "The land turns green");
            }
            default -> {
                BlockPos h = target(p, 60);
                BlockPos t = h != null ? h : BlockPos.containing(p.position().add(f.scale(25)));
                if (!ReaperEvents.spend(p, 1000)) return;
                ReaperEvents.say(p, "Meteor");
                for (int y = 40; y >= 0; y -= 2) l.sendParticles(ParticleTypes.FLAME, t.getX() + 0.5 + y * 0.3, t.getY() + y, t.getZ() + 0.5, 6, 0.4, 0.4, 0.4, 0.02);
                l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 3.0F, 0.5F);
                UltSkills.later(25, () -> {
                    for (int dx = -5; dx <= 5; dx++) for (int dy = -5; dy <= 5; dy++) for (int dz = -5; dz <= 5; dz++) {
                        double dd = dx * dx + dy * dy + dz * dz;
                        if (dd <= 25) force(l, t.offset(dx, dy, dz), AIR);
                        else if (dd <= 36 && dy <= 0) force(l, t.offset(dx, dy, dz), RND.nextInt(3) == 0 ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.OBSIDIAN.defaultBlockState());
                    }
                    l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, t.getX() + 0.5, t.getY() + 1, t.getZ() + 0.5, 6, 3, 1, 3, 0);
                    l.playSound(null, t, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 5.0F, 0.5F);
                    for (LivingEntity x : l.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(t).inflate(9), y -> UltSkills.valid(p, y))) {
                        UltSkills.hit(p, x, 40.0F);
                        x.setSecondsOnFire(8);
                    }
                });
            }
        }
        Ultimate.cd(p, d, 20, 100);
        ReaperEvents.sync(p);
    }
}

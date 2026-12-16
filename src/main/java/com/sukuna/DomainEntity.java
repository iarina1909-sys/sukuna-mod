package com.sukuna;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/** Only a visual: the Malevolent Shrine that rises from the ground while the domain is active. */
public class DomainEntity extends Entity {
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(DomainEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SIZE = SynchedEntityData.defineId(DomainEntity.class, EntityDataSerializers.INT);

    public DomainEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override protected void defineSynchedData() {
        entityData.define(LIFE, 100);
        entityData.define(SIZE, 10);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) { }
    @Override protected void addAdditionalSaveData(CompoundTag tag) { }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override public boolean shouldRenderAtSqrDistance(double d) { return true; }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount >= entityData.get(LIFE)) discard();
    }

    public int life() { return entityData.get(LIFE); }
    public int size() { return entityData.get(SIZE); }

    static void spawn(ServerLevel l, Vec3 at, float yaw, int half, int life) {
        DomainEntity e = SukunaMod.DOMAIN.get().create(l);
        if (e == null) return;
        e.moveTo(at.x, at.y, at.z, yaw, 0);
        e.entityData.set(LIFE, Math.max(20, life));
        e.entityData.set(SIZE, half);
        l.addFreshEntity(e);
        l.playSound(null, e.blockPosition(), SoundEvents.WARDEN_EMERGE, SoundSource.PLAYERS, 3F, 0.6F);
    }
}

package com.kokushiboeyes;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

@Mod("kokushiboorigin")
public class SixEyesMod {
    record State(int entity, boolean kokushibo, boolean monster, boolean tentacle) { }
    record Attack(boolean sneak) { }
    record Toggle() { }
    record Skill(int id) { }
    record Lash(int entity, int target, int tentacle) { }

    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("kokushiboeyes", "main"), () -> "2", "2"::equals, "2"::equals);

    public SixEyesMod() {
        CHANNEL.messageBuilder(State.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeVarInt(m.entity()); b.writeBoolean(m.kokushibo()); b.writeBoolean(m.monster()); b.writeBoolean(m.tentacle()); })
                .decoder(b -> new State(b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readBoolean()))
                .consumerMainThread((State m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> MonsterRender.onState(m.entity(), m.kokushibo(), m.monster(), m.tentacle())))
                .add();
        CHANNEL.messageBuilder(Lash.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeVarInt(m.entity()); b.writeVarInt(m.target()); b.writeVarInt(m.tentacle()); })
                .decoder(b -> new Lash(b.readVarInt(), b.readVarInt(), b.readVarInt()))
                .consumerMainThread((Lash m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> MonsterRender.onLash(m.entity(), m.target(), m.tentacle())))
                .add();
        CHANNEL.messageBuilder(Attack.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> b.writeBoolean(m.sneak()))
                .decoder(b -> new Attack(b.readBoolean()))
                .consumerMainThread((Attack m, Supplier<NetworkEvent.Context> c) -> {
                    ServerPlayer p = c.get().getSender();
                    if (p != null) MonsterForm.attack(p, m.sneak());
                }).add();
        CHANNEL.messageBuilder(Toggle.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> { })
                .decoder(b -> new Toggle())
                .consumerMainThread((Toggle m, Supplier<NetworkEvent.Context> c) -> {
                    ServerPlayer p = c.get().getSender();
                    if (p != null) MonsterForm.toggle(p);
                }).add();
        CHANNEL.messageBuilder(Skill.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> b.writeVarInt(m.id()))
                .decoder(b -> new Skill(b.readVarInt()))
                .consumerMainThread((Skill m, Supplier<NetworkEvent.Context> c) -> {
                    ServerPlayer p = c.get().getSender();
                    if (p != null) MonsterForm.skill(p, m.id());
                }).add();
        MinecraftForge.EVENT_BUS.addListener(this::tick);
    }

    static void sendState(ServerPlayer p, boolean koku, boolean monster) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new State(p.getId(), koku, monster, MonsterForm.TENT.contains(p.getUUID())));
    }

    static void sendLash(ServerPlayer p, int target, int tentacle) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new Lash(p.getId(), target, tentacle));
    }

    /** Origins stores the chosen origin in the player's capability data, so no dependency is needed. */
    private void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        MonsterForm.tick(p);
        if (p.tickCount % 40 != 0) return;
        String data = p.saveWithoutId(new CompoundTag()).getCompound("ForgeCaps").toString();
        boolean koku = data.contains("moon:kokushibo");
        if (koku) MonsterForm.KOKU.add(p.getUUID()); else MonsterForm.KOKU.remove(p.getUUID());
        sendState(p, koku, MonsterForm.MONSTER.contains(p.getUUID()));
    }
}

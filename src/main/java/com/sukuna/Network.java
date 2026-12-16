package com.sukuna;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public final class Network {
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            SukunaMod.rl("main"), () -> "1", "1"::equals, "1"::equals);

    public record Key(int action, boolean shift) { }
    public record Anim(int entity, int anim) { }
    public record State(int entity, boolean active, boolean melee, boolean trueForm, int energy, int ash,
                        int incantation, int fingers, String cooldowns) { }

    static void register() {
        CHANNEL.messageBuilder(Key.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> { b.writeVarInt(m.action()); b.writeBoolean(m.shift()); })
                .decoder(b -> new Key(b.readVarInt(), b.readBoolean()))
                .consumerMainThread((Key m, Supplier<NetworkEvent.Context> c) -> {
                    ServerPlayer p = c.get().getSender();
                    if (p != null) Abilities.handle(p, m.action(), m.shift());
                }).add();
        CHANNEL.messageBuilder(State.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Network::writeState)
                .decoder(Network::readState)
                .consumerMainThread((State m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.sukuna.client.ClientState.accept(m)))
                .add();
        CHANNEL.messageBuilder(Anim.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeVarInt(m.entity()); b.writeVarInt(m.anim()); })
                .decoder(b -> new Anim(b.readVarInt(), b.readVarInt()))
                .consumerMainThread((Anim m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.sukuna.client.ClientState.animate(m)))
                .add();
    }

    private static void writeState(State m, FriendlyByteBuf b) {
        b.writeVarInt(m.entity());
        b.writeBoolean(m.active()); b.writeBoolean(m.melee()); b.writeBoolean(m.trueForm());
        b.writeVarInt(m.energy()); b.writeVarInt(m.ash()); b.writeVarInt(m.incantation()); b.writeVarInt(m.fingers());
        b.writeUtf(m.cooldowns());
    }

    private static State readState(FriendlyByteBuf b) {
        return new State(b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readBoolean(),
                b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf());
    }

    static void sync(ServerPlayer p) {
        if (p.connection == null) return;
        String[][] skills = {{"dismantle", "Dismantle"}, {"cleave", "Cleave"}, {"scale", "Scale"}, {"recoil", "Recoil"},
                {"meteor", "Twin meteor"}, {"maxdismantle", "Max dismantle"}, {"strongcleave", "Strong cleave"},
                {"domain", "Domain"}, {"huga", "Fūga"}, {"kick", "Kick"}, {"barrage", "Barrage"}, {"grab", "Grab"},
                {"punch", "Serious punch"}, {"flashkick", "Black flash kick"}, {"flash", "Black flash"}, {"incant", "Incantation"}};
        StringBuilder cd = new StringBuilder();
        long fl = SukunaData.tag(p).getLong("flashUntil") - p.level().getGameTime();
        if (fl > 0) cd.append("§cBlack flash активний: ").append(fl / 20 + 1).append('\n');
        for (String[] s : skills) {
            long left = SukunaData.cooldownLeft(p, s[0]);
            if (left > 0) cd.append(s[1]).append(": ").append(left / 20 + 1).append('\n');
        }
        State s = new State(p.getId(), SukunaData.isActive(p), SukunaData.melee(p), SukunaData.trueForm(p),
                SukunaData.energy(p), SukunaData.ash(p), SukunaData.incantation(p), SukunaData.fingers(p), cd.toString());
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), s);
    }

    static void anim(ServerPlayer p, int id) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new Anim(p.getId(), id));
    }
}

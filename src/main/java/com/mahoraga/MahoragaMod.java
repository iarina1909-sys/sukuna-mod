package com.mahoraga;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.UUID;
import java.util.function.Supplier;

@Mod("mahoraga")
public class MahoragaMod {
    public record UKey(int kind) { }
    public record State(boolean active, int c0, int c1, int c2, int kinds, int turns) { }
    public record Wheel(UUID id, int turns) { }

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("mahoraga", "main"), () -> "1", "1"::equals, "1"::equals);

    public MahoragaMod() {
        CHANNEL.messageBuilder(UKey.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> b.writeVarInt(m.kind()))
                .decoder(b -> new UKey(b.readVarInt()))
                .consumerMainThread((UKey m, Supplier<NetworkEvent.Context> c) -> {
                    var p = c.get().getSender();
                    if (p != null) MahoragaEvents.key(p, m.kind());
                }).add();
        CHANNEL.messageBuilder(State.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeBoolean(m.active()); b.writeVarInt(m.c0()); b.writeVarInt(m.c1()); b.writeVarInt(m.c2()); b.writeVarInt(m.kinds()); b.writeVarInt(m.turns()); })
                .decoder(b -> new State(b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()))
                .consumerMainThread((State m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> MahoragaClient.accept(m)))
                .add();
        CHANNEL.messageBuilder(Wheel.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeUUID(m.id()); b.writeVarInt(m.turns()); })
                .decoder(b -> new Wheel(b.readUUID(), b.readVarInt()))
                .consumerMainThread((Wheel m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> MahoragaClient.accept(m)))
                .add();
        MahoragaItems.register(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus());
    }
}

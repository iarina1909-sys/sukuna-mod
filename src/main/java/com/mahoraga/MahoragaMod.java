package com.mahoraga;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

@Mod("mahoraga")
public class MahoragaMod {
    public record UKey(int kind) { }
    public record State(boolean active, int form, int mode, int c0, int c1, int c2, int c3, int kinds, List<String> names, List<Integer> pcts) { }
    public record Wheel(UUID id, int turns, int form) { }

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
                .encoder((m, b) -> { b.writeBoolean(m.active()); b.writeVarInt(m.form()); b.writeVarInt(m.mode());
                    b.writeVarInt(m.c0()); b.writeVarInt(m.c1()); b.writeVarInt(m.c2()); b.writeVarInt(m.c3()); b.writeVarInt(m.kinds());
                    b.writeVarInt(m.names().size());
                    for (int i = 0; i < m.names().size(); i++) { b.writeUtf(m.names().get(i)); b.writeVarInt(m.pcts().get(i)); } })
                .decoder(b -> {
                    boolean a = b.readBoolean();
                    int f = b.readVarInt(), md = b.readVarInt(), c0 = b.readVarInt(), c1 = b.readVarInt(), c2 = b.readVarInt(), c3 = b.readVarInt(), k = b.readVarInt();
                    int n = b.readVarInt();
                    List<String> names = new ArrayList<>();
                    List<Integer> pcts = new ArrayList<>();
                    for (int i = 0; i < n; i++) { names.add(b.readUtf()); pcts.add(b.readVarInt()); }
                    return new State(a, f, md, c0, c1, c2, c3, k, names, pcts);
                })
                .consumerMainThread((State m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> MahoragaClient.accept(m)))
                .add();
        CHANNEL.messageBuilder(Wheel.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeUUID(m.id()); b.writeVarInt(m.turns()); b.writeVarInt(m.form()); })
                .decoder(b -> new Wheel(b.readUUID(), b.readVarInt(), b.readVarInt()))
                .consumerMainThread((Wheel m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> MahoragaClient.accept(m)))
                .add();
        MahoragaItems.register(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus());
    }
}

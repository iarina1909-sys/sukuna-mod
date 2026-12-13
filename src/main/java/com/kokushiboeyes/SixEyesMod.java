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
    record State(boolean kokushibo) { }

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("kokushiboeyes", "main"), () -> "1", "1"::equals, "1"::equals);

    public SixEyesMod() {
        CHANNEL.messageBuilder(State.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> b.writeBoolean(m.kokushibo()))
                .decoder(b -> new State(b.readBoolean()))
                .consumerMainThread((State m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SixEyesView.active = m.kokushibo()))
                .add();
        MinecraftForge.EVENT_BUS.addListener(this::tick);
    }

    /** Origins stores the chosen origin in the player's capability data, so no dependency is needed. */
    private void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.tickCount % 40 != 0) return;
        String data = p.saveWithoutId(new CompoundTag()).getCompound("ForgeCaps").toString();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new State(data.contains("moon:kokushibo")));
    }
}

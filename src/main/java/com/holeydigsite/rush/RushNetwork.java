package com.holeydigsite.rush;

import com.holeydigsite.HoleyDigsite;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Tells clients how long the Gold Rush still runs (0 = none) so the Ledger can show a countdown. */
@EventBusSubscriber(modid = HoleyDigsite.MODID)
public final class RushNetwork {
    private RushNetwork() {}

    public record StatePayload(long remainingMillis) implements CustomPacketPayload {
        public static final Type<StatePayload> TYPE = new Type<>(HoleyDigsite.id("gold_rush_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StatePayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, StatePayload::remainingMillis,
                StatePayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(StatePayload.TYPE, StatePayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.holeydigsite.client.RushClient.set(payload.remainingMillis());
            }
        }));
    }

    public static void send(ServerPlayer player, long remainingMillis) {
        if (player.connection == null || !player.connection.hasChannel(StatePayload.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new StatePayload(remainingMillis));
    }
}

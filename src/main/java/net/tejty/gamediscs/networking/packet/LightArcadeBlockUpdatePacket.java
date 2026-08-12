package net.tejty.gamediscs.networking.packet;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tejty.gamediscs.GameDiscsMod;
import net.tejty.gamediscs.block.entity.LightArcadeBlockEntity;
import org.jetbrains.annotations.NotNull;

public record LightArcadeBlockUpdatePacket(BlockPos machinePos, String game, int score, boolean gameEnded)
        implements CustomPacketPayload {
    public static final Type<LightArcadeBlockUpdatePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(GameDiscsMod.MOD_ID, "light_arcade_update")
    );

    public static final StreamCodec<FriendlyByteBuf, LightArcadeBlockUpdatePacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LightArcadeBlockUpdatePacket::machinePos,
            ByteBufCodecs.STRING_UTF8, LightArcadeBlockUpdatePacket::game,
            ByteBufCodecs.INT, LightArcadeBlockUpdatePacket::score,
            ByteBufCodecs.BOOL, LightArcadeBlockUpdatePacket::gameEnded,
            LightArcadeBlockUpdatePacket::new
    );

    public static void handle(LightArcadeBlockUpdatePacket payload, @NotNull IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            ServerLevel level = player.serverLevel();

            if (!level.isLoaded(payload.machinePos())) {
                return;
            }

            if (!(level.getBlockEntity(payload.machinePos()) instanceof LightArcadeBlockEntity arcade)) {
                return;
            }

            if (payload.gameEnded()) {
                arcade.settleGame(player, payload.game(), payload.score());
            } else {
                arcade.updatePendingScore(payload.score());
            }
        });
    }

    @Override
    public @NotNull Type<LightArcadeBlockUpdatePacket> type() {
        return TYPE;
    }
}

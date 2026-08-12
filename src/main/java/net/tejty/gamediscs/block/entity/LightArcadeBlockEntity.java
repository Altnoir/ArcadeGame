package net.tejty.gamediscs.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tejty.gamediscs.GameDiscsMod;
import net.tejty.gamediscs.block.BlockEntityRegistry;
import net.tejty.gamediscs.item.custom.GameDiscItem;
import net.tejty.gamediscs.networking.packet.LightArcadeSyncPacket;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class LightArcadeBlockEntity extends net.minecraft.world.level.block.entity.BlockEntity {
    private static final ResourceLocation REWARD_LOOT_TABLE =
            ResourceLocation.fromNamespaceAndPath(GameDiscsMod.MOD_ID, "arcade_reward");

    private final ItemStackHandler inventory = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final Map<UUID, Map<String, Integer>> bestScores = new HashMap<>();
    private int pendingScore;

    public LightArcadeBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntityRegistry.LIGHT_ARCADE.get(), pos, state);
    }

    public boolean hasCartridge() {
        return !getCartridge().isEmpty();
    }

    public ItemStack getCartridge() {
        return inventory.getStackInSlot(0);
    }

    public boolean insertCartridge(ItemStack stack) {
        if (hasCartridge() || stack.isEmpty() || !(stack.getItem() instanceof GameDiscItem)) {
            return false;
        }

        ItemStack cartridge = stack.copy();
        cartridge.setCount(1);
        inventory.setStackInSlot(0, cartridge);
        setChanged();
        return true;
    }

    public ItemStack ejectCartridge() {
        ItemStack cartridge = getCartridge();
        inventory.setStackInSlot(0, ItemStack.EMPTY);
        setChanged();
        return cartridge;
    }

    public int getBestScore(UUID player, String game) {
        return bestScores.getOrDefault(player, Map.of()).getOrDefault(game, 0);
    }

    public void updatePendingScore(int score) {
        pendingScore = Math.max(0, score);
        setChanged();
    }

    public int getPendingScore() {
        return pendingScore;
    }

    public void settleGame(ServerPlayer player, String game, int score) {
        pendingScore = Math.max(0, score);

        Map<String, Integer> playerScores = bestScores.computeIfAbsent(player.getUUID(), ignored -> new HashMap<>());
        playerScores.merge(game, pendingScore, Math::max);

        int rewardCount = pendingScore / 5;
        pendingScore = 0;
        setChanged();

        if (rewardCount > 0) {
            spawnRewards(player, rewardCount);
        }

        syncToClients();
    }

    private void spawnRewards(ServerPlayer player, int rewardCount) {
        ServerLevel level = player.serverLevel();
        ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, REWARD_LOOT_TABLE);
        LootTable lootTable = level.getServer().reloadableRegistries().getLootTable(key);

        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(getBlockPos()))
                .withParameter(LootContextParams.THIS_ENTITY, player)
                .create(LootContextParamSets.CHEST);

        BlockPos spawnPos = getBlockPos().below();
        for (int i = 0; i < rewardCount; i++) {
            for (ItemStack stack : lootTable.getRandomItems(params)) {
                if (stack.isEmpty()) {
                    continue;
                }

                ItemEntity item = new ItemEntity(
                        level,
                        spawnPos.getX() + 0.5,
                        spawnPos.getY() + 0.2,
                        spawnPos.getZ() + 0.5,
                        stack
                );
                item.setDeltaMovement(
                        level.random.nextGaussian() * 0.05,
                        0.2,
                        level.random.nextGaussian() * 0.05
                );
                item.setPickUpDelay(10);
                level.addFreshEntity(item);
            }
        }
    }

    public void syncToClients() {
        if (level instanceof ServerLevel serverLevel) {
            PacketDistributor.sendToPlayersTrackingChunk(
                    serverLevel,
                    new ChunkPos(getBlockPos()),
                    new LightArcadeSyncPacket(getBlockPos(), saveWithoutMetadata(serverLevel.registryAccess()))
            );
        }
    }

    public void applyClientData(CompoundTag tag, HolderLookup.Provider registries) {
        loadAdditional(tag, registries);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("cartridge", inventory.serializeNBT(registries));
        tag.putInt("pending_score", pendingScore);

        CompoundTag scores = new CompoundTag();
        for (Map.Entry<UUID, Map<String, Integer>> playerEntry : bestScores.entrySet()) {
            CompoundTag playerScores = new CompoundTag();
            playerEntry.getValue().forEach((game, score) -> playerScores.putInt(game, score));
            scores.put(playerEntry.getKey().toString(), playerScores);
        }
        tag.put("best_scores", scores);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("cartridge")) {
            inventory.deserializeNBT(registries, tag.getCompound("cartridge"));
        }

        pendingScore = tag.getInt("pending_score");
        bestScores.clear();

        CompoundTag scores = tag.getCompound("best_scores");
        for (String playerId : scores.getAllKeys()) {
            CompoundTag playerScores = scores.getCompound(playerId);
            Map<String, Integer> scoresByGame = new HashMap<>();
            for (String game : playerScores.getAllKeys()) {
                scoresByGame.put(game, playerScores.getInt(game));
            }
            bestScores.put(UUID.fromString(playerId), scoresByGame);
        }
    }
}

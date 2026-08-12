package net.tejty.gamediscs.block;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.tejty.gamediscs.GameDiscsMod;
import net.tejty.gamediscs.block.entity.LightArcadeBlockEntity;

import java.util.function.Supplier;

public class BlockEntityRegistry {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, GameDiscsMod.MOD_ID);

    public static final Supplier<BlockEntityType<LightArcadeBlockEntity>> LIGHT_ARCADE =
            BLOCK_ENTITY_TYPES.register("light_arcade", () -> BlockEntityType.Builder.of(
                    LightArcadeBlockEntity::new,
                    BlockRegistry.LIGHT_ARCADE.get()
            ).build(null));

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITY_TYPES.register(eventBus);
    }
}

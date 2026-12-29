package com.wooddiamond.factory;

import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.util.ActionResultType;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockRayTraceResult;
import net.minecraft.world.World;

public class StationBlock extends FacingBlock {
    private final String description;

    public StationBlock(Properties properties, String description) {
        super(properties);
        this.description = description;
    }

    @Override
    public ActionResultType use(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockRayTraceResult hit) {
        if (!world.isClientSide && player instanceof ServerPlayerEntity) {
            Texts.tell(player, description);
            Plant plant = Plant.find(((ServerPlayerEntity) player).getServer());
            if (plant != null) Texts.tell(player, "Состояние: " + plant.data.engine.status.title
                    + ", заданий в работе: " + plant.data.engine.jobs.size());
        }
        return ActionResultType.SUCCESS;
    }
}

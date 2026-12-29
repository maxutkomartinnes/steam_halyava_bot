package com.wooddiamond.factory;

import com.wooddiamond.factory.net.Network;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.util.ActionResultType;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockRayTraceResult;
import net.minecraft.world.World;

public class ComputerBlock extends FacingBlock {
    public ComputerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public ActionResultType use(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockRayTraceResult hit) {
        if (!world.isClientSide && player instanceof ServerPlayerEntity) {
            ServerPlayerEntity serverPlayer = (ServerPlayerEntity) player;
            Plant plant = Plant.find(serverPlayer.getServer());
            if (plant == null) Texts.tell(player, "Завод ещё не построен: /wooddiamond build");
            else if (!plant.isAdmin(serverPlayer)) Texts.tell(player, "Доступ к компьютеру есть только у директора.");
            else Network.openComputer(serverPlayer, plant, pos);
        }
        return ActionResultType.SUCCESS;
    }
}

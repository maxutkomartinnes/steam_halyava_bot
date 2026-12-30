package com.wooddiamond.factory;

import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.util.ActionResultType;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockRayTraceResult;
import net.minecraft.world.World;

/** Кнопка заказа фуры. */
public class DeliveryBlock extends FacingBlock {
    public DeliveryBlock(Properties properties) {
        super(properties);
    }

    @Override
    public ActionResultType use(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockRayTraceResult hit) {
        if (!world.isClientSide && player instanceof ServerPlayerEntity) {
            ServerPlayerEntity serverPlayer = (ServerPlayerEntity) player;
            Plant plant = Plant.find(serverPlayer.getServer());
            if (plant == null) Texts.tell(player, "Завод ещё не построен.");
            else if (!plant.isAdmin(serverPlayer)) Texts.tell(player, "Заказывать фуру может только директор.");
            else {
                String error = Delivery.order(plant, 1);
                Texts.tell(player, error == null ? "Фура выехала к складу." : error);
            }
        }
        return ActionResultType.SUCCESS;
    }
}

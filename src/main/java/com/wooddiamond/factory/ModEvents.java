package com.wooddiamond.factory;

import com.wooddiamond.factory.core.Blueprint;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.entity.merchant.villager.VillagerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.util.ActionResultType;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class ModEvents {
    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        ModCommands.register(event.getDispatcher());
    }

    /** Блоки фуры нельзя добывать, иначе это бесплатный бетон. */
    @SubscribeEvent
    public static void truck(BlockEvent.BreakEvent event) {
        if (!(event.getWorld() instanceof ServerWorld)) return;
        Plant plant = Plant.find(((ServerWorld) event.getWorld()).getServer());
        if (plant == null || plant.world != event.getWorld()) return;
        long pos = event.getPos().asLong();
        for (long truck : plant.data.truckBlocks) if (truck == pos) event.setCanceled(true);
    }

    /** С жителями-сотрудниками нельзя торговать. */
    @SubscribeEvent
    public static void worker(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof VillagerEntity && ((VillagerEntity) event.getTarget()).isNoAi()
                && event.getTarget().getCustomName() != null && event.getTarget().isInvulnerable()) {
            if (!event.getWorld().isClientSide) Texts.tell(event.getPlayer(), "Я на смене: " + event.getTarget().getCustomName().getString());
            event.setCanceled(true);
            event.setCancellationResult(ActionResultType.SUCCESS);
        }
    }

    /** Директор проходит в защищённые двери без пароля (пустой рукой, не приседая). */
    @SubscribeEvent
    public static void directorDoor(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getPlayer() instanceof ServerPlayerEntity) || event.getHand() != Hand.MAIN_HAND) return;
        ServerPlayerEntity player = (ServerPlayerEntity) event.getPlayer();
        if (player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) return;
        Plant plant = Plant.find(player.getServer());
        if (plant == null || plant.world != event.getWorld() || !player.getUUID().equals(plant.data.director)) return;
        for (Blueprint.Pos door : plant.blueprint().securityDoors) {
            BlockPos lower = plant.toWorld(door);
            if (!event.getPos().equals(lower) && !event.getPos().equals(lower.above())) continue;
            toggleDoor(plant.world, lower);
            event.setCanceled(true);
            event.setCancellationResult(ActionResultType.SUCCESS);
        }
    }

    static void toggleDoor(ServerWorld world, BlockPos lower) {
        BlockState bottom = world.getBlockState(lower);
        BlockState top = world.getBlockState(lower.above());
        if (!(bottom.getBlock() instanceof DoorBlock) || !(top.getBlock() instanceof DoorBlock)) return;
        boolean open = !bottom.getValue(DoorBlock.OPEN);
        world.setBlock(lower, bottom.setValue(DoorBlock.OPEN, open), 2 | 16);
        world.setBlock(lower.above(), top.setValue(DoorBlock.OPEN, open), 2 | 16);
        world.levelEvent(null, open ? 1005 : 1011, lower, 0);
    }

    private ModEvents() {}
}

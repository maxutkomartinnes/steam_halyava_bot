package com.wooddiamond.factory;

import com.wooddiamond.factory.core.Blueprint;
import com.wooddiamond.factory.core.Truck;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.tileentity.ChestTileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Фура с сырьём. Всё состояние в PlantData, поэтому переживает перезаход. */
public final class Delivery {
    /** @return текст ошибки или null. */
    public static String order(Plant plant, int loads) {
        PlantData data = plant.data;
        if (data.truckTick >= 0) return "Фура уже в пути.";
        if (!plant.isLoaded()) return "Подойдите ближе к заводу: чанки не загружены.";
        int free = 0;
        for (ChestTileEntity chest : plant.intake())
            for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).isEmpty()) free++;
        if (free < loads * 5) return "В сундуках приёмки мало места: нужно " + loads * 5 + " свободных слотов.";
        data.cargoPlanks = loads * Truck.PLANKS_PER_LOAD;
        data.cargoSticks = loads * Truck.STICKS_PER_LOAD;
        data.truckTick = 0;
        data.setDirty();
        draw(plant, Truck.headX(0));
        return null;
    }

    static void tick(Plant plant) {
        PlantData data = plant.data;
        if (data.truckTick == Truck.UNLOAD_TICK && data.cargoPlanks + data.cargoSticks > 0) {
            data.cargoPlanks = unload(plant, Items.OAK_PLANKS, data.cargoPlanks);
            data.cargoSticks = unload(plant, Items.STICK, data.cargoSticks);
            data.setDirty();
            // Не всё влезло: фура ждёт, груз не пропадает.
            if (data.cargoPlanks + data.cargoSticks > 0) return;
            ServerPlayerEntity director = plant.world.getServer().getPlayerList().getPlayer(data.director);
            if (director != null) Texts.tell(director, "Фура разгружена: сырьё в сундуках приёмки.");
        }
        data.truckTick++;
        if (data.truckTick >= Truck.TOTAL) {
            erase(plant);
            data.truckTick = -1;
        } else if (data.truckTick % Truck.STEP == 0) {
            draw(plant, Truck.headX(data.truckTick));
        }
        data.setDirty();
    }

    /** @return сколько не поместилось. */
    private static int unload(Plant plant, Item item, int amount) {
        for (ChestTileEntity chest : plant.intake()) {
            while (amount > 0) {
                int size = Math.min(64, amount);
                ItemStack rest = ItemHandlerHelper.insertItemStacked(new InvWrapper(chest), new ItemStack(item, size), false);
                int inserted = size - rest.getCount();
                if (inserted == 0) break;
                amount -= inserted;
                chest.setChanged();
            }
        }
        return amount;
    }

    private static boolean loaded(Plant plant, BlockPos pos) {
        return plant.world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    static void erase(Plant plant) {
        for (long key : plant.data.truckBlocks) {
            BlockPos pos = BlockPos.of(key);
            Block block = plant.world.getBlockState(pos).getBlock();
            if (block == Blocks.BLACK_CONCRETE || block == Blocks.GRAY_CONCRETE || block == Blocks.BLUE_CONCRETE
                    || block == Blocks.WHITE_CONCRETE || block == Blocks.GLASS)
                plant.world.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        plant.data.truckBlocks = new long[0];
    }

    /** Ставит блоки только в воздух и не замуровывает тех, кто стоит на дороге. */
    private static void draw(Plant plant, int headX) {
        erase(plant);
        List<Long> placed = new ArrayList<>();
        for (Map.Entry<Blueprint.Pos, String> cell : Truck.cells(headX).entrySet()) {
            BlockPos pos = plant.toWorld(cell.getKey());
            if (!loaded(plant, pos) || !plant.world.getBlockState(pos).isAir()) continue;
            if (!plant.world.getEntitiesOfClass(LivingEntity.class, new AxisAlignedBB(pos)).isEmpty()) continue;
            Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(cell.getValue()));
            plant.world.setBlock(pos, block.defaultBlockState(), 2 | 16);
            placed.add(pos.asLong());
        }
        plant.data.truckBlocks = placed.stream().mapToLong(Long::longValue).toArray();
    }

    private Delivery() {}
}

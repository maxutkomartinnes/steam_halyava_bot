package com.wooddiamond.factory;

import net.minecraft.tileentity.ITickableTileEntity;
import net.minecraft.tileentity.TileEntity;

/**
 * Двигатель производства. Тикает только вместе со своим чанком, поэтому
 * никаких фоновых циклов нет: чанк выгружен — производство стоит.
 */
public class ControllerTile extends TileEntity implements ITickableTileEntity {
    public ControllerTile() {
        super(ModRegistry.CONTROLLER_TILE.get());
    }

    @Override
    public void tick() {
        if (level == null || level.isClientSide) return;
        Plant plant = Plant.find(level.getServer());
        // Копия пульта в другом месте не должна ускорять производство.
        if (plant == null || plant.world != level || !plant.controllerPos().equals(worldPosition)) return;
        plant.tick(level.random);
    }
}

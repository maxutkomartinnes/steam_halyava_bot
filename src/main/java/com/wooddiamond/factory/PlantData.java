package com.wooddiamond.factory;

import com.wooddiamond.factory.core.Blueprint;
import com.wooddiamond.factory.core.ProductionEngine;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.ListNBT;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.storage.WorldSavedData;

import java.util.UUID;

/** Всё состояние предприятия. Один завод на мир, хранится в данных верхнего мира. */
public class PlantData extends WorldSavedData {
    private static final String NAME = WoodDiamondMod.MODID + "_plant";

    public boolean built;
    public String dimension = "minecraft:overworld";
    public BlockPos origin = BlockPos.ZERO;
    public int turns;
    public UUID director = new UUID(0, 0);
    public String directorName = "";
    public String password = "";
    public int chestCount = Blueprint.BASE_CHESTS;
    public boolean securityCraft;
    public int workerCount;
    /** -1 — фуры нет. */
    public int truckTick = -1;
    public int cargoPlanks, cargoSticks;
    public long[] truckBlocks = new long[0];
    public ProductionEngine engine = new ProductionEngine();
    /** Что стояло на месте постройки: записи {pos, state}. */
    public ListNBT originals = new ListNBT();
    // Последние известные значения — показываются, когда чанки выгружены.
    public int stockPickaxes, stockFree, stockChests, rawPlanks, rawSticks, defectStored;

    public PlantData() {
        super(NAME);
    }

    public static PlantData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(PlantData::new, NAME);
    }

    public void reset() {
        built = false;
        engine = new ProductionEngine();
        originals = new ListNBT();
        chestCount = Blueprint.BASE_CHESTS;
        truckTick = -1;
        cargoPlanks = cargoSticks = 0;
        truckBlocks = new long[0];
        workerCount = stockPickaxes = stockFree = stockChests = rawPlanks = rawSticks = defectStored = 0;
        setDirty();
    }

    @Override
    public void load(CompoundNBT tag) {
        built = tag.getBoolean("built");
        dimension = tag.getString("dimension");
        origin = BlockPos.of(tag.getLong("origin"));
        turns = tag.getInt("turns");
        director = tag.getUUID("director");
        directorName = tag.getString("directorName");
        password = tag.getString("password");
        chestCount = tag.getInt("chestCount");
        securityCraft = tag.getBoolean("securityCraft");
        workerCount = tag.getInt("workerCount");
        engine = ProductionEngine.load(tag.getString("engine"));
        originals = tag.getList("originals", 10);
        // В мирах от версии 1.0 этих полей нет.
        truckTick = tag.contains("truckTick") ? tag.getInt("truckTick") : -1;
        cargoPlanks = tag.getInt("cargoPlanks");
        cargoSticks = tag.getInt("cargoSticks");
        truckBlocks = tag.getLongArray("truckBlocks");
        stockPickaxes = tag.getInt("stockPickaxes");
        stockFree = tag.getInt("stockFree");
        stockChests = tag.getInt("stockChests");
        rawPlanks = tag.getInt("rawPlanks");
        rawSticks = tag.getInt("rawSticks");
        defectStored = tag.getInt("defectStored");
    }

    @Override
    public CompoundNBT save(CompoundNBT tag) {
        tag.putBoolean("built", built);
        tag.putString("dimension", dimension);
        tag.putLong("origin", origin.asLong());
        tag.putInt("turns", turns);
        tag.putUUID("director", director);
        tag.putString("directorName", directorName);
        tag.putString("password", password);
        tag.putInt("chestCount", chestCount);
        tag.putBoolean("securityCraft", securityCraft);
        tag.putInt("workerCount", workerCount);
        tag.putString("engine", engine.save());
        tag.put("originals", originals);
        tag.putInt("truckTick", truckTick);
        tag.putInt("cargoPlanks", cargoPlanks);
        tag.putInt("cargoSticks", cargoSticks);
        tag.putLongArray("truckBlocks", truckBlocks);
        tag.putInt("stockPickaxes", stockPickaxes);
        tag.putInt("stockFree", stockFree);
        tag.putInt("stockChests", stockChests);
        tag.putInt("rawPlanks", rawPlanks);
        tag.putInt("rawSticks", rawSticks);
        tag.putInt("defectStored", defectStored);
        return tag;
    }
}

package com.wooddiamond.factory;

import com.wooddiamond.factory.core.Blueprint;
import com.wooddiamond.factory.core.ProductionEngine;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tileentity.ChestTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.InvWrapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

/** Связывает сохранённые данные, чертёж и реальные инвентари в мире. */
public final class Plant implements ProductionEngine.Inventories {
    public enum Tab {
        PRODUCTION("Производство"), WAREHOUSE("Склад"), WORKERS("Сотрудники"),
        FINANCE("Учёт"), SETTINGS("Настройки"), INFO("О фирме");

        public final String title;

        Tab(String title) {
            this.title = title;
        }
    }

    public final PlantData data;
    public final ServerWorld world;
    private Blueprint blueprint;

    private Plant(PlantData data, ServerWorld world) {
        this.data = data;
        this.world = world;
    }

    /** @return null, если завод не построен. */
    public static Plant find(MinecraftServer server) {
        PlantData data = PlantData.get(server);
        if (!data.built) return null;
        RegistryKey<net.minecraft.world.World> key =
                RegistryKey.create(Registry.DIMENSION_REGISTRY, new ResourceLocation(data.dimension));
        ServerWorld world = server.getLevel(key);
        return world == null ? null : new Plant(data, world);
    }

    public Blueprint blueprint() {
        if (blueprint == null) blueprint = Blueprint.create(data.chestCount);
        return blueprint;
    }

    public BlockPos toWorld(Blueprint.Pos local) {
        Blueprint.Pos r = Blueprint.rotate(local, data.turns);
        return data.origin.offset(r.x, r.y, r.z);
    }

    public BlockPos controllerPos() {
        return toWorld(blueprint().controller);
    }

    public boolean isAdmin(ServerPlayerEntity player) {
        return player.hasPermissions(2) || player.getUUID().equals(data.director);
    }

    public boolean isLoaded() {
        for (int x = Blueprint.MIN_X; x <= Blueprint.MAX_X + 8; x += 8) {
            for (int z = Blueprint.MIN_Z; z <= Blueprint.MAX_Z + 8; z += 8) {
                BlockPos p = toWorld(new Blueprint.Pos(Math.min(x, Blueprint.MAX_X), 0, Math.min(z, Blueprint.MAX_Z)));
                if (world.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) return false;
            }
        }
        return true;
    }

    void tick(Random random) {
        if (!isLoaded()) return;
        if (data.engine.tick(this, random)) data.setDirty();
        if (data.truckTick >= 0) Delivery.tick(this);
        if (world.getGameTime() % 40 == 0) refreshStock();
    }

    private List<ChestTileEntity> chests(List<Blueprint.Pos> positions) {
        List<ChestTileEntity> result = new ArrayList<>();
        for (Blueprint.Pos p : positions) {
            TileEntity tile = world.getBlockEntity(toWorld(p));
            if (tile instanceof ChestTileEntity) result.add((ChestTileEntity) tile);
        }
        return result;
    }

    List<ChestTileEntity> intake() {
        return chests(blueprint().intakeChests);
    }

    private static boolean isPlank(ItemStack stack) {
        return stack.getItem().is(ItemTags.PLANKS);
    }

    private static boolean isStick(ItemStack stack) {
        return stack.getItem() == Items.STICK;
    }

    private int count(List<ChestTileEntity> chests, Predicate<ItemStack> filter) {
        int total = 0;
        for (ChestTileEntity chest : chests)
            for (int i = 0; i < chest.getContainerSize(); i++) {
                ItemStack stack = chest.getItem(i);
                if (!stack.isEmpty() && filter.test(stack)) total += stack.getCount();
            }
        return total;
    }

    private void remove(List<ChestTileEntity> chests, Predicate<ItemStack> filter, int amount) {
        for (ChestTileEntity chest : chests)
            for (int i = 0; i < chest.getContainerSize() && amount > 0; i++) {
                ItemStack stack = chest.getItem(i);
                if (stack.isEmpty() || !filter.test(stack)) continue;
                int taken = Math.min(amount, stack.getCount());
                chest.removeItem(i, taken);
                chest.setChanged();
                amount -= taken;
            }
    }

    @Override
    public boolean hasMaterials(int planks, int sticks) {
        List<ChestTileEntity> intake = chests(blueprint().intakeChests);
        return count(intake, Plant::isPlank) >= planks && count(intake, Plant::isStick) >= sticks;
    }

    @Override
    public boolean takeMaterials(int planks, int sticks) {
        if (!hasMaterials(planks, sticks)) return false;
        List<ChestTileEntity> intake = chests(blueprint().intakeChests);
        remove(intake, Plant::isPlank, planks);
        remove(intake, Plant::isStick, sticks);
        return true;
    }

    private List<ChestTileEntity> target(boolean defect) {
        return chests(defect ? blueprint().defectChests : blueprint().warehouseChests);
    }

    private static Item product(boolean defect) {
        return defect ? ModRegistry.DEFECTIVE_PICKAXE.get() : Items.WOODEN_PICKAXE;
    }

    @Override
    public int freeSlots(boolean defect) {
        int free = 0;
        for (ChestTileEntity chest : target(defect))
            for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).isEmpty()) free++;
        return free;
    }

    @Override
    public boolean deliver(boolean defect) {
        for (ChestTileEntity chest : target(defect)) {
            if (ItemHandlerHelper.insertItemStacked(new InvWrapper(chest), new ItemStack(product(defect)), false).isEmpty()) {
                chest.setChanged();
                return true;
            }
        }
        return false;
    }

    public void refreshStock() {
        if (!isLoaded()) return;
        List<ChestTileEntity> warehouse = target(false);
        data.stockPickaxes = count(warehouse, s -> s.getItem() == Items.WOODEN_PICKAXE);
        data.stockFree = freeSlots(false);
        int occupied = 0;
        for (ChestTileEntity chest : warehouse) if (!chest.isEmpty()) occupied++;
        data.stockChests = occupied;
        List<ChestTileEntity> intake = chests(blueprint().intakeChests);
        data.rawPlanks = count(intake, Plant::isPlank);
        data.rawSticks = count(intake, Plant::isStick);
        data.defectStored = count(target(true), s -> s.getItem() == ModRegistry.DEFECTIVE_PICKAXE.get());
        data.setDirty();
    }

    public List<String> report(Tab tab) {
        refreshStock();
        ProductionEngine e = data.engine;
        List<String> out = new ArrayList<>();
        switch (tab) {
            case PRODUCTION:
                out.add("Состояние: " + e.status.title + (isLoaded() ? "" : " (чанки выгружены, пауза)"));
                out.add("Произведено всего: " + e.total());
                out.add("Качественных кирок: " + e.good);
                out.add(String.format("Брак: %d (%.1f%%)", e.defective, e.defectRate()));
                out.add("Скорость: 1 кирка за " + e.ticksPerItem + " тиков на линию");
                out.add("Линий: " + e.lines + ", заданий в работе: " + e.jobs.size());
                out.add("Сырьё: досок " + data.rawPlanks + ", палок " + data.rawSticks);
                if (data.truckTick >= 0) out.add("Фура с сырьём в пути");
                for (ProductionEngine.Job job : e.jobs) out.add(" - " + job.stage.title);
                break;
            case WAREHOUSE:
                out.add("Готовых деревянных кирок: " + data.stockPickaxes);
                out.add("Свободных слотов: " + data.stockFree);
                out.add("Занятых сундуков: " + data.stockChests + " из " + data.chestCount);
                out.add("Брака в контейнерах: " + data.defectStored);
                out.add("Расширение: /wooddiamond warehouse expand");
                break;
            case WORKERS:
                out.add("Сотрудников по штату: " + data.workerCount);
                for (Blueprint.Worker w : blueprint().workers) out.add(" - " + w.role);
                break;
            case FINANCE:
                out.add("Израсходовано досок: " + e.planksUsed);
                out.add("Израсходовано палок: " + e.sticksUsed);
                out.add("Условная цена кирки: " + e.price + " изумр.");
                out.add("Стоимость запаса: " + (long) data.stockPickaxes * e.price + " изумр.");
                out.add("Выпущено на сумму: " + e.good * e.price + " изумр.");
                out.add("(игровой учёт, изумруды не списываются)");
                break;
            case SETTINGS:
                out.add("Производство: " + (e.enabled ? "включено" : "выключено"));
                out.add("Тиков на кирку: " + e.ticksPerItem);
                out.add("Производственных линий: " + e.lines);
                out.add("Вероятность брака: " + e.defectPercent + "%");
                out.add("Цена кирки: " + e.price);
                out.add("Система защиты: " + (data.securityCraft ? "SecurityCraft" : "железные двери"));
                break;
            default:
                out.add("ООО «Деревянный алмаз»");
                out.add("имени Максима Пилца");
                out.add("Вымышленное игровое предприятие.");
                out.add("Директор по документам: Максим Пилц");
                out.add("Управляющий в игре: " + data.directorName);
                out.add("Продукция: деревянные кирки, 24/7");
                out.add("Адрес: " + data.origin.getX() + " " + data.origin.getY() + " " + data.origin.getZ());
        }
        return out;
    }

    /** Общая точка для команд и GUI. */
    public void apply(String setting, int value) {
        ProductionEngine e = data.engine;
        switch (setting) {
            case "speed":
                e.ticksPerItem = clamp(value, ProductionEngine.MIN_TICKS, ProductionEngine.MAX_TICKS);
                break;
            case "lines":
                e.lines = clamp(value, 1, ProductionEngine.MAX_LINES);
                break;
            case "defect":
                e.defectPercent = clamp(value, 0, 100);
                break;
            case "price":
                e.price = clamp(value, 1, 64);
                break;
            case "enabled":
                e.enabled = value != 0;
                e.status = e.enabled ? ProductionEngine.Status.RUNNING : ProductionEngine.Status.STOPPED;
                break;
            default:
                return;
        }
        data.setDirty();
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}

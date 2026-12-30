package com.wooddiamond.factory;

import com.wooddiamond.factory.core.Blueprint;
import com.wooddiamond.factory.core.ProductionEngine;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LecternBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.merchant.villager.VillagerEntity;
import net.minecraft.entity.merchant.villager.VillagerProfession;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.DoubleNBT;
import net.minecraft.nbt.ListNBT;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.state.Property;
import net.minecraft.tileentity.LecternTileEntity;
import net.minecraft.tileentity.SignTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Direction;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

public final class Builder {
    private static final String TAG = "wooddiamond_decor";
    /** Обновить клиентов и не вызывать обновления форм соседей. */
    private static final int FLAGS = 2 | 16;

    /** @return текст ошибки или null при успехе. */
    public static String build(ServerPlayerEntity player) {
        ServerWorld world = player.getLevel();
        PlantData data = PlantData.get(player.getServer());
        if (data.built) return "Завод уже построен в " + data.dimension + " у " + data.origin.toShortString() + ". Сначала /wooddiamond demolish";

        Direction forward = player.getDirection();
        int turns = Blueprint.turnsFor(forward.getName());
        // Вход оказывается в трёх блоках перед игроком.
        Blueprint.Pos entrance = Blueprint.rotate(Blueprint.ENTRANCE_X, 0, 0, turns);
        BlockPos origin = player.blockPosition().relative(forward, 4).below().offset(-entrance.x, 0, -entrance.z);

        String problem = checkSite(world, origin, turns);
        if (problem != null) return problem;

        data.reset();
        data.dimension = world.dimension().location().toString();
        data.origin = origin;
        data.turns = turns;
        data.director = player.getUUID();
        data.directorName = player.getGameProfile().getName();
        data.password = String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
        data.securityCraft = Security.available();
        data.built = true;

        Plant plant = Plant.find(player.getServer());
        Blueprint blueprint = plant.blueprint();

        foundation(plant);
        clearPlants(plant);
        List<Map.Entry<Blueprint.Pos, Blueprint.Cell>> solid = new ArrayList<>();
        List<Map.Entry<Blueprint.Pos, Blueprint.Cell>> attached = new ArrayList<>();
        for (Map.Entry<Blueprint.Pos, Blueprint.Cell> entry : blueprint.cells.entrySet())
            (isAttached(entry.getValue()) ? attached : solid).add(entry);
        for (Map.Entry<Blueprint.Pos, Blueprint.Cell> entry : solid) place(plant, entry.getKey(), entry.getValue(), player);
        for (Map.Entry<Blueprint.Pos, Blueprint.Cell> entry : attached) place(plant, entry.getKey(), entry.getValue(), player);
        connect(plant);

        for (Blueprint.Pos door : blueprint.securityDoors) {
            Security.setPasscode(world, plant.toWorld(door), data.password);
            Security.setPasscode(world, plant.toWorld(door).above(), data.password);
        }
        for (Blueprint.Worker worker : blueprint.workers) spawnWorker(plant, worker);
        data.workerCount = blueprint.workers.size();
        for (Blueprint.Hanging hanging : blueprint.hangings) spawnHanging(plant, hanging);

        // Расходников не дарим: всё производство идёт из того, что положит игрок.
        player.inventory.placeItemBackInInventory(world, new ItemStack(Items.WRITABLE_BOOK));
        plant.refreshStock();
        data.setDirty();
        return null;
    }

    private static boolean isReplaceable(BlockState state) {
        return state.isAir() || state.getMaterial().isReplaceable() && state.getFluidState().isEmpty();
    }

    private static boolean isGround(BlockState state) {
        Block b = state.getBlock();
        return isReplaceable(state) || b == Blocks.GRASS_BLOCK || b == Blocks.DIRT || b == Blocks.COARSE_DIRT
                || b == Blocks.PODZOL || b == Blocks.MYCELIUM || b == Blocks.SAND || b == Blocks.RED_SAND
                || b == Blocks.GRAVEL || b == Blocks.STONE || b == Blocks.GRANITE || b == Blocks.DIORITE
                || b == Blocks.ANDESITE || b == Blocks.SANDSTONE || b == Blocks.GRASS_PATH || b == Blocks.SNOW_BLOCK;
    }

    private static String checkSite(ServerWorld world, BlockPos origin, int turns) {
        if (origin.getY() < 2 || origin.getY() + Blueprint.MAX_Y > 255) return "Не подходит высота: постройке нужно место от y=2 до y=255.";
        for (int x = Blueprint.MIN_X; x <= Blueprint.MAX_X; x++) {
            for (int z = Blueprint.MIN_Z; z <= Blueprint.MAX_Z; z++) {
                Blueprint.Pos r = Blueprint.rotate(x, 0, z, turns);
                BlockPos base = origin.offset(r.x, 0, r.z);
                if (!world.getWorldBorder().isWithinBounds(base)) return "Постройка выходит за границу мира.";
                if (!world.getBlockState(base.below()).getFluidState().isEmpty()) return "Под площадкой вода или лава: " + base.toShortString();
                if (!isGround(world.getBlockState(base))) return "На уровне пола стоит не природный блок: " + base.toShortString() + ". Ничего не тронуто.";
                for (int y = 1; y <= Blueprint.MAX_Y; y++) {
                    if (!isReplaceable(world.getBlockState(base.above(y))))
                        return "Территория занята в " + base.above(y).toShortString() + ". Нужна ровная свободная площадка 41 x 30, высотой 17.";
                }
            }
        }
        return null;
    }

    private static void change(Plant plant, BlockPos pos, BlockState state) {
        BlockState old = plant.world.getBlockState(pos);
        // Под полом запоминаем и воздух, чтобы снос убрал подложенный булыжник.
        if (!old.isAir() || pos.getY() < plant.data.origin.getY()) {
            CompoundNBT record = new CompoundNBT();
            record.putLong("pos", pos.asLong());
            record.put("state", NBTUtil.writeBlockState(old));
            plant.data.originals.add(record);
        }
        plant.world.setBlock(pos, state, FLAGS);
    }

    /** Под пустотами под полом подкладываем булыжник. */
    private static void foundation(Plant plant) {
        for (Map.Entry<Blueprint.Pos, Blueprint.Cell> entry : plant.blueprint().cells.entrySet()) {
            if (entry.getKey().y != 0) continue;
            BlockPos below = plant.toWorld(entry.getKey()).below();
            if (isReplaceable(plant.world.getBlockState(below))) change(plant, below, Blocks.COBBLESTONE.defaultBlockState());
        }
    }

    /** Трава и цветы внутри зданий не должны торчать из пола. */
    private static void clearPlants(Plant plant) {
        for (int x = Blueprint.MIN_X; x <= Blueprint.MAX_X; x++)
            for (int z = 0; z <= Blueprint.MAX_Z; z++)
                for (int y = 1; y <= Blueprint.MAX_Y; y++) {
                    Blueprint.Pos local = new Blueprint.Pos(x, y, z);
                    if (plant.blueprint().cells.containsKey(local)) continue;
                    BlockPos pos = plant.toWorld(local);
                    if (!plant.world.getBlockState(pos).isAir()) change(plant, pos, Blocks.AIR.defaultBlockState());
                }
    }

    private static boolean isAttached(Blueprint.Cell cell) {
        return cell.sign != null || cell.props.containsKey("hinge") || cell.block.equals(Blueprint.CAMERA)
                || cell.block.equals("minecraft:flower_pot") || cell.block.endsWith("carpet")
                || cell.block.endsWith("pressure_plate");
    }

    static BlockState stateFor(Blueprint.Cell cell, int turns, boolean secure) {
        BlockState state = Security.resolve(cell.block, secure).defaultBlockState();
        for (Map.Entry<String, String> prop : cell.props.entrySet()) {
            String value = prop.getKey().equals("facing") ? Blueprint.rotate(prop.getValue(), turns) : prop.getValue();
            Property<?> property = state.getBlock().getStateDefinition().getProperty(prop.getKey());
            if (property != null) state = with(state, property, value);
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        Optional<T> parsed = property.getValue(value);
        return parsed.isPresent() ? state.setValue(property, parsed.get()) : state;
    }

    private static void place(Plant plant, Blueprint.Pos local, Blueprint.Cell cell, ServerPlayerEntity owner) {
        ServerWorld world = plant.world;
        BlockPos pos = plant.toWorld(local);
        BlockState state = stateFor(cell, plant.data.turns, plant.data.securityCraft);
        if (state.isAir() && world.getBlockState(pos).isAir()) return;
        change(plant, pos, state);
        if (plant.data.securityCraft) Security.claim(world, pos, owner);
        TileEntity tile = world.getBlockEntity(pos);
        if (cell.sign != null && tile instanceof SignTileEntity) {
            SignTileEntity sign = (SignTileEntity) tile;
            for (int i = 0; i < cell.sign.length && i < 4; i++) sign.setMessage(i, new StringTextComponent(cell.sign[i]));
            sign.setChanged();
            world.sendBlockUpdated(pos, state, state, 3);
        }
        if (cell.book >= 0) LecternBlock.tryPlaceBook(world, pos, world.getBlockState(pos), Books.written(cell.book));
    }

    /** Стёкла, заборы и лестницы соединяются с соседями. */
    private static void connect(Plant plant) {
        for (Map.Entry<Blueprint.Pos, Blueprint.Cell> entry : plant.blueprint().cells.entrySet()) {
            String id = entry.getValue().block;
            if (!id.endsWith("_pane") && !id.endsWith("_fence") && !id.endsWith("_stairs")) continue;
            BlockPos pos = plant.toWorld(entry.getKey());
            BlockState state = plant.world.getBlockState(pos);
            plant.world.setBlock(pos, Block.updateFromNeighbourShapes(state, plant.world, pos), 2);
        }
    }

    private static float yaw(String facing) {
        return Blueprint.turnsFor(facing) * 90.0F;
    }

    private static void spawnWorker(Plant plant, Blueprint.Worker worker) {
        VillagerEntity villager = EntityType.VILLAGER.create(plant.world);
        if (villager == null) return;
        BlockPos pos = plant.toWorld(worker.pos);
        float yaw = yaw(Blueprint.rotate(worker.facing, plant.data.turns));
        villager.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
        villager.yHeadRot = yaw;
        villager.yBodyRot = yaw;
        VillagerProfession profession = ForgeRegistries.PROFESSIONS.getValue(new ResourceLocation(worker.profession));
        // Уровень 2 закрепляет профессию.
        if (profession != null) villager.setVillagerData(villager.getVillagerData().setProfession(profession).setLevel(2));
        villager.setNoAi(true);
        villager.setInvulnerable(true);
        villager.setSilent(true);
        villager.setPersistenceRequired();
        villager.setCustomName(new StringTextComponent(worker.role));
        villager.addTag(TAG);
        plant.world.addFreshEntity(villager);
    }

    private static void spawnHanging(Plant plant, Blueprint.Hanging hanging) {
        BlockPos pos = plant.toWorld(hanging.pos);
        Direction facing = Direction.byName(Blueprint.rotate(hanging.facing, plant.data.turns));
        boolean painting = hanging.kind.equals("painting");

        CompoundNBT tag = new CompoundNBT();
        tag.putString("id", painting ? "minecraft:painting" : "minecraft:item_frame");
        ListNBT position = new ListNBT();
        position.add(DoubleNBT.valueOf(pos.getX()));
        position.add(DoubleNBT.valueOf(pos.getY()));
        position.add(DoubleNBT.valueOf(pos.getZ()));
        tag.put("Pos", position);
        tag.putInt("TileX", pos.getX());
        tag.putInt("TileY", pos.getY());
        tag.putInt("TileZ", pos.getZ());
        if (painting) {
            tag.putString("Motive", hanging.data);
            tag.putByte("Facing", (byte) facing.get2DDataValue());
        } else {
            tag.putByte("Facing", (byte) facing.get3DDataValue());
            // Fixed: предмет из рамки нельзя забрать, то есть декор не даёт бесплатных предметов.
            tag.putBoolean("Fixed", true);
            tag.putBoolean("Invulnerable", true);
            ItemStack stack = hanging.data.startsWith("book") ? Books.written(hanging.data.charAt(4) - '0')
                    : new ItemStack(hanging.data.equals("quill") ? Items.WRITABLE_BOOK : Items.WOODEN_PICKAXE);
            tag.put("Item", stack.save(new CompoundNBT()));
        }
        Entity entity = EntityType.loadEntityRecursive(tag, plant.world, e -> e);
        if (entity != null) {
            entity.addTag(TAG);
            plant.world.addFreshEntity(entity);
        }
    }

    public static void demolish(Plant plant) {
        ServerWorld world = plant.world;
        PlantData data = plant.data;
        Blueprint blueprint = plant.blueprint();
        BlockPos a = plant.toWorld(new Blueprint.Pos(Blueprint.MIN_X, -1, Blueprint.MIN_Z));
        BlockPos b = plant.toWorld(new Blueprint.Pos(Blueprint.MAX_X, Blueprint.MAX_Y, Blueprint.MAX_Z));
        for (int x = Math.min(a.getX(), b.getX()); x <= Math.max(a.getX(), b.getX()); x += 8)
            for (int z = Math.min(a.getZ(), b.getZ()); z <= Math.max(a.getZ(), b.getZ()); z += 8)
                world.getChunk(x >> 4, z >> 4);

        Delivery.erase(plant);
        // Сырьё из незавершённых заданий возвращается.
        int jobs = data.engine.jobs.size();
        BlockPos drop = plant.toWorld(new Blueprint.Pos(Blueprint.ENTRANCE_X, 1, -2));
        if (jobs > 0) {
            InventoryHelper.dropItemStack(world, drop.getX(), drop.getY(), drop.getZ(),
                    new ItemStack(Items.OAK_PLANKS, jobs * ProductionEngine.PLANKS));
            InventoryHelper.dropItemStack(world, drop.getX(), drop.getY(), drop.getZ(),
                    new ItemStack(Items.STICK, jobs * ProductionEngine.STICKS));
        }

        AxisAlignedBB area = new AxisAlignedBB(a, b).inflate(2);
        for (Entity entity : world.getEntitiesOfClass(Entity.class, area, e -> e.getTags().contains(TAG))) entity.remove();

        List<Map.Entry<Blueprint.Pos, Blueprint.Cell>> entries = new ArrayList<>(blueprint.cells.entrySet());
        for (int pass = 0; pass < 2; pass++) {
            for (Map.Entry<Blueprint.Pos, Blueprint.Cell> entry : entries) {
                if (isAttached(entry.getValue()) != (pass == 0)) continue;
                BlockPos pos = plant.toWorld(entry.getKey());
                Block expected = Security.resolve(entry.getValue().block, data.securityCraft);
                // Чужие блоки, поставленные игроком вместо наших, не трогаем.
                if (expected == Blocks.AIR || world.getBlockState(pos).getBlock() != expected) continue;
                TileEntity tile = world.getBlockEntity(pos);
                if (tile instanceof LecternTileEntity) ((LecternTileEntity) tile).clearContent();
                world.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
            }
        }

        // Сначала восстанавливаем нижние блоки, потом то, что на них росло.
        List<CompoundNBT> records = new ArrayList<>();
        for (int i = 0; i < data.originals.size(); i++) records.add(data.originals.getCompound(i));
        records.sort(Comparator.comparingInt((CompoundNBT r) -> BlockPos.of(r.getLong("pos")).getY()));
        for (CompoundNBT record : records) {
            BlockPos pos = BlockPos.of(record.getLong("pos"));
            BlockState current = world.getBlockState(pos);
            if (current.isAir() || current.getBlock() == Blocks.COBBLESTONE)
                world.setBlock(pos, NBTUtil.readBlockState(record.getCompound("state")), 2);
        }
        data.reset();
    }

    /**
     * Добавляет лампы и кнопки фуры в уже построенный завод, не трогая сундуки.
     * @return сколько блоков изменено или -1, если чанки не загружены.
     */
    public static int upgrade(Plant plant, ServerPlayerEntity player) {
        if (!plant.isLoaded()) return -1;
        int changed = 0;
        List<Map.Entry<Blueprint.Pos, Blueprint.Cell>> signs = new ArrayList<>();
        for (Map.Entry<Blueprint.Pos, Blueprint.Cell> entry : plant.blueprint().cells.entrySet()) {
            Blueprint.Cell cell = entry.getValue();
            BlockPos pos = plant.toWorld(entry.getKey());
            BlockState current = plant.world.getBlockState(pos);
            if (cell.block.equals("minecraft:sea_lantern")) {
                Block b = current.getBlock();
                if (b != Blocks.STONE_BRICKS && b != Blocks.POLISHED_ANDESITE && b != Blocks.OAK_PLANKS
                        && b != Blocks.SMOOTH_STONE && b != Blocks.YELLOW_CONCRETE && b != Blocks.SPRUCE_PLANKS) continue;
                plant.world.setBlock(pos, Blocks.SEA_LANTERN.defaultBlockState(), 2);
                changed++;
            } else if (cell.block.equals("wooddiamond:delivery_terminal")) {
                if (!current.isAir()) continue;
                place(plant, entry.getKey(), cell, player);
                changed++;
            } else if (cell.sign != null && cell.sign[2].equals("ЗАКАЗА ФУРЫ") && current.isAir()) {
                signs.add(entry);
            }
        }
        for (Map.Entry<Blueprint.Pos, Blueprint.Cell> entry : signs) place(plant, entry.getKey(), entry.getValue(), player);
        plant.data.setDirty();
        return changed;
    }

    /** Добавляет ряд из 8 сундуков. @return текст ошибки или null. */
    public static String expand(Plant plant, ServerPlayerEntity player) {
        if (plant.data.chestCount >= Blueprint.MAX_CHESTS) return "Склад уже максимального размера (" + Blueprint.MAX_CHESTS + " сундуков).";
        if (!plant.isLoaded()) return "Подойдите ближе к заводу: чанки не загружены.";
        Blueprint before = plant.blueprint();
        int next = plant.data.chestCount + 8;
        Blueprint after = Blueprint.create(next);
        List<Map.Entry<Blueprint.Pos, Blueprint.Cell>> added = new ArrayList<>();
        for (Map.Entry<Blueprint.Pos, Blueprint.Cell> entry : after.cells.entrySet()) {
            if (before.cells.containsKey(entry.getKey())) continue;
            if (!isReplaceable(plant.world.getBlockState(plant.toWorld(entry.getKey()))))
                return "Место нового ряда занято: " + plant.toWorld(entry.getKey()).toShortString();
            added.add(entry);
        }
        for (Map.Entry<Blueprint.Pos, Blueprint.Cell> entry : added) place(plant, entry.getKey(), entry.getValue(), player);
        plant.data.chestCount = next;
        plant.data.setDirty();
        return null;
    }

    private Builder() {}
}

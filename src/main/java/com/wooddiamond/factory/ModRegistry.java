package com.wooddiamond.factory;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

public final class ModRegistry {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, WoodDiamondMod.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, WoodDiamondMod.MODID);
    private static final DeferredRegister<TileEntityType<?>> TILES = DeferredRegister.create(ForgeRegistries.TILE_ENTITIES, WoodDiamondMod.MODID);

    public static final ItemGroup GROUP = new ItemGroup(WoodDiamondMod.MODID) {
        @Override
        public ItemStack makeIcon() {
            return new ItemStack(net.minecraft.item.Items.WOODEN_PICKAXE);
        }
    };

    public static final RegistryObject<Block> INTAKE = station("intake_station", "Приёмка сырья: кладите доски и палки в сундуки рядом.");
    public static final RegistryObject<Block> PREP = station("prep_station", "Подготовка: проверяет 3 доски и 2 палки на одну кирку.");
    public static final RegistryObject<Block> ASSEMBLY = station("assembly_station", "Изготовление: один станок на производственную линию.");
    public static final RegistryObject<Block> QC = station("qc_station", "Контроль качества: брак уходит в отдельные сундуки.");
    public static final RegistryObject<Block> SHIPPING = station("shipping_station", "Отправка: готовые кирки идут на склад.");
    public static final RegistryObject<Block> COMPUTER = block("director_computer", () -> new ComputerBlock(props()));
    public static final RegistryObject<Block> CONTROLLER = block("production_controller", () -> new ControllerBlock(props()));

    public static final RegistryObject<Block> DELIVERY = block("delivery_terminal", () -> new DeliveryBlock(props()));

    public static final RegistryObject<Item> DEFECTIVE_PICKAXE = ITEMS.register("defective_pickaxe",
            () -> new DefectivePickaxeItem(new Item.Properties().stacksTo(1).tab(GROUP)));

    public static final RegistryObject<TileEntityType<ControllerTile>> CONTROLLER_TILE = TILES.register("production_controller",
            () -> TileEntityType.Builder.of(ControllerTile::new, CONTROLLER.get()).build(null));

    private static AbstractBlock.Properties props() {
        return AbstractBlock.Properties.of(Material.METAL).strength(3.0F).sound(SoundType.METAL);
    }

    private static RegistryObject<Block> station(String name, String description) {
        return block(name, () -> new StationBlock(props(), description));
    }

    private static RegistryObject<Block> block(String name, java.util.function.Supplier<Block> factory) {
        RegistryObject<Block> result = BLOCKS.register(name, factory);
        ITEMS.register(name, () -> new BlockItem(result.get(), new Item.Properties().tab(GROUP)));
        return result;
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TILES.register(bus);
    }

    private ModRegistry() {}
}

package com.wooddiamond.factory;

import com.wooddiamond.factory.net.Network;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(WoodDiamondMod.MODID)
public class WoodDiamondMod {
    public static final String MODID = "wooddiamond";

    public WoodDiamondMod() {
        ModRegistry.register(FMLJavaModLoadingContext.get().getModEventBus());
        Network.register();
        MinecraftForge.EVENT_BUS.register(ModEvents.class);
    }
}

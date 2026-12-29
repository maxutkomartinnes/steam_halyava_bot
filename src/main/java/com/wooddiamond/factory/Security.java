package com.wooddiamond.factory;

import com.wooddiamond.factory.core.Blueprint;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Интеграция с SecurityCraft без зависимости при компиляции: блоки берутся из реестра,
 * а владелец и пароль задаются собственными (не обфусцированными) методами мода
 * IOwnable.setOwner и IPasscodeProtected.hashAndSetPasscode (проверено по v1.10.1).
 */
public final class Security {
    public static boolean available() {
        return ModList.get().isLoaded("securitycraft") && block("keypad_door") != null;
    }

    private static Block block(String name) {
        ResourceLocation id = new ResourceLocation("securitycraft", name);
        return ForgeRegistries.BLOCKS.containsKey(id) ? ForgeRegistries.BLOCKS.getValue(id) : null;
    }

    private static Block pick(boolean secure, String name, Block fallback) {
        Block found = secure ? block(name) : null;
        return found != null ? found : fallback;
    }

    /** Превращает семантическое имя из чертежа в реальный блок. */
    public static Block resolve(String id, boolean secure) {
        switch (id) {
            case Blueprint.SEC_WALL:
                return pick(secure, "reinforced_stone_bricks", Blocks.STONE_BRICKS);
            case Blueprint.SEC_GLASS:
                return pick(secure, "reinforced_glass", Blocks.GLASS);
            case Blueprint.SEC_DOOR:
                return pick(secure, "keypad_door", Blocks.IRON_DOOR);
            case Blueprint.CAMERA:
                return pick(secure, "security_camera", Blocks.AIR);
            default:
                return ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id));
        }
    }

    public static void claim(ServerWorld world, BlockPos pos, ServerPlayerEntity owner) {
        TileEntity tile = world.getBlockEntity(pos);
        if (tile == null || !isSecurityCraft(tile)) return;
        try {
            tile.getClass().getMethod("setOwner", String.class, String.class)
                    .invoke(tile, owner.getUUID().toString(), owner.getGameProfile().getName());
            tile.setChanged();
            world.sendBlockUpdated(pos, world.getBlockState(pos), world.getBlockState(pos), 3);
        } catch (NoSuchMethodException ignored) {
            // у блока нет владельца
        } catch (ReflectiveOperationException e) {
            LogManager.getLogger().warn("SecurityCraft: не удалось назначить владельца в {}", pos, e);
        }
    }

    /** @return true, если пароль принят SecurityCraft (хэширование идёт асинхронно). */
    public static boolean setPasscode(ServerWorld world, BlockPos pos, String code) {
        TileEntity tile = world.getBlockEntity(pos);
        if (tile == null || !isSecurityCraft(tile)) return false;
        try {
            // SecurityCraft сначала хэширует ввод SHA-512 (на клиенте), затем солит на сервере.
            tile.getClass().getMethod("hashAndSetPasscode", String.class).invoke(tile, sha512(code));
            tile.setChanged();
            return true;
        } catch (ReflectiveOperationException e) {
            LogManager.getLogger().warn("SecurityCraft: не удалось задать пароль в {}", pos, e);
            return false;
        }
    }

    private static boolean isSecurityCraft(TileEntity tile) {
        ResourceLocation id = tile.getType().getRegistryName();
        return id != null && id.getNamespace().equals("securitycraft");
    }

    static String sha512(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-512").digest(text.getBytes(StandardCharsets.UTF_8));
            return String.format("%0128x", new BigInteger(1, hash));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private Security() {}
}

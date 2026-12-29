package com.wooddiamond.factory;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Util;
import net.minecraft.util.text.StringTextComponent;

public final class Texts {
    public static void tell(PlayerEntity player, String message) {
        player.sendMessage(new StringTextComponent(message), Util.NIL_UUID);
    }

    private Texts() {}
}

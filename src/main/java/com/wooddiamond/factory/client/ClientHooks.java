package com.wooddiamond.factory.client;

import com.wooddiamond.factory.net.Network;
import net.minecraft.client.Minecraft;

public final class ClientHooks {
    public static void show(Network.Snapshot snapshot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof DirectorScreen) ((DirectorScreen) mc.screen).update(snapshot);
        // Обновление не должно заново открывать уже закрытый экран.
        else if (mc.screen == null) mc.setScreen(new DirectorScreen(snapshot));
    }

    private ClientHooks() {}
}

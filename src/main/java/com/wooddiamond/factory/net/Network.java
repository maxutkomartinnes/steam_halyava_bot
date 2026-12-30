package com.wooddiamond.factory.net;

import com.wooddiamond.factory.Builder;
import com.wooddiamond.factory.Delivery;
import com.wooddiamond.factory.ModRegistry;
import com.wooddiamond.factory.Plant;
import com.wooddiamond.factory.Texts;
import com.wooddiamond.factory.WoodDiamondMod;
import com.wooddiamond.factory.client.ClientHooks;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.network.NetworkRegistry;
import net.minecraftforge.fml.network.PacketDistributor;
import net.minecraftforge.fml.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;

public final class Network {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(WoodDiamondMod.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public static final class Snapshot {
        public final BlockPos computer;
        public final List<List<String>> tabs;

        Snapshot(BlockPos computer, List<List<String>> tabs) {
            this.computer = computer;
            this.tabs = tabs;
        }

        static void encode(Snapshot s, PacketBuffer buf) {
            buf.writeBlockPos(s.computer);
            buf.writeVarInt(s.tabs.size());
            for (List<String> tab : s.tabs) {
                buf.writeVarInt(tab.size());
                for (String line : tab) buf.writeUtf(line);
            }
        }

        static Snapshot decode(PacketBuffer buf) {
            BlockPos pos = buf.readBlockPos();
            List<List<String>> tabs = new ArrayList<>();
            for (int i = buf.readVarInt(); i > 0; i--) {
                List<String> lines = new ArrayList<>();
                for (int j = buf.readVarInt(); j > 0; j--) lines.add(buf.readUtf(32767));
                tabs.add(lines);
            }
            return new Snapshot(pos, tabs);
        }
    }

    public static final class Action {
        final BlockPos computer;
        final String setting;
        final int delta;

        public Action(BlockPos computer, String setting, int delta) {
            this.computer = computer;
            this.setting = setting;
            this.delta = delta;
        }

        static void encode(Action a, PacketBuffer buf) {
            buf.writeBlockPos(a.computer);
            buf.writeUtf(a.setting);
            buf.writeInt(a.delta);
        }

        static Action decode(PacketBuffer buf) {
            return new Action(buf.readBlockPos(), buf.readUtf(32), buf.readInt());
        }
    }

    public static void register() {
        CHANNEL.registerMessage(0, Snapshot.class, Snapshot::encode, Snapshot::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.show(msg)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(1, Action.class, Action::encode, Action::decode, (msg, ctx) -> {
            ServerPlayerEntity player = ctx.get().getSender();
            ctx.get().enqueueWork(() -> handle(player, msg));
            ctx.get().setPacketHandled(true);
        });
    }

    /** Серверная проверка: права, расстояние и наличие компьютера. Клиенту не доверяем. */
    private static void handle(ServerPlayerEntity player, Action action) {
        if (player == null) return;
        Plant plant = Plant.find(player.getServer());
        if (plant == null || plant.world != player.level || !plant.isAdmin(player)) return;
        if (!action.computer.closerThan(player.blockPosition(), 8)
                || player.level.getBlockState(action.computer).getBlock() != ModRegistry.COMPUTER.get()) return;
        switch (action.setting) {
            case "speed":
                plant.apply("speed", plant.data.engine.ticksPerItem + action.delta);
                break;
            case "lines":
                plant.apply("lines", plant.data.engine.lines + action.delta);
                break;
            case "defect":
                plant.apply("defect", plant.data.engine.defectPercent + action.delta);
                break;
            case "price":
                plant.apply("price", plant.data.engine.price + action.delta);
                break;
            case "enabled":
                plant.apply("enabled", plant.data.engine.enabled ? 0 : 1);
                break;
            case "expand": {
                String error = Builder.expand(plant, player);
                if (error != null) Texts.tell(player, error);
                break;
            }
            case "delivery": {
                String error = Delivery.order(plant, 1);
                Texts.tell(player, error == null ? "Фура выехала к складу." : error);
                break;
            }
            default:
                break;
        }
        openComputer(player, plant, action.computer);
    }

    public static void openComputer(ServerPlayerEntity player, Plant plant, BlockPos computer) {
        List<List<String>> tabs = new ArrayList<>();
        for (Plant.Tab tab : Plant.Tab.values()) tabs.add(plant.report(tab));
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Snapshot(computer, tabs));
    }

    public static void sendAction(Action action) {
        CHANNEL.sendToServer(action);
    }

    private Network() {}
}

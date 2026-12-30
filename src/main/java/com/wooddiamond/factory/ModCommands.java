package com.wooddiamond.factory;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.command.CommandSource;
import net.minecraft.command.Commands;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.StringTextComponent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class ModCommands {
    private static final Map<UUID, String> CONFIRM_CODES = new HashMap<>();
    private static final Map<UUID, Long> CONFIRM_UNTIL = new HashMap<>();

    private interface PlantAction {
        int run(CommandContext<CommandSource> context, Plant plant) throws CommandSyntaxException;
    }

    static void register(CommandDispatcher<CommandSource> dispatcher) {
        LiteralArgumentBuilder<CommandSource> root = Commands.literal("wooddiamond");
        root.then(Commands.literal("build").requires(s -> s.hasPermission(2)).executes(ModCommands::build));
        root.then(report("status", Plant.Tab.PRODUCTION, Plant.Tab.WAREHOUSE));
        root.then(report("production", Plant.Tab.PRODUCTION));
        root.then(report("workers", Plant.Tab.WORKERS));
        root.then(report("info", Plant.Tab.INFO));
        root.then(report("warehouse", Plant.Tab.WAREHOUSE).then(Commands.literal("expand")
                .executes(c -> admin(c, (ctx, plant) -> {
                    String error = Builder.expand(plant, ctx.getSource().getPlayerOrException());
                    return error == null ? ok(ctx, "Добавлен ряд сундуков.") : fail(ctx, error);
                }))));
        root.then(Commands.literal("start").executes(c -> admin(c, (ctx, plant) -> {
            plant.apply("enabled", 1);
            return ok(ctx, "Производство запущено.");
        })));
        root.then(Commands.literal("stop").executes(c -> admin(c, (ctx, plant) -> {
            plant.apply("enabled", 0);
            return ok(ctx, "Производство остановлено.");
        })));
        root.then(Commands.literal("delivery")
                .executes(c -> admin(c, (ctx, plant) -> deliver(ctx, plant, 1)))
                .then(Commands.argument("loads", IntegerArgumentType.integer(1, 5))
                        .executes(c -> admin(c, (ctx, plant) -> deliver(ctx, plant, IntegerArgumentType.getInteger(ctx, "loads"))))));
        root.then(Commands.literal("upgrade").executes(c -> admin(c, (ctx, plant) -> {
            int changed = Builder.upgrade(plant, ctx.getSource().getPlayerOrException());
            return changed < 0 ? fail(ctx, "Подойдите ближе к заводу.") : ok(ctx, "Завод обновлён, изменено блоков: " + changed);
        })));
        root.then(setting("speed", 20, 72000));
        root.then(setting("lines", 1, 5));
        root.then(setting("defect", 0, 100));
        root.then(setting("price", 1, 64));
        root.then(Commands.literal("password").then(Commands.argument("code", StringArgumentType.word())
                .executes(c -> admin(c, ModCommands::password))));
        // Запасной вход без SecurityCraft.
        root.then(Commands.literal("access").then(Commands.argument("code", StringArgumentType.word())
                .executes(ModCommands::access)));
        root.then(Commands.literal("demolish")
                .executes(c -> admin(c, ModCommands::askDemolish))
                .then(Commands.literal("confirm").then(Commands.argument("code", StringArgumentType.word())
                        .executes(c -> admin(c, ModCommands::demolish)))));
        dispatcher.register(root);
    }

    private static int deliver(CommandContext<CommandSource> c, Plant plant, int loads) {
        String error = Delivery.order(plant, loads);
        return error == null ? ok(c, "Фура выехала к складу.") : fail(c, error);
    }

    private static int ok(CommandContext<CommandSource> c, String message) {
        c.getSource().sendSuccess(new StringTextComponent(message), false);
        return 1;
    }

    private static int fail(CommandContext<CommandSource> c, String message) {
        c.getSource().sendFailure(new StringTextComponent(message));
        return 0;
    }

    private static int withPlant(CommandContext<CommandSource> c, PlantAction action) throws CommandSyntaxException {
        Plant plant = Plant.find(c.getSource().getServer());
        return plant == null ? fail(c, "Завод не построен: /wooddiamond build") : action.run(c, plant);
    }

    private static int admin(CommandContext<CommandSource> c, PlantAction action) throws CommandSyntaxException {
        return withPlant(c, (ctx, plant) -> {
            CommandSource source = ctx.getSource();
            boolean allowed = source.hasPermission(2)
                    || source.getEntity() != null && source.getEntity().getUUID().equals(plant.data.director);
            return allowed ? action.run(ctx, plant) : fail(ctx, "Нужны права оператора или директора.");
        });
    }

    private static LiteralArgumentBuilder<CommandSource> report(String name, Plant.Tab... tabs) {
        return Commands.literal(name).executes(c -> withPlant(c, (ctx, plant) -> {
            for (Plant.Tab tab : tabs) for (String line : plant.report(tab)) ok(ctx, line);
            return 1;
        }));
    }

    private static LiteralArgumentBuilder<CommandSource> setting(String name, int min, int max) {
        return Commands.literal(name).then(Commands.argument("value", IntegerArgumentType.integer(min, max))
                .executes(c -> admin(c, (ctx, plant) -> {
                    plant.apply(name, IntegerArgumentType.getInteger(ctx, "value"));
                    return ok(ctx, "Настройка «" + name + "» изменена.");
                })));
    }

    private static int build(CommandContext<CommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity player = c.getSource().getPlayerOrException();
        String error = Builder.build(player);
        if (error != null) return fail(c, error);
        PlantData data = PlantData.get(c.getSource().getServer());
        ok(c, "Завод построен! Вы назначены директором.");
        ok(c, "Пароль дверей: " + data.password + " (изменить: /wooddiamond password <цифры>)");
        ok(c, "Положите доски и палки в сундуки участка №1 на втором этаже.");
        if (!data.securityCraft) {
            ok(c, "SecurityCraft не установлен: вместо него железные двери. Директор открывает их щелчком, остальные: /wooddiamond access <пароль>.");
        }
        return 1;
    }

    private static int password(CommandContext<CommandSource> c, Plant plant) {
        String code = StringArgumentType.getString(c, "code");
        if (!code.matches("[0-9]{4,16}")) return fail(c, "Пароль: от 4 до 16 цифр.");
        if (!plant.isLoaded()) return fail(c, "Подойдите ближе к заводу: чанки не загружены.");
        int updated = 0;
        for (com.wooddiamond.factory.core.Blueprint.Pos door : plant.blueprint().securityDoors) {
            BlockPos pos = plant.toWorld(door);
            if (Security.setPasscode(plant.world, pos, code)) updated++;
            Security.setPasscode(plant.world, pos.above(), code);
        }
        plant.data.password = code;
        plant.data.setDirty();
        return ok(c, plant.data.securityCraft ? "Пароль изменён, дверей обновлено: " + updated : "Пароль изменён.");
    }

    private static int access(CommandContext<CommandSource> c) throws CommandSyntaxException {
        return withPlant(c, (ctx, plant) -> {
            ServerPlayerEntity player = ctx.getSource().getPlayerOrException();
            if (plant.data.securityCraft) return fail(ctx, "Используйте кодовый замок на двери.");
            if (!StringArgumentType.getString(ctx, "code").equals(plant.data.password)) return fail(ctx, "Неверный пароль.");
            for (com.wooddiamond.factory.core.Blueprint.Pos door : plant.blueprint().securityDoors) {
                BlockPos pos = plant.toWorld(door);
                if (player.level == plant.world && pos.closerThan(player.blockPosition(), 4)) {
                    ModEvents.toggleDoor(plant.world, pos);
                    return ok(ctx, "Доступ разрешён.");
                }
            }
            return fail(ctx, "Встаньте рядом с защищённой дверью.");
        });
    }

    private static int askDemolish(CommandContext<CommandSource> c, Plant plant) throws CommandSyntaxException {
        ServerPlayerEntity player = c.getSource().getPlayerOrException();
        String code = String.valueOf(1000 + ThreadLocalRandom.current().nextInt(9000));
        CONFIRM_CODES.put(player.getUUID(), code);
        CONFIRM_UNTIL.put(player.getUUID(), System.currentTimeMillis() + 30_000);
        plant.refreshStock();
        ok(c, "Завод будет снесён. На складе кирок: " + plant.data.stockPickaxes + " — содержимое сундуков выпадет на землю.");
        return ok(c, "Подтвердите в течение 30 секунд: /wooddiamond demolish confirm " + code);
    }

    private static int demolish(CommandContext<CommandSource> c, Plant plant) throws CommandSyntaxException {
        UUID id = c.getSource().getPlayerOrException().getUUID();
        String code = CONFIRM_CODES.remove(id);
        Long until = CONFIRM_UNTIL.remove(id);
        if (code == null || until == null || System.currentTimeMillis() > until
                || !code.equals(StringArgumentType.getString(c, "code")))
            return fail(c, "Код неверен или устарел. Начните с /wooddiamond demolish");
        Builder.demolish(plant);
        return ok(c, "Завод снесён.");
    }

    private ModCommands() {}
}

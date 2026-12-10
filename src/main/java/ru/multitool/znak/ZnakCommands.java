package ru.multitool.znak;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ZnakCommands {

    private static final SuggestionProvider<CommandSourceStack> BADGES = (context, builder) -> {
        List<String> ids = new ArrayList<>();
        for (Badge badge : ZnakStore.badges()) {
            ids.add(badge.id);
        }
        return SharedSuggestionProvider.suggest(ids, builder);
    };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("znak")
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    ZnakMenu.openChoose(player);
                    return 1;
                })
                .then(Commands.literal("give")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.players())
                                .then(Commands.argument("badge", StringArgumentType.word()).suggests(BADGES)
                                        .executes(context -> {
                                            Badge badge = ZnakStore.byId(StringArgumentType.getString(context, "badge"));
                                            if (badge == null) {
                                                error(context.getSource(), "Значок не найден: "
                                                        + StringArgumentType.getString(context, "badge"));
                                                return 0;
                                            }
                                            int count = 0;
                                            for (ServerPlayer target : EntityArgument.getPlayers(context, "player")) {
                                                ZnakStore.assign(target, badge.id);
                                                refresh(target);
                                                target.sendSystemMessage(Component.literal("Вам выдан значок: ")
                                                        .withStyle(ChatFormatting.GREEN)
                                                        .append(ZnakItems.prefix(badge))
                                                        .append(Component.literal(badge.name)));
                                                count++;
                                            }
                                            success(context.getSource(), "Выдан значок " + badge.id + " игрокам: " + count);
                                            return count;
                                        }))))
                .then(Commands.literal("take")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.players())
                                .executes(context -> {
                                    int count = 0;
                                    for (ServerPlayer target : EntityArgument.getPlayers(context, "player")) {
                                        ZnakStore.assign(target, null);
                                        refresh(target);
                                        target.sendSystemMessage(Component.literal("Ваш значок снят.")
                                                .withStyle(ChatFormatting.YELLOW));
                                        count++;
                                    }
                                    success(context.getSource(), "Значок снят у игроков: " + count);
                                    return count;
                                })))
                .then(Commands.literal("list").executes(context -> {
                    CommandSourceStack source = context.getSource();
                    List<Badge> badges = ZnakStore.badges();
                    source.sendSuccess(() -> Component.literal("Значки (" + badges.size() + "):")
                            .withStyle(ChatFormatting.AQUA), false);
                    for (Badge badge : badges) {
                        source.sendSuccess(() -> ZnakItems.prefix(badge).copy()
                                .append(Component.literal(badge.id + " · " + badge.name)), false);
                    }
                    return 1;
                })));

        dispatcher.register(Commands.literal("znakadmin")
                .requires(source -> source.hasPermission(2))
                .executes(context -> {
                    ZnakMenu.openAdmin(context.getSource().getPlayerOrException());
                    return 1;
                })
                .then(Commands.literal("menu").executes(context -> {
                    ZnakMenu.openAdmin(context.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("create")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("symbol", StringArgumentType.greedyString()).executes(context -> {
                                    String id = StringArgumentType.getString(context, "id");
                                    if (!id.matches("[a-zA-Z0-9_-]{1,32}")) {
                                        error(context.getSource(), "id: только латиница, цифры, _ и -, до 32 символов");
                                        return 0;
                                    }
                                    if (ZnakStore.byId(id) != null) {
                                        error(context.getSource(), "Такой значок уже есть: " + id);
                                        return 0;
                                    }
                                    String symbol = ZnakStore.cleanSymbol(StringArgumentType.getString(context, "symbol"));
                                    if (symbol.isEmpty()) {
                                        error(context.getSource(), "Нужен символ, например: ★ ✦ ⚔ ❤");
                                        return 0;
                                    }
                                    Badge badge = ZnakStore.create(id, symbol);
                                    success(context.getSource(), "Создан значок " + badge.id + " (" + badge.symbol + ")");
                                    return 1;
                                }))))
                .then(Commands.literal("name")
                        .then(Commands.argument("id", StringArgumentType.word()).suggests(BADGES)
                                .then(Commands.argument("name", StringArgumentType.greedyString()).executes(context -> {
                                    Badge badge = ZnakStore.byId(StringArgumentType.getString(context, "id"));
                                    if (badge == null) {
                                        error(context.getSource(), "Значок не найден");
                                        return 0;
                                    }
                                    String name = ZnakStore.trim(StringArgumentType.getString(context, "name"), 48);
                                    if (name.isEmpty()) {
                                        error(context.getSource(), "Название не может быть пустым");
                                        return 0;
                                    }
                                    badge.name = name;
                                    ZnakStore.saveBadges();
                                    success(context.getSource(), "Название значка " + badge.id + ": " + badge.name);
                                    return 1;
                                }))))
                .then(Commands.literal("color")
                        .then(Commands.argument("id", StringArgumentType.word()).suggests(BADGES)
                                .then(Commands.argument("color", StringArgumentType.greedyString()).executes(context -> {
                                    Badge badge = ZnakStore.byId(StringArgumentType.getString(context, "id"));
                                    if (badge == null) {
                                        error(context.getSource(), "Значок не найден");
                                        return 0;
                                    }
                                    String value = StringArgumentType.getString(context, "color").trim();
                                    String hex = ZnakColors.resolve(value);
                                    if (hex == null) {
                                        error(context.getSource(), "Не понял цвет: " + value
                                                + ". Можно словом (красный, жёлтый, голубой…) или #RRGGBB");
                                        return 0;
                                    }
                                    badge.color = hex;
                                    ZnakStore.saveBadges();
                                    success(context.getSource(), "Цвет значка " + badge.id + ": " + badge.color);
                                    return 1;
                                }))))
                .then(Commands.literal("symbol")
                        .then(Commands.argument("id", StringArgumentType.word()).suggests(BADGES)
                                .then(Commands.argument("symbol", StringArgumentType.greedyString()).executes(context -> {
                                    Badge badge = ZnakStore.byId(StringArgumentType.getString(context, "id"));
                                    if (badge == null) {
                                        error(context.getSource(), "Значок не найден");
                                        return 0;
                                    }
                                    String symbol = ZnakStore.cleanSymbol(StringArgumentType.getString(context, "symbol"));
                                    if (symbol.isEmpty()) {
                                        error(context.getSource(), "Нужен символ, например: ★ ✦ ⚔ ❤");
                                        return 0;
                                    }
                                    badge.symbol = symbol;
                                    ZnakStore.saveBadges();
                                    success(context.getSource(), "Символ значка " + badge.id + ": " + badge.symbol);
                                    return 1;
                                }))))
                .then(Commands.literal("icon")
                        .then(Commands.argument("id", StringArgumentType.word()).suggests(BADGES)
                                .then(Commands.argument("item", StringArgumentType.greedyString()).executes(context -> {
                                    Badge badge = ZnakStore.byId(StringArgumentType.getString(context, "id"));
                                    if (badge == null) {
                                        error(context.getSource(), "Значок не найден");
                                        return 0;
                                    }
                                    String itemId = StringArgumentType.getString(context, "item").trim();
                                    Item item;
                                    try {
                                        item = BuiltInRegistries.ITEM.get(new ResourceLocation(itemId));
                                    } catch (RuntimeException error) {
                                        error(context.getSource(), "Неверный id предмета: " + itemId);
                                        return 0;
                                    }
                                    if (item == Items.AIR) {
                                        error(context.getSource(), "Такого предмета нет: " + itemId);
                                        return 0;
                                    }
                                    badge.icon = itemId;
                                    ZnakStore.saveBadges();
                                    success(context.getSource(), "Иконка значка " + badge.id + ": " + badge.icon);
                                    return 1;
                                }))))
                .then(Commands.literal("avatar")
                        .then(Commands.argument("id", StringArgumentType.word()).suggests(BADGES)
                                .then(Commands.argument("file", StringArgumentType.greedyString()).executes(context -> {
                                    Badge badge = ZnakStore.byId(StringArgumentType.getString(context, "id"));
                                    if (badge == null) {
                                        error(context.getSource(), "Значок не найден");
                                        return 0;
                                    }
                                    String file = ZnakStore.cleanFileName(StringArgumentType.getString(context, "file"));
                                    if (file.isEmpty()) {
                                        error(context.getSource(), "Нужен файл .png или .jpg из config/znak/avatars/");
                                        return 0;
                                    }
                                    if (!Files.isRegularFile(ZnakStore.avatarsDir().resolve(file))) {
                                        error(context.getSource(), "Нет файла config/znak/avatars/" + file);
                                        return 0;
                                    }
                                    badge.avatar = file;
                                    ZnakStore.saveBadges();
                                    ZnakPack.build();
                                    success(context.getSource(), "Аватар значка " + badge.id + ": " + file);
                                    if (!ZnakStore.avatarServerStarted()) {
                                        warn(context.getSource(), "Раздача аватаров не запущена — проверьте порт в config/znak/config.json");
                                    } else if (ZnakStore.settings().publicUrl.isBlank()) {
                                        warn(context.getSource(), "Укажите адрес картинок: /znakadmin url http://ваш-ip:8123/");
                                    }
                                    return 1;
                                }))))
                .then(Commands.literal("url")
                        .then(Commands.argument("address", StringArgumentType.greedyString()).executes(context -> {
                            String address = StringArgumentType.getString(context, "address").trim();
                            if (!address.matches("https?://.+")) {
                                error(context.getSource(), "Адрес должен начинаться с http:// или https://");
                                return 0;
                            }
                            if (!address.endsWith("/")) {
                                address = address + "/";
                            }
                            ZnakStore.settings().publicUrl = address;
                            ZnakStore.saveSettings();
                            AvatarServer.start();
                            if (ZnakStore.avatarServerStarted()) {
                                success(context.getSource(), "Адрес аватаров: " + address);
                            } else {
                                warn(context.getSource(), "Адрес сохранён, но раздача не поднялась — порт занят?");
                            }
                            return 1;
                        })))
                .then(Commands.literal("pack")
                        .executes(context -> pack(context.getSource(), false))
                        .then(Commands.literal("apply").executes(context -> pack(context.getSource(), true))))
                .then(Commands.literal("delete")
                        .then(Commands.argument("id", StringArgumentType.word()).suggests(BADGES).executes(context -> {
                            String id = StringArgumentType.getString(context, "id");
                            List<ServerPlayer> affected = new ArrayList<>();
                            MinecraftServer server = context.getSource().getServer();
                            if (server != null) {
                                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                                    if (id.equalsIgnoreCase(ZnakStore.assignedId(player))) {
                                        affected.add(player);
                                    }
                                }
                            }
                            if (!ZnakStore.delete(id)) {
                                error(context.getSource(), "Значок не найден: " + id);
                                return 0;
                            }
                            for (ServerPlayer player : affected) {
                                refresh(player);
                            }
                            ZnakPack.build();
                            success(context.getSource(), "Значок удалён: " + id);
                            return 1;
                        })))
                .then(Commands.literal("reload").executes(context -> {
                    ZnakStore.load();
                    AvatarServer.start();
                    ZnakPack.build();
                    int count = ZnakStore.badges().size();
                    success(context.getSource(), "Конфиг перечитан, значков: " + count);
                    return 1;
                })));
    }

    private static void refresh(ServerPlayer player) {
        try {
            player.refreshTabListName();
        } catch (RuntimeException error) {
            com.mojang.logging.LogUtils.getLogger().warn("Не удалось обновить Tab у {}", player.getGameProfile().getName(), error);
        }
    }

    private static int pack(CommandSourceStack source, boolean apply) {
        ZnakPack.build();
        if (ZnakPack.file() == null) {
            error(source, "Пока нет значков с аватарами — добавьте картинку: /znakadmin avatar <id> файл.png");
            return 0;
        }
        String url = ZnakPack.packUrl();
        if (url == null) {
            warn(source, "Сначала задайте адрес: /znakadmin url http://ваш-ip:8123/");
            return 0;
        }
        String hash = ZnakPack.sha1();
        info(source, "Ресурспак значков: " + ZnakPack.glyphCount() + " картинок");
        info(source, "resource-pack=" + url);
        info(source, "resource-pack-sha1=" + hash);

        if (apply) {
            MinecraftServer server = source.getServer();
            if (server == null || !applyToServerProperties(server, url, hash)) {
                error(source, "Не удалось записать server.properties — вставьте две строки выше вручную");
                return 0;
            }
            success(source, "Записал в server.properties. Перезапустите сервер, чтобы игроки получили пак.");
        } else {
            info(source, "Добавьте «apply», чтобы мод сам записал это в server.properties");
        }
        return 1;
    }

    private static boolean applyToServerProperties(MinecraftServer server, String url, String hash) {
        try {
            Path file = server.getServerDirectory().toPath().resolve("server.properties");
            List<String> lines = Files.isRegularFile(file)
                    ? new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8))
                    : new ArrayList<>();
            if (Files.isRegularFile(file)) {
                Files.copy(file, file.resolveSibling("server.properties.bak"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            boolean packLine = false;
            boolean hashLine = false;
            for (int index = 0; index < lines.size(); index++) {
                if (lines.get(index).startsWith("resource-pack=")) {
                    lines.set(index, "resource-pack=" + url);
                    packLine = true;
                } else if (lines.get(index).startsWith("resource-pack-sha1=")) {
                    lines.set(index, "resource-pack-sha1=" + hash);
                    hashLine = true;
                }
            }
            if (!packLine) {
                lines.add("resource-pack=" + url);
            }
            if (!hashLine) {
                lines.add("resource-pack-sha1=" + hash);
            }
            Files.write(file, lines, StandardCharsets.UTF_8);
            return true;
        } catch (IOException error) {
            com.mojang.logging.LogUtils.getLogger().warn("Не удалось записать server.properties", error);
            return false;
        }
    }

    private static void info(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.GRAY), false);
    }

    private static void success(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.GREEN), false);
    }

    private static void warn(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.YELLOW), false);
    }

    private static void error(CommandSourceStack source, String text) {
        source.sendFailure(Component.literal(text));
    }

    private ZnakCommands() {
    }
}

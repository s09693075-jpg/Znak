package ru.multitool.znak;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public final class ZnakMenu extends AbstractContainerMenu {

    public enum Kind {
        CHOOSE,
        ADMIN
    }

    private static final int DISPLAY_SIZE = 54;

    private final ServerPlayer player;
    private final Kind kind;
    private final SimpleContainer display = new SimpleContainer(DISPLAY_SIZE);
    private final List<Badge> entries = new ArrayList<>();

    private ZnakMenu(int id, Inventory inventory, ServerPlayer player, Kind kind) {
        super(MenuType.GENERIC_9x6, id);
        this.player = player;
        this.kind = kind;
        refresh();
        for (int index = 0; index < DISPLAY_SIZE; index++) {
            addSlot(new DisplaySlot(display, index, 8 + (index % 9) * 18, 18 + (index / 9) * 18));
        }
    }

    private void refresh() {
        String assigned = ZnakStore.assignedId(player);
        display.clearContent();
        entries.clear();
        for (Badge badge : ZnakStore.badges()) {
            if (entries.size() >= DISPLAY_SIZE - 1) {
                break;
            }
            boolean selected = badge.id.equalsIgnoreCase(assigned);
            display.setItem(entries.size(), ZnakItems.icon(badge, selected));
            entries.add(badge);
        }

        ItemStack action;
        if (kind == Kind.CHOOSE) {
            action = new ItemStack(Items.BARRIER);
            action.setHoverName(Component.literal("Снять значок").withStyle(ChatFormatting.RED));
            setLore(action, List.of(Component.literal("Нажмите, чтобы убрать значок возле ника")));
        } else {
            action = new ItemStack(Items.BOOK);
            action.setHoverName(Component.literal("Команды админ-панели").withStyle(ChatFormatting.AQUA));
            setLore(action, List.of(
                    Component.literal("/znakadmin create <id> <символ>"),
                    Component.literal("/znakadmin name <id> <название>"),
                    Component.literal("/znakadmin color <id> #RRGGBB"),
                    Component.literal("/znakadmin symbol <id> <символ>"),
                    Component.literal("/znakadmin icon <id> minecraft:diamond"),
                    Component.literal("/znakadmin avatar <id> файл.png"),
                    Component.literal("/znakadmin delete <id>")));
        }
        display.setItem(DISPLAY_SIZE - 1, action);
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player who) {
        if (slotId < 0 || slotId >= DISPLAY_SIZE) {
            return;
        }
        if (kind == Kind.CHOOSE) {
            choose(slotId);
        } else {
            inspect(slotId);
        }
    }

    private void choose(int slotId) {
        if (slotId < entries.size()) {
            Badge badge = entries.get(slotId);
            if (badge.id.equalsIgnoreCase(ZnakStore.assignedId(player))) {
                ZnakStore.assign(player, null);
                message("Значок снят.", ChatFormatting.YELLOW);
            } else {
                ZnakStore.assign(player, badge.id);
                player.sendSystemMessage(Component.literal("Выбран значок: ")
                        .withStyle(ChatFormatting.GREEN)
                        .append(ZnakItems.prefix(badge))
                        .append(Component.literal(badge.name)));
            }
        } else if (slotId == DISPLAY_SIZE - 1) {
            ZnakStore.assign(player, null);
            message("Значок снят.", ChatFormatting.YELLOW);
        }
        player.refreshTabListName();
        refresh();
        broadcastChanges();
        refreshAllDisplayNames();
    }

    private void refreshAllDisplayNames() {
        try {
            net.minecraft.server.MinecraftServer server = player.getServer();
            if (server == null) {
                return;
            }
            for (ServerPlayer online : server.getPlayerList().getPlayers()) {
                online.refreshDisplayName();
                online.refreshTabListName();
            }
        } catch (RuntimeException error) {
            com.mojang.logging.LogUtils.getLogger().warn("Не удалось обновить отображаемые имена", error);
        }
    }

    private void inspect(int slotId) {
        if (slotId < entries.size()) {
            Badge badge = entries.get(slotId);
            message("id: " + badge.id + " · " + badge.name + " · " + ZnakItems.symbolOf(badge), ChatFormatting.AQUA);
            message("/znakadmin name " + badge.id + " <название>", ChatFormatting.GRAY);
            message("/znakadmin color " + badge.id + " #RRGGBB", ChatFormatting.GRAY);
            message("/znakadmin avatar " + badge.id + " файл.png", ChatFormatting.GRAY);
        } else {
            message("Нажмите на значок, чтобы увидеть его id и команды", ChatFormatting.GRAY);
        }
    }

    private void message(String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    @Override
    public boolean stillValid(Player player) {
        return player != null && player.isAlive();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    public static void openChoose(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, owner) -> new ZnakMenu(id, inventory, player, Kind.CHOOSE),
                Component.literal("Значок возле ника")));
    }

    public static void openAdmin(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, owner) -> new ZnakMenu(id, inventory, player, Kind.ADMIN),
                Component.literal("Значки: админ-панель")));
    }

    private static void setLore(ItemStack stack, List<Component> lore) {
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (Component line : lore) {
            list.add(net.minecraft.nbt.StringTag.valueOf(Component.Serializer.toJson(line)));
        }
        stack.getOrCreateTagElement("display").put("Lore", list);
    }

    private static final class DisplaySlot extends Slot {
        private DisplaySlot(net.minecraft.world.Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}

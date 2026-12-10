package ru.multitool.znak;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

public final class ZnakItems {

    private static final ResourceLocation FONT = new ResourceLocation("znak", "badges");

    public static String symbolOf(Badge badge) {
        String symbol = ZnakStore.cleanSymbol(badge.symbol);
        return symbol.isEmpty() ? "★" : symbol;
    }

    public static MutableComponent prefix(Badge badge) {
        String glyph = ZnakPack.glyphText(badge);
        if (glyph != null) {
            return Component.literal(glyph + " ").withStyle(Style.EMPTY.withFont(FONT));
        }
        MutableComponent result = Component.literal("");
        for (String part : ZnakStore.symbolParts(symbolOf(badge))) {
            result.append(Component.literal(part)
                    .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(badge.rgb())).withBold(true)));
        }
        result.append(Component.literal(" "));
        return result;
    }

    public static MutableComponent decorated(Badge badge, Component original) {
        if (original != null) {
            String text = original.getString();
            String glyph = ZnakPack.glyphText(badge);
            if ((glyph != null && text.startsWith(glyph)) || text.startsWith(symbolOf(badge))
                    || text.startsWith("[" + symbolOf(badge) + "]")) {
                return original.copy();
            }
        }
        MutableComponent result = prefix(badge).copy();
        if (original != null) {
            result.append(original.copy());
        }
        return result;
    }

    public static ItemStack icon(Badge badge, boolean selected) {
        ItemStack stack = null;
        String url = ZnakStore.avatarUrl(badge);
        if (url != null) {
            stack = skull(url, badge);
        }
        if (stack == null) {
            stack = new ItemStack(itemFor(badge.icon));
        }

        Component name = Component.literal(badge.name)
                .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(badge.rgb())).withBold(true));
        if (selected) {
            name = name.copy().append(Component.literal(" ✔").withStyle(ChatFormatting.GREEN));
        }
        stack.setHoverName(name);

        List<Component> lore = new ArrayList<>();
        lore.add(Component.literal("символ: " + symbolOf(badge)).withStyle(ChatFormatting.GRAY));
        lore.add(Component.literal("id: " + badge.id).withStyle(ChatFormatting.DARK_GRAY));
        if (badge.hasAvatar()) {
            lore.add(Component.literal("аватар: " + badge.avatar).withStyle(ChatFormatting.DARK_GRAY));
        }
        if (selected) {
            lore.add(Component.literal("✔ выбран — нажмите, чтобы снять").withStyle(ChatFormatting.GREEN));
        }
        applyLore(stack, lore);
        return stack;
    }

    private static Item itemFor(String id) {
        if (id == null || id.isBlank()) {
            return Items.PAPER;
        }
        try {
            Item item = BuiltInRegistries.ITEM.get(new ResourceLocation(id.trim()));
            return item == Items.AIR ? Items.PAPER : item;
        } catch (RuntimeException error) {
            return Items.PAPER;
        }
    }

    private static void applyLore(ItemStack stack, List<Component> lore) {
        ListTag list = new ListTag();
        for (Component line : lore) {
            list.add(net.minecraft.nbt.StringTag.valueOf(Component.Serializer.toJson(line)));
        }
        stack.getOrCreateTagElement("display").put("Lore", list);
    }

    private static ItemStack skull(String url, Badge badge) {
        try {
            ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
            CompoundTag owner = new CompoundTag();
            owner.putString("Name", badge.id);

            String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}";
            String base64 = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));

            CompoundTag texture = new CompoundTag();
            texture.putString("Value", base64);
            ListTag textures = new ListTag();
            textures.add(texture);

            CompoundTag properties = new CompoundTag();
            properties.put("textures", textures);
            owner.put("Properties", properties);

            stack.getOrCreateTag().put("SkullOwner", owner);
            return stack;
        } catch (RuntimeException error) {
            com.mojang.logging.LogUtils.getLogger().warn("Не удалось собрать голову с аватаром {}", url, error);
            return null;
        }
    }

    private ZnakItems() {
    }
}

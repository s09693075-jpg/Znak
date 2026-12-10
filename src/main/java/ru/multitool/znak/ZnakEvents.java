package ru.multitool.znak;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class ZnakEvents {

    @SubscribeEvent
    public void onNameFormat(PlayerEvent.NameFormat event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Badge badge = ZnakStore.badgeOf(player);
        if (badge == null) {
            return;
        }
        event.setDisplayname(ZnakItems.decorated(badge, event.getUsername()));
    }

    @SubscribeEvent
    public void onTabListNameFormat(PlayerEvent.TabListNameFormat event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Badge badge = ZnakStore.badgeOf(player);
        if (badge == null) {
            return;
        }
        Component base = event.getDisplayName();
        if (base == null) {
            base = Component.literal(player.getGameProfile().getName());
        }
        event.setDisplayName(ZnakItems.decorated(badge, base));
    }
}

package ru.multitool.znak;

import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

@Mod(ZnakMod.MOD_ID)
public final class ZnakMod {

    public static final String MOD_ID = "znak";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ZnakMod() {
        ZnakStore.load();
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new ZnakEvents());
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        ZnakCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        ZnakStore.load();
        ZnakPack.build();
        if (event.getServer().isDedicatedServer()) {
            AvatarServer.start();
        }
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        AvatarServer.stop();
    }
}

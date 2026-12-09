package de.draketsx.traincouplings.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.draketsx.traincouplings.TrainCouplings;
import de.draketsx.traincouplings.network.CoupleRequestPacket;
import de.draketsx.traincouplings.network.ModNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public final class ClientSetup {
    public static final KeyMapping COUPLE_KEY = new KeyMapping("key.train_couplings.couple",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.train_couplings");

    private ClientSetup() {}

    @Mod.EventBusSubscriber(modid = TrainCouplings.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(COUPLE_KEY);
        }
    }

    @Mod.EventBusSubscriber(modid = TrainCouplings.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void clientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            while (COUPLE_KEY.consumeClick()) {
                if (mc.player != null && mc.player.getVehicle() instanceof CarriageContraptionEntity) {
                    ModNetwork.CHANNEL.sendToServer(new CoupleRequestPacket());
                }
            }
        }
    }
}

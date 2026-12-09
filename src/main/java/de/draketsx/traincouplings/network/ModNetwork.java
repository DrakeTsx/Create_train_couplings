package de.draketsx.traincouplings.network;

import de.draketsx.traincouplings.TrainCouplings;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(TrainCouplings.MOD_ID, "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private ModNetwork() {}

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(CoupleRequestPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CoupleRequestPacket::encode)
                .decoder(CoupleRequestPacket::new)
                .consumerMainThread(CoupleRequestPacket::handle)
                .add();
        CHANNEL.messageBuilder(TrainSyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TrainSyncPacket::encode)
                .decoder(TrainSyncPacket::new)
                .consumerMainThread(TrainSyncPacket::handle)
                .add();
    }
}

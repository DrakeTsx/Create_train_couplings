package de.draketsx.traincouplings.network;

import de.draketsx.traincouplings.coupling.CouplingLogic;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> Server: Spieler hat im Fuehrerstand die Kuppel-Taste gedrueckt. */
public class CoupleRequestPacket {
    public CoupleRequestPacket() {}

    public CoupleRequestPacket(FriendlyByteBuf buf) {}

    public void encode(FriendlyByteBuf buf) {}

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        var player = ctx.get().getSender();
        if (player != null) CouplingLogic.tryCouple(player);
        ctx.get().setPacketHandled(true);
    }
}

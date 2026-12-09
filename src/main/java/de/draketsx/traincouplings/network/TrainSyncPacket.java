package de.draketsx.traincouplings.network;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TrainPacket;
import de.draketsx.traincouplings.client.ClientTrainSync;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Server -> Client: geaenderte Zuege (in Creates eigenem Format), entfernte Zug-IDs und
 * die neue Zuordnung der Wagen-Entities. Alles in einem Paket, damit der Client es
 * ohne Zwischenzustand uebernimmt.
 */
public class TrainSyncPacket {
    /** fresh = Entity wird neu gespawnt (gewendeter Wagen), sonst vorhandenes Carriage-Objekt behalten. */
    public record Rebind(int entityId, UUID trainId, int carriageIndex, boolean fresh) {}

    private final List<Train> trains;
    private final List<UUID> removed;
    private final List<Rebind> rebinds;

    private static Field trainField;

    public TrainSyncPacket(List<Train> trains, List<UUID> removed, List<Rebind> rebinds) {
        this.trains = trains;
        this.removed = removed;
        this.rebinds = rebinds;
    }

    public TrainSyncPacket(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        trains = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            TrainPacket tp = new TrainPacket(buf);
            trains.add(readTrain(tp));
        }
        removed = buf.readList(FriendlyByteBuf::readUUID);
        rebinds = buf.readList(b -> new Rebind(b.readVarInt(), b.readUUID(), b.readVarInt(), b.readBoolean()));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(trains.size());
        for (Train t : trains) new TrainPacket(t, true).write(buf);
        buf.writeCollection(removed, FriendlyByteBuf::writeUUID);
        buf.writeCollection(rebinds, (b, r) -> {
            b.writeVarInt(r.entityId());
            b.writeUUID(r.trainId());
            b.writeVarInt(r.carriageIndex());
            b.writeBoolean(r.fresh());
        });
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientTrainSync.apply(trains, removed, rebinds));
        ctx.get().setPacketHandled(true);
    }

    private static Train readTrain(TrainPacket tp) {
        try {
            if (trainField == null) {
                trainField = TrainPacket.class.getDeclaredField("train");
                trainField.setAccessible(true);
            }
            return (Train) trainField.get(tp);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Create-Version passt nicht zu Create: Train Couplings", e);
        }
    }
}

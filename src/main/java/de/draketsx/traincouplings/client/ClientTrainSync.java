package de.draketsx.traincouplings.client;

import com.simibubi.create.CreateClient;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.CarriageSyncData;
import com.simibubi.create.content.trains.entity.Train;
import de.draketsx.traincouplings.TrainCouplings;
import de.draketsx.traincouplings.network.TrainSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ClientTrainSync {
    private static Field carriageField;
    private static Method bindMethod;

    private ClientTrainSync() {}

    public static void apply(List<Train> trains, List<UUID> removed, List<TrainSyncPacket.Rebind> rebinds) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;

        // Creates Grafik (Flywheel) merkt sich die Drehgestell-Objekte eines Wagens. Deshalb die
        // vorhandenen Carriage-Objekte in den neuen Zug uebernehmen, statt sie zu ersetzen.
        Map<String, Carriage> keep = new HashMap<>();
        for (TrainSyncPacket.Rebind r : rebinds) {
            if (r.fresh()) continue;
            if (level.getEntity(r.entityId()) instanceof CarriageContraptionEntity cce && cce.getCarriage() != null)
                keep.put(r.trainId() + "/" + r.carriageIndex(), cce.getCarriage());
        }
        for (Train t : trains) {
            for (int i = 0; i < t.carriages.size(); i++) {
                Carriage old = keep.get(t.id + "/" + i);
                if (old != null) {
                    t.carriages.set(i, old);
                    old.setTrain(t);
                }
            }
            CreateClient.RAILWAYS.trains.put(t.id, t);
        }
        for (UUID id : removed) CreateClient.RAILWAYS.trains.remove(id);

        try {
            if (carriageField == null) {
                carriageField = CarriageContraptionEntity.class.getDeclaredField("carriage");
                carriageField.setAccessible(true);
                bindMethod = CarriageContraptionEntity.class.getDeclaredMethod("bindCarriage");
                bindMethod.setAccessible(true);
            }
            for (TrainSyncPacket.Rebind r : rebinds) {
                Entity e = level.getEntity(r.entityId());
                if (!(e instanceof CarriageContraptionEntity cce)) continue;
                cce.trainId = r.trainId();
                cce.carriageIndex = r.carriageIndex();
                if (!r.fresh() && cce.getCarriage() != null && keep.containsValue(cce.getCarriage()))
                    continue; // Carriage-Objekt bleibt dasselbe, gehoert jetzt nur zum neuen Zug
                carriageField.set(cce, null);
                bindMethod.invoke(cce);
                CarriageSyncData data = cce.getCarriageData();
                if (data != null && cce.getCarriage() != null) data.apply(cce, cce.getCarriage());
            }
        } catch (ReflectiveOperationException ex) {
            TrainCouplings.LOGGER.error("Konnte Zugwagen nach dem Kuppeln nicht neu zuordnen", ex);
        }
    }
}

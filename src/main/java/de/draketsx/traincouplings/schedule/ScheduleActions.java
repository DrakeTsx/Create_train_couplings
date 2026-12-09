package de.draketsx.traincouplings.schedule;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import de.draketsx.traincouplings.TrainCouplings;
import de.draketsx.traincouplings.coupling.CouplingLogic;
import de.draketsx.traincouplings.coupling.UnitRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Fahrplan-Bedingungen duerfen den Zug nicht direkt umbauen, weil Create in dem Moment ueber alle
 * Zuege iteriert. Sie stellen deshalb nur einen Auftrag ein; ausgefuehrt wird am Ende des Server-Ticks.
 */
@Mod.EventBusSubscriber(modid = TrainCouplings.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ScheduleActions {
    private ScheduleActions() {}

    private record Request(UUID train, boolean couple, int keepUnits) {}

    private static final Map<UUID, Request> pending = new LinkedHashMap<>();
    private static final Set<UUID> doneCouple = new HashSet<>();
    private static final Set<UUID> doneUncouple = new HashSet<>();
    private static final Map<UUID, String> lastResult = new HashMap<>();

    public static void requestCouple(Train t) { pending.put(t.id, new Request(t.id, true, 0)); }

    public static void requestUncouple(Train t, int keepUnits) { pending.put(t.id, new Request(t.id, false, keepUnits)); }

    public static boolean consumeDone(Train t, boolean couple) {
        return (couple ? doneCouple : doneUncouple).remove(t.id);
    }

    public static String lastResult(Train t) { return lastResult.getOrDefault(t.id, ""); }

    @SubscribeEvent
    public static void serverStarting(ServerStartingEvent e) {
        UnitRegistry.setServer(e.getServer());
        pending.clear();
        doneCouple.clear();
        doneUncouple.clear();
        lastResult.clear();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || pending.isEmpty()) return;
        List<Request> todo = new ArrayList<>(pending.values());
        pending.clear();
        for (Request r : todo) {
            Train t = Create.RAILWAYS.trains.get(r.train());
            if (t == null || t.invalid || t.carriages.isEmpty()) continue;
            ServerLevel level = levelOf(t);
            if (level == null) continue;
            try {
                if (r.couple()) {
                    String res = CouplingLogic.couple(t, level, null);
                    lastResult.put(t.id, res);
                    if ("coupled".equals(res)) doneCouple.add(t.id);
                } else {
                    int units = UnitRegistry.get().count(t);
                    int splitAt = UnitRegistry.get().indexAfterUnits(t, r.keepUnits());
                    String res = splitAt <= 0 || splitAt >= t.carriages.size() ? "nothing_coupled"
                            : CouplingLogic.splitForSchedule(t, splitAt);
                    lastResult.put(t.id, res);
                    // Nichts zu trennen oder erledigt: Fahrplan geht weiter
                    if ("decoupled".equals(res) && CouplingLogic.lastLiveTrain != null)
                        doneUncouple.add(CouplingLogic.lastLiveTrain.id);
                    else if (!"train_moving".equals(res) && !"failed".equals(res))
                        doneUncouple.add(t.id);
                    TrainCouplings.LOGGER.debug("Fahrplan-Trennen {}: {} Einheiten, bei Wagen {} -> {}", t.name.getString(), units, splitAt, res);
                }
            } catch (Exception ex) {
                TrainCouplings.LOGGER.error("Fahrplan-Aktion fehlgeschlagen fuer Zug " + t.name.getString(), ex);
                lastResult.put(t.id, "failed");
            }
        }
    }

    private static ServerLevel levelOf(Train t) {
        for (Carriage c : t.carriages) {
            CarriageContraptionEntity e = c.anyAvailableEntity();
            if (e != null && e.level() instanceof ServerLevel sl) return sl;
        }
        return null;
    }
}

package de.draketsx.traincouplings.debug;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.condition.ScheduleWaitCondition;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import de.draketsx.traincouplings.TrainCouplings;
import de.draketsx.traincouplings.schedule.CoupleCondition;
import de.draketsx.traincouplings.schedule.UncoupleCondition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Fahrplan-Szenario (nur Entwicklung): Zug A (fuehrt) kuppelt am Bahnhof Zug B (faehrt mit) an,
 * beide fahren gemeinsam nach "Mitte", trennen sich dort; B faehrt mit eigenem Fahrplan nach "Ost",
 * A faehrt nach "West".
 */
@Mod.EventBusSubscriber(modid = TrainCouplings.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ScheduleTestHarness {
    private static final boolean ENABLED = "schedule".equals(System.getProperty("train_couplings.scenario"));
    private static int tick = -1;
    private static MinecraftServer server;
    private static final int Y = CouplingTestHarness.Y;
    private static UUID aId, bId;
    private static Carriage aCarriage;
    private static final Map<String, Integer> seen = new HashMap<>();

    private static void log(String s) { TrainCouplings.LOGGER.info("[FAHRPLANTEST] " + s); }
    private static void fail(String s) { CouplingTestHarness.failures++; TrainCouplings.LOGGER.error("[FAHRPLANTEST] FAIL: " + s); }

    @SubscribeEvent
    public static void started(ServerStartedEvent e) {
        if (!ENABLED) return;
        server = e.getServer();
        CouplingTestHarness.level = server.overworld();
        tick = 0;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (!ENABLED || tick < 0 || e.phase != TickEvent.Phase.END) return;
        tick++;
        try {
            switch (tick) {
                case 1 -> CouplingTestHarness.buildTrack();
                case 30 -> build();
                case 50 -> nameStations();
                case 60 -> assemble();
                case 100 -> schedules();
                case 2400 -> finish();
                default -> {}
            }
            if (tick > 100 && tick % 40 == 0) status();
        } catch (Throwable t) {
            CouplingTestHarness.failures++;
            TrainCouplings.LOGGER.error("[FAHRPLANTEST] Exception bei Tick " + tick, t);
            finish();
        }
    }

    private static final Map<Integer, String> names = new LinkedHashMap<>();

    private static void namedStation(int x, boolean positive, String name) {
        CouplingTestHarness.station(x, positive);
        names.put(x, name);
    }

    private static void nameStations() {
        names.forEach((x, name) -> {
            if (CouplingTestHarness.level.getBlockEntity(new BlockPos(x, Y, 1)) instanceof StationBlockEntity sbe)
                log("Bahnhof " + name + " benannt: " + sbe.updateName(name));
        });
    }

    private static void build() {
        var level = CouplingTestHarness.level;
        namedStation(20, false, "A-Start");
        namedStation(21, true, "B-Start");
        // Wagen bauen, beide mit Steuerpulten in beide Richtungen (zweiseitig wie S-Bahn)
        CouplingTestHarness.carriage(20, -1, 18);
        CouplingTestHarness.carriage(21, +1, 24);
        // Lokfuehrer: Blaze zwischen zwei Steuerpulten (fahren in beide Richtungen)
        var blaze = AllBlocks.BLAZE_BURNER.getDefaultState()
                .setValue(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HEAT_LEVEL,
                        com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.SMOULDERING);
        level.setBlock(new BlockPos(17, Y + 3, 0), blaze, 3);
        level.setBlock(new BlockPos(16, Y + 3, 0), AllBlocks.TRAIN_CONTROLS.getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
        level.setBlock(new BlockPos(25, Y + 3, 0), blaze, 3);
        level.setBlock(new BlockPos(26, Y + 3, 0), AllBlocks.TRAIN_CONTROLS.getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST), 3);
        // Zielbahnhoefe (Richtung egal, nur Name zaehlt)
        namedStation(50, false, "Mitte");
        namedStation(75, false, "Ost");
        namedStation(4, true, "West");
        log("aufgebaut");
    }

    private static void assemble() {
        for (int x : new int[]{20, 21}) {
            if (CouplingTestHarness.level.getBlockEntity(new BlockPos(x, Y, 1)) instanceof StationBlockEntity sbe) {
                sbe.enterAssemblyMode(null);
                sbe.refreshAssemblyInfo();
                sbe.assemble(UUID.randomUUID());
            }
        }
        // Bahnhoefe nach der Montage wieder normal
        for (int x : new int[]{20, 21})
            if (CouplingTestHarness.level.getBlockEntity(new BlockPos(x, Y, 1)) instanceof StationBlockEntity sbe)
                sbe.exitAssemblyMode();
        log("Zuege: " + Create.RAILWAYS.trains.size());
    }

    private static ScheduleEntry entry(String station, ScheduleWaitCondition... conds) {
        ScheduleEntry e = new ScheduleEntry();
        DestinationInstruction d = new DestinationInstruction();
        d.getData().putString("Text", station);
        e.instruction = d;
        e.conditions = new ArrayList<>();
        for (ScheduleWaitCondition c : conds) e.conditions.add(new ArrayList<>(List.of(c)));
        return e;
    }

    private static void schedules() {
        Train a = CouplingTestHarness.trainAt(17);
        Train b = CouplingTestHarness.trainAt(24);
        aId = a.id;
        aCarriage = a.carriages.get(0);
        bId = b.id;
        a.name = net.minecraft.network.chat.Component.literal("Zug A");
        b.name = net.minecraft.network.chat.Component.literal("Zug B");

        CoupleCondition lead = new CoupleCondition();
        UncoupleCondition split = new UncoupleCondition();
        split.getData().putInt("Units", 1);
        Schedule sa = new Schedule();
        sa.cyclic = false;
        sa.entries.add(entry("A-Start", lead));
        sa.entries.add(entry("Mitte", split));
        sa.entries.add(entry("West"));

        CoupleCondition follow = new CoupleCondition();
        follow.getData().putInt("Mode", 1);
        Schedule sb = new Schedule();
        sb.cyclic = false;
        sb.entries.add(entry("B-Start", follow));
        sb.entries.add(entry("Ost"));

        b.runtime.setSchedule(sb, false);
        a.runtime.setSchedule(sa, false);
        log("Fahrplaene gesetzt (A fuehrt, B faehrt mit)");
    }

    private static String where(Train t) {
        StringBuilder sb = new StringBuilder();
        for (Carriage c : t.carriages) {
            var e = c.anyAvailableEntity();
            sb.append(e == null ? "?" : String.format("%.1f", e.getX())).append(" ");
        }
        return sb.toString().trim();
    }

    private static void status() {
        StringBuilder sb = new StringBuilder("t=" + tick + " Zuege=" + Create.RAILWAYS.trains.size());
        for (Train t : Create.RAILWAYS.trains.values()) {
            String dest = t.navigation.destination == null ? "-" : t.navigation.destination.name;
            sb.append(String.format(" [%s: %d Wagen x=(%s) Eintrag=%d %s Ziel=%s Fahrplan=%s speed=%.2f]",
                    t.name.getString(), t.carriages.size(), where(t), t.runtime.currentEntry, t.runtime.state,
                    dest, t.runtime.getSchedule() != null, t.speed));
        }
        log(sb.toString());
        // Meilensteine
        if (Create.RAILWAYS.trains.size() == 1) seen.putIfAbsent("gekuppelt", tick);
        if (seen.containsKey("gekuppelt") && Create.RAILWAYS.trains.size() == 2) seen.putIfAbsent("getrennt", tick);
    }

    private static void finish() {
        status();
        log("Meilensteine: " + seen);
        if (!seen.containsKey("gekuppelt")) fail("nie gekuppelt");
        if (!seen.containsKey("getrennt")) fail("nie getrennt");
        // B-Wagen soll im Osten sein, A-Wagen im Westen
        Double bx = null, ax = null;
        for (Train t : Create.RAILWAYS.trains.values()) {
            for (Carriage c : t.carriages) {
                var e = c.anyAvailableEntity();
                if (e == null) continue;
                if (c == aCarriage) ax = e.getX(); else bx = e.getX();
            }
        }
        log("Endposition A=" + ax + " B=" + bx);
        if (bx == null || bx < 60) fail("B ist nicht im Osten angekommen");
        if (ax == null || ax > 15) fail("A ist nicht im Westen angekommen");
        log(CouplingTestHarness.failures == 0 ? "ALLE TESTS BESTANDEN" : ("FEHLER: " + CouplingTestHarness.failures));
        tick = -100000;
        CouplingTestHarness.phase = "ende";
        if (server.isDedicatedServer()) server.halt(false);
    }
}

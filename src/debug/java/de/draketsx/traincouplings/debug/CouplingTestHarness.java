package de.draketsx.traincouplings.debug;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackShape;
import de.draketsx.traincouplings.TrainCouplings;
import de.draketsx.traincouplings.block.WallMountedDecoBlock;
import de.draketsx.traincouplings.coupling.CouplingLogic;
import de.draketsx.traincouplings.coupling.TrainReverser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;

import java.util.*;

/**
 * Nur Entwicklungsumgebung (eigenes Source-Set "debug", nicht in der JAR):
 * baut zwei Zuege auf, kuppelt Front-an-Front, trennt, kuppelt normal, trennt,
 * kuppelt Heck-an-Heck und prueft jedes Mal, dass nichts verrutscht und nichts verloren geht.
 */
@Mod.EventBusSubscriber(modid = TrainCouplings.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CouplingTestHarness {
    private static final boolean ENABLED = Boolean.getBoolean("train_couplings.selftest") && System.getProperty("train_couplings.scenario", "").isEmpty();
    private static int tick = -1;
    static ServerLevel level;
    private static MinecraftServer server;
    private static List<String> snapshot;
    static int failures = 0;
    static final int Y = -60;
    public static volatile String phase = "start";
    private static boolean waitingForPlayer;

    private static void log(String s) { TrainCouplings.LOGGER.info("[SELFTEST] " + s); }
    private static void fail(String s) { failures++; TrainCouplings.LOGGER.error("[SELFTEST] FAIL: " + s); }

    @SubscribeEvent
    public static void started(ServerStartedEvent e) {
        if (!ENABLED) return;
        server = e.getServer();
        level = server.overworld();
        tick = 0;
        waitingForPlayer = !server.isDedicatedServer();
        log("gestartet, warte auf Spieler=" + waitingForPlayer);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (!ENABLED || tick < 0 || e.phase != TickEvent.Phase.END) return;
        if (waitingForPlayer) {
            if (server.getPlayerList().getPlayers().isEmpty()) return;
            waitingForPlayer = false;
            tick = 0;
            log("Spieler da");
        }
        tick++;
        if (tick == 40) {
            for (var p : server.getPlayerList().getPlayers()) {
                p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                p.teleportTo(level, 21.0, Y + 3.5, 9.0, 180f, 15f);
            }
        }
        try {
            step();
        } catch (Throwable t) {
            failures++;
            TrainCouplings.LOGGER.error("[SELFTEST] Exception in Schritt bei Tick " + tick, t);
            finish();
        }
    }

    private static void step() {
        switch (tick) {
            case 1 -> buildTrack();
            case 30 -> buildTrains();
            case 60 -> assemble();
            case 85 -> seatPlayer();
            case 100 -> { checkTrains(2, "nach Montage"); snapshot = snap(); phase = "vor-kuppeln"; }
            case 130 -> { doCouple("Front-an-Front"); phase = "gekuppelt-FF"; }
            case 160 -> { checkTrains(1, "nach Front-an-Front"); compare("Front-an-Front (nach 60 Ticks)"); keyPress("Taste: Trennen"); phase = "getrennt-1"; }
            case 220 -> { checkTrains(2, "nach Trennen 1"); compare("Trennen 1"); keyPress("Taste: Kuppeln Heck-an-Front"); }
            case 280 -> { checkTrains(1, "nach Heck-an-Front"); compare("Heck-an-Front"); keyPress("Taste: Trennen 2"); }
            case 340 -> { checkTrains(2, "nach Trennen 2"); compare("Trennen 2"); reverseTrainA(); }
            case 380 -> { compare("A manuell gewendet"); doCouple("Heck-an-Heck"); }
            case 440 -> { checkTrains(1, "nach Heck-an-Heck"); compare("Heck-an-Heck"); checkChest(); startDrive(); phase = "fahrt-vor"; }
            case 500 -> { checkDrive("vorwaerts"); phase = "fahrt-rueck"; }
            case 560 -> { checkDrive("rueckwaerts"); checkTrains(1, "nach Fahrt"); checkChest(); finish(); }
            default -> {
                if (tick > 440 && tick < 480) drive(0.15);
                if (tick > 500 && tick < 540) drive(-0.15);
            }
        }
    }

    // -------------------------------------------------------------- Aufbau

    static void buildTrack() {
        // Reste frueherer Laeufe entfernen
        for (Train t : new ArrayList<>(Create.RAILWAYS.trains.values())) {
            for (Carriage c : t.carriages) c.forEachPresentEntity(net.minecraft.world.entity.Entity::discard);
            Create.RAILWAYS.removeTrain(t.id);
        }
        for (var en : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new AABB(-5, Y - 5, -5, 90, Y + 10, 5)))
            if (!(en instanceof net.minecraft.world.entity.player.Player)) en.discard();
        for (int cx = -1; cx <= 6; cx++) for (int cz = -1; cz <= 0; cz++) level.setChunkForced(cx, cz, true);
        for (int x = -2; x <= 82; x++) {
            for (int z = -2; z <= 3; z++) {
                level.setBlock(new BlockPos(x, Y - 1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = Y; y <= Y + 5; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        BlockState track = AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO);
        for (int x = 0; x <= 80; x++) level.setBlock(new BlockPos(x, Y, 0), track, 3);
        log("Gleis gelegt");
    }

    static void station(int x, boolean positive) {
        BlockPos p = new BlockPos(x, Y, 1);
        level.setBlock(p, AllBlocks.TRACK_STATION.getDefaultState(), 3);
        var be = level.getBlockEntity(p);
        CompoundTag t = be.saveWithoutMetadata();
        t.put("TargetTrack", NbtUtils.writeBlockPos(new BlockPos(0, 0, -1)));
        t.putBoolean("TargetDirection", positive);
        be.load(t);
        be.setChanged();
    }

    static void carriage(int frontCoupling, int dir, int controlsX) {
        // dir = Richtung vom Bahnhof weg (+1 / -1); Drehgestelle bei 1 und 4 Bloecken Abstand
        BlockState bogey = AllBlocks.SMALL_BOGEY.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X);
        int b1 = frontCoupling + dir, b2 = frontCoupling + 4 * dir, rear = frontCoupling + 5 * dir;
        level.setBlock(new BlockPos(b1, Y + 1, 0), bogey, 3);
        level.setBlock(new BlockPos(b2, Y + 1, 0), bogey, 3);
        for (int i = 1; i <= 4; i++)
            level.setBlock(new BlockPos(frontCoupling + i * dir, Y + 2, 0), AllBlocks.RAILWAY_CASING.getDefaultState(), 3);
        Direction out = dir > 0 ? Direction.WEST : Direction.EAST;      // Front zeigt zum Bahnhof
        level.setBlock(new BlockPos(frontCoupling, Y + 2, 0),
                TrainCouplings.SCHARFENBERG_COUPLING.get().defaultBlockState().setValue(WallMountedDecoBlock.FACING, out), 3);
        level.setBlock(new BlockPos(rear, Y + 2, 0),
                TrainCouplings.SCHARFENBERG_COUPLING.get().defaultBlockState().setValue(WallMountedDecoBlock.FACING, out.getOpposite()), 3);
        level.setBlock(new BlockPos(controlsX, Y + 3, 0),
                AllBlocks.TRAIN_CONTROLS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, dir > 0 ? Direction.EAST : Direction.WEST), 3);
        int minX = Math.min(frontCoupling, rear), maxX = Math.max(frontCoupling, rear) + 1;
        level.addFreshEntity(new SuperGlueEntity(level, new AABB(minX, Y + 1, 0, maxX, Y + 4, 1)));
    }

    private static void buildTrains() {
        // Zug A: Bahnhof bei x=20, faehrt nach -X auf; Zug B: Bahnhof bei x=21, nach +X
        station(20, false);
        station(21, true);
        carriage(20, -1, 18);
        carriage(21, +1, 24);
        // Sitz in Zug A fuer den Testspieler
        level.setBlock(new BlockPos(16, Y + 3, 0), AllBlocks.SEATS.get(net.minecraft.world.item.DyeColor.RED).getDefaultState(), 3);
        // Kiste mit Inhalt in Zug A
        BlockPos chest = new BlockPos(17, Y + 3, 0);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH), 3);
        if (level.getBlockEntity(chest) instanceof ChestBlockEntity c) {
            c.setItem(0, new ItemStack(Items.DIAMOND, 10));
            c.setItem(5, new ItemStack(Items.IRON_INGOT, 33));
        }
        log("Zuege aufgebaut");
    }

    private static void assemble() {
        for (int x : new int[]{20, 21}) {
            if (!(level.getBlockEntity(new BlockPos(x, Y, 1)) instanceof StationBlockEntity sbe)) {
                fail("kein Bahnhof bei " + x);
                continue;
            }
            log("Bahnhof " + x + ": Richtung " + sbe.getAssemblyDirection() + ", gueltig=" + sbe.edgePoint.hasValidTrack());
            sbe.enterAssemblyMode(null);
            sbe.refreshAssemblyInfo();
            sbe.assemble(UUID.randomUUID());
            try {
                var f = StationBlockEntity.class.getDeclaredField("lastException");
                f.setAccessible(true);
                Object ex = f.get(sbe);
                if (ex != null) log("Montage-Meldung " + x + ": " + ((Throwable) ex).getMessage());
            } catch (ReflectiveOperationException ignored) {}
        }
        log("Zuege nach Montage: " + Create.RAILWAYS.trains.size());
    }

    /** Simuliert die Kuppel-Taste des sitzenden Spielers, Blick Richtung +X (zu Zug B). */
    private static void keyPress(String what) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            // Dedizierter Server ohne Spieler: Kern-Funktionen direkt testen
            if (Create.RAILWAYS.trains.size() == 1) doDecouple(); else doCouple(what);
            return;
        }
        snapshot = snap();
        var p = server.getPlayerList().getPlayers().get(0);
        p.setYRot(-90f);
        p.setYHeadRot(-90f);
        p.setXRot(0f);
        int before = Create.RAILWAYS.trains.size();
        CouplingLogic.tryCouple(p);
        log(what + ": Zuege " + before + " -> " + Create.RAILWAYS.trains.size() + ", sitzt noch=" + (p.getVehicle() != null));
        compareNow(what + " (sofort)");
    }

    private static void seatPlayer() {
        var players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        var p = players.get(0);
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        Train a = trainAt(17);
        CarriageContraptionEntity e = a.carriages.get(0).anyAvailableEntity();
        int idx = -1;
        List<BlockPos> seats = e.getContraption().getSeats();
        for (int i = 0; i < seats.size(); i++) idx = i;
        if (idx < 0) { fail("kein Sitz in Zug A"); return; }
        e.addSittingPassenger(p, idx);
        log("Spieler sitzt in Zug A: " + (p.getVehicle() == e));
    }

    // -------------------------------------------------------------- Aktionen

    public static Train trainAt(double x) {
        Train best = null;
        double bestD = 1e9;
        for (Train t : Create.RAILWAYS.trains.values())
            for (Carriage c : t.carriages) {
                CarriageContraptionEntity e = c.anyAvailableEntity();
                if (e == null) continue;
                double d = Math.abs(e.getX() - x);
                if (d < bestD) { bestD = d; best = t; }
            }
        return best;
    }

    private static void doCouple(String what) {
        snapshot = snap();
        Train a = trainAt(17);
        String r = CouplingLogic.couple(a, level, null);
        log(what + " -> " + r);
        if (!"coupled".equals(r)) fail(what + " hat nicht gekuppelt: " + r);
        compareNow(what + " (sofort)");
    }

    private static void doDecouple() {
        snapshot = snap();
        Train t = Create.RAILWAYS.trains.values().iterator().next();
        Carriage c0 = t.carriages.get(0);
        CarriageContraptionEntity e = c0.anyAvailableEntity();
        CarriageContraption cc = (CarriageContraption) e.getContraption();
        BlockPos rearCoupling = null;
        for (Map.Entry<BlockPos, StructureBlockInfo> en : cc.getBlocks().entrySet())
            if (TrainCouplings.isCoupling(en.getValue().state().getBlock())
                    && en.getValue().state().getValue(WallMountedDecoBlock.FACING) == cc.getAssemblyDirection())
                rearCoupling = en.getKey();
        String r = CouplingLogic.decouple(e, rearCoupling);
        log("Trennen -> " + r);
        if (!"decoupled".equals(r)) fail("Trennen fehlgeschlagen: " + r);
        compareNow("Trennen (sofort)");
    }

    private static void reverseTrainA() {
        snapshot = snap();
        Train a = trainAt(17);
        if (!TrainReverser.canReverse(a)) { fail("A kann nicht gewendet werden"); return; }
        TrainReverser.reverse(a, level);
        for (Carriage c : a.carriages) c.alignEntity(level);
        log("A gewendet");
        compareNow("A gewendet (sofort)");
    }

    private static double startX;

    private static double gap() {
        Train t = Create.RAILWAYS.trains.values().iterator().next();
        var d0 = t.carriages.get(0).getDimensional(level);
        var d1 = t.carriages.get(1).getDimensional(level);
        return d0.trailingAnchor().distanceTo(d1.leadingAnchor());
    }

    private static void startDrive() {
        Train t = Create.RAILWAYS.trains.values().iterator().next();
        startX = t.carriages.get(0).anyAvailableEntity().getX();
        log(String.format("Abstand Drehgestelle zwischen den Wagen vor Fahrt: %.3f (Soll %d)", gap(), t.carriageSpacing.get(0)));
    }

    private static void drive(double speed) {
        for (Train t : Create.RAILWAYS.trains.values()) { t.speed = speed; t.targetSpeed = speed; }
    }

    private static void checkDrive(String what) {
        drive(0);
        Train t = Create.RAILWAYS.trains.values().iterator().next();
        double x = t.carriages.get(0).anyAvailableEntity().getX();
        double g = gap();
        log(String.format("Fahrt %s: Zug bewegt um %.2f Bloecke, Abstand %.3f (Soll %d), entgleist=%s",
                what, x - startX, g, t.carriageSpacing.get(0), t.derailed));
        if (Math.abs(x - startX) < 1) fail("Zug hat sich nicht bewegt (" + what + ")");
        if (Math.abs(g - t.carriageSpacing.get(0)) > 0.5) fail("Wagenabstand stimmt nicht nach Fahrt " + what);
        if (t.derailed) fail("entgleist bei Fahrt " + what);
        startX = x;
    }

    // -------------------------------------------------------------- Pruefungen

    /** Weltpositionen und Blickrichtung aller Kupplungen, Kisten und Steuerpulte aller Zuege. */
    private static List<String> snap() {
        List<String> out = new ArrayList<>();
        for (Train t : Create.RAILWAYS.trains.values())
            for (Carriage c : t.carriages) {
                CarriageContraptionEntity e = c.anyAvailableEntity();
                if (e == null) continue;
                for (Map.Entry<BlockPos, StructureBlockInfo> en : e.getContraption().getBlocks().entrySet()) {
                    BlockState s = en.getValue().state();
                    String name = s.getBlock().getDescriptionId();
                    boolean interesting = TrainCouplings.isCoupling(s.getBlock()) || s.getBlock() == Blocks.CHEST
                            || s.getBlock() == AllBlocks.TRAIN_CONTROLS.get() || s.getBlock() == AllBlocks.SMALL_BOGEY.get();
                    if (!interesting) continue;
                    Vec3 center = e.toGlobalVector(Vec3.atCenterOf(en.getKey()), 1);
                    String dir = "";
                    if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                        Direction f = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
                        Vec3 tip = e.toGlobalVector(Vec3.atCenterOf(en.getKey()).add(f.getStepX() * 0.4, 0, f.getStepZ() * 0.4), 1);
                        dir = String.format(" dir(%.1f,%.1f)", tip.x - center.x + 0.0, tip.z - center.z + 0.0).replace("-0.0", "0.0");
                    }
                    out.add(String.format("%s @(%.1f,%.1f,%.1f)%s", name, center.x, center.y, center.z, dir).replace("-0.0,", "0.0,"));
                }
            }
        Collections.sort(out);
        return out;
    }

    private static void compareNow(String what) { compareWith(snap(), what); }

    private static void compare(String what) { compareWith(snap(), what); snapshot = snap(); }

    private static void compareWith(List<String> now, String what) {
        if (snapshot == null) return;
        if (now.equals(snapshot)) {
            log("OK unveraendert: " + what + " (" + now.size() + " Bloecke)");
            return;
        }
        fail("Positionen veraendert: " + what);
        log("  vorher: " + snapshot);
        log("  jetzt:  " + now);
    }

    private static void checkTrains(int expected, String what) {
        int n = Create.RAILWAYS.trains.size();
        StringBuilder sb = new StringBuilder();
        for (Train t : Create.RAILWAYS.trains.values())
            sb.append(" [").append(t.name.getString()).append(": ").append(t.carriages.size()).append(" Wagen, derailed=")
              .append(t.derailed).append(", speed=").append(String.format("%.3f", t.speed)).append("]");
        log("Zuege " + what + ": " + n + sb);
        if (n != expected) fail("erwartet " + expected + " Zuege " + what + ", gefunden " + n);
        for (Train t : Create.RAILWAYS.trains.values()) if (t.derailed) fail("Zug entgleist " + what);
    }

    static void checkChest() {
        int diamonds = 0, iron = 0;
        for (Train t : Create.RAILWAYS.trains.values())
            for (Carriage c : t.carriages) {
                if (c.storage == null) continue;
                IItemHandler h = c.storage.getAllItems();
                for (int i = 0; i < h.getSlots(); i++) {
                    ItemStack st = h.getStackInSlot(i);
                    if (st.is(Items.DIAMOND)) diamonds += st.getCount();
                    if (st.is(Items.IRON_INGOT)) iron += st.getCount();
                }
            }
        log("Kisteninhalt: " + diamonds + " Diamanten, " + iron + " Eisen");
        if (diamonds != 10 || iron != 33) fail("Kisteninhalt veraendert");
    }

    private static void finish() {
        log(failures == 0 ? "ALLE TESTS BESTANDEN" : ("FEHLER: " + failures));
        tick = -100000;
        phase = "ende";
        if (server.isDedicatedServer()) server.halt(false);
    }
}

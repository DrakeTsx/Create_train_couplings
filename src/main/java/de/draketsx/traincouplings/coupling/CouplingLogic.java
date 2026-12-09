package de.draketsx.traincouplings.coupling;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.GlobalStation;
import de.draketsx.traincouplings.TrainCouplings;
import de.draketsx.traincouplings.block.WallMountedDecoBlock;
import de.draketsx.traincouplings.network.ModNetwork;
import de.draketsx.traincouplings.network.TrainSyncPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import javax.annotation.Nullable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Kuppeln und Trennen von Create-Zuegen ueber die Kupplungsbloecke.
 *
 * Ausrichtung: Create baut Zuege entlang der "assemblyDirection" auf. Wagen 0 ist vorne,
 * die Front eines Wagens zeigt also in -assemblyDirection, das Heck in +assemblyDirection.
 * Eine Kupplung am Zugende muss nach aussen zeigen.
 */
public final class CouplingLogic {
    private CouplingLogic() {}

    /** Wie weit die beiden Kupplungskoepfe hoechstens auseinander sein duerfen (Bloecke). */
    private static final double MAX_TIP_DISTANCE = 3.0;

    private static Field stressField;

    /** Nach dem letzten Trennen: der Teil, der den bisher laufenden Fahrplan weiterfaehrt. */
    public static Train lastLiveTrain;

    /** Gefundene Kupplung an einem Zugende. */
    private record End(Train train, boolean front, Block block, Vec3 tip) {}

    // ------------------------------------------------------------------ Kuppeln

    /**
     * Taste im Fuehrerstand: Blickt der Spieler auf eine gekuppelte Stelle seines Wagens, wird dort
     * getrennt (wie der Entkuppeln-Taster im Fuehrerstand einer S-Bahn). Sonst wird gekuppelt.
     */
    public static void tryCouple(ServerPlayer player) {
        if (!(player.getVehicle() instanceof CarriageContraptionEntity cce) || cce.getCarriage() == null) {
            msg(player, "not_on_train");
            return;
        }
        String dec = decoupleFacing(player, cce);
        if (dec != null) {
            msg(player, dec);
            if ("decoupled".equals(dec))
                player.level().playSound(null, player.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 0.8F, 0.9F);
            return;
        }
        String result = couple(cce.getCarriage().train, player.serverLevel(), player);
        msg(player, result);
        if ("coupled".equals(result))
            player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.4F, 1.6F);
    }

    /** Kern des Kuppelns. Gibt den Schluessel der Meldung zurueck ("coupled" bei Erfolg). */
    public static String couple(Train a, ServerLevel level, @Nullable ServerPlayer player) {
        if (!isStationary(a)) return "train_moving";

        boolean anyEnd = false;
        boolean partnerMoving = false;
        boolean wrongDirection = false;
        boolean wrongType = false;

        for (boolean front : new boolean[]{true, false}) {
            End ea = findEnd(a, front, level);
            if (ea == null) continue;
            anyEnd = true;

            for (Train b : new ArrayList<>(Create.RAILWAYS.trains.values())) {
                if (b == a || b.invalid || b.derailed || b.graph != a.graph || b.carriages.isEmpty()) continue;
                for (boolean frontB : new boolean[]{true, false}) {
                    End eb = findEnd(b, frontB, level);
                    if (eb == null || ea.tip.distanceTo(eb.tip) > MAX_TIP_DISTANCE) continue;
                    if (eb.block != ea.block) { wrongType = true; continue; }
                    if (!isStationary(b)) { partnerMoving = true; continue; }

                    List<Carriage> reversedCarriages = List.of();
                    // Einheiten des Partners vor dem Wenden merken
                    List<UnitRegistry.Unit> bUnits = new ArrayList<>(UnitRegistry.get().of(b));
                    if (front == frontB) {
                        // Front an Front oder Heck an Heck: den anderen Zug logisch umdrehen
                        // (wie eine S-Bahn-Einheit, die an beiden Enden kuppeln kann)
                        if (!TrainReverser.canReverse(b)) { wrongDirection = true; continue; }
                        TrainReverser.reverse(b, level);
                        java.util.Collections.reverse(bUnits);
                        reversedCarriages = new ArrayList<>(b.carriages);
                    }

                    // a bleibt der Zug (behaelt Fahrplan und Navigation), b wird vorne oder hinten angehaengt
                    double gap = ea.tip.distanceTo(eb.tip);
                    boolean ok = attach(a, b, front, gap, level, bUnits, Set.copyOf(reversedCarriages));
                    return ok ? "coupled" : "failed";
                }
            }
        }

        if (!anyEnd) return "no_coupling_at_end";
        if (wrongType) return "wrong_type";
        if (partnerMoving) return "other_moving";
        if (wrongDirection) return "wrong_direction";
        return "no_partner";
    }

    /** Sucht die aeusserste, nach aussen zeigende Kupplung am vorderen oder hinteren Zugende. */
    private static End findEnd(Train t, boolean front, Level level) {
        Carriage c = front ? t.carriages.get(0) : t.carriages.get(t.carriages.size() - 1);
        CarriageContraptionEntity cce = c.anyAvailableEntity();
        if (cce == null || cce.level() != level || !(cce.getContraption() instanceof CarriageContraption cc))
            return null;
        Direction out = front ? cc.getAssemblyDirection().getOpposite() : cc.getAssemblyDirection();

        BlockPos best = null;
        Block bestBlock = null;
        int bestCoord = Integer.MIN_VALUE;
        for (Map.Entry<BlockPos, StructureBlockInfo> e : cc.getBlocks().entrySet()) {
            BlockState state = e.getValue().state();
            if (!TrainCouplings.isCoupling(state.getBlock())) continue;
            if (state.getValue(WallMountedDecoBlock.FACING) != out) continue;
            BlockPos p = e.getKey();
            int coord = p.getX() * out.getStepX() + p.getY() * out.getStepY() + p.getZ() * out.getStepZ();
            if (coord > bestCoord) {
                bestCoord = coord;
                best = p;
                bestBlock = state.getBlock();
            }
        }
        if (best == null) return null;
        Vec3 local = Vec3.atCenterOf(best).add(out.getStepX() * 0.5, out.getStepY() * 0.5, out.getStepZ() * 0.5);
        return new End(t, front, bestBlock, cce.toGlobalVector(local, 1));
    }

    /**
     * Haengt other vorne (otherInFront) oder hinten an survivor an. survivor behaelt seinen
     * Fahrplan; der Fahrplan von other wird in dessen Einheit geparkt und kommt beim Trennen zurueck.
     * Der Abstand wird so gesetzt, dass sich die Kupplungskoepfe beruehren; Create zieht die Zuege
     * dann in wenigen Ticks zusammen.
     */
    private static boolean attach(Train survivor, Train other, boolean otherInFront, double tipGap, Level level,
                                  List<UnitRegistry.Unit> otherUnits, Set<Carriage> fresh) {
        if (!allLoaded(survivor) || !allLoaded(other)) return false;
        Train frontPart = otherInFront ? other : survivor;
        Train backPart = otherInFront ? survivor : other;

        Carriage frontLast = frontPart.carriages.get(frontPart.carriages.size() - 1);
        Carriage backFirst = backPart.carriages.get(0);
        Vec3 trailing = frontLast.getDimensional(level).trailingAnchor();
        Vec3 leading = backFirst.getDimensional(level).leadingAnchor();
        if (trailing == null || leading == null) return false;
        int spacing = Math.max(1, (int) Math.round(trailing.distanceTo(leading) - tipGap));

        List<Carriage> carriages = new ArrayList<>(frontPart.carriages);
        carriages.addAll(backPart.carriages);
        List<Integer> spacings = new ArrayList<>(frontPart.carriageSpacing);
        spacings.add(spacing);
        spacings.addAll(backPart.carriageSpacing);

        UnitRegistry.get().onAttach(survivor, other, otherInFront, otherUnits);

        survivor.carriages.clear();
        survivor.carriages.addAll(carriages);
        survivor.carriageSpacing.clear();
        survivor.carriageSpacing.addAll(spacings);
        other.carriages.clear();
        other.carriageSpacing.clear();
        resetStress(survivor);
        survivor.doubleEnded = survivor.doubleEnded || other.doubleEnded;
        survivor.updateSignalBlocks = true;

        GlobalStation station = other.getCurrentStation();
        if (station != null) station.cancelReservation(other);
        other.runtime.discardSchedule();

        Create.RAILWAYS.removeTrain(other.id);
        other.invalid = true;

        reindex(survivor);
        sync(List.of(survivor), List.of(other.id), fresh);
        return true;
    }

    // ------------------------------------------------------------------ Trennen

    public static void tryDecouple(ServerPlayer player, CarriageContraptionEntity cce, BlockPos localPos) {
        String result = decouple(cce, localPos);
        if (result == null) return;
        msg(player, result);
        if ("decoupled".equals(result))
            player.level().playSound(null, player.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 0.8F, 0.9F);
    }

    /**
     * Trennt an dem Ende des eigenen Wagens, auf das der Spieler blickt, wenn dort ein anderer Wagen
     * angekuppelt ist und an der Stelle eine Kupplung sitzt. null = dort ist nichts zu trennen.
     */
    @Nullable
    private static String decoupleFacing(ServerPlayer player, CarriageContraptionEntity cce) {
        if (!(cce.getContraption() instanceof CarriageContraption cc)) return null;
        Carriage carriage = cce.getCarriage();
        Train train = carriage.train;
        Direction asm = cc.getAssemblyDirection();
        Vec3 o = cce.toGlobalVector(Vec3.atCenterOf(BlockPos.ZERO), 1);
        Vec3 a = cce.toGlobalVector(Vec3.atCenterOf(BlockPos.ZERO).add(asm.getStepX(), 0, asm.getStepZ()), 1);
        Vec3 look = player.getLookAngle();
        boolean towardRear = look.x * (a.x - o.x) + look.z * (a.z - o.z) > 0;

        int index = train.carriages.indexOf(carriage);
        int splitAt = towardRear ? index + 1 : index;
        if (splitAt <= 0 || splitAt >= train.carriages.size()) return null;

        Carriage neighbour = train.carriages.get(towardRear ? index + 1 : index - 1);
        boolean couplingHere = hasOutwardCoupling(carriage, towardRear) || hasOutwardCoupling(neighbour, !towardRear);
        if (!couplingHere) return null;
        if (!isStationary(train)) return "train_moving";
        return split(train, splitAt) ? "decoupled" : "failed";
    }

    /** Hat der Wagen an seinem Heck (rear=true) bzw. seiner Front eine nach aussen zeigende Kupplung? */
    private static boolean hasOutwardCoupling(Carriage c, boolean rear) {
        CarriageContraptionEntity e = c.anyAvailableEntity();
        if (e == null || !(e.getContraption() instanceof CarriageContraption cc)) return false;
        Direction out = rear ? cc.getAssemblyDirection() : cc.getAssemblyDirection().getOpposite();
        for (StructureBlockInfo info : cc.getBlocks().values())
            if (TrainCouplings.isCoupling(info.state().getBlock()) && info.state().getValue(WallMountedDecoBlock.FACING) == out)
                return true;
        return false;
    }

    /** Kern des Trennens an der angeklickten Kupplung. null = keine Kupplung. */
    @Nullable
    public static String decouple(CarriageContraptionEntity cce, BlockPos localPos) {
        Carriage carriage = cce.getCarriage();
        if (carriage == null || !(cce.getContraption() instanceof CarriageContraption cc)) return null;
        Train train = carriage.train;
        StructureBlockInfo info = cc.getBlocks().get(localPos);
        if (info == null || !TrainCouplings.isCoupling(info.state().getBlock())) return null;
        if (!isStationary(train)) return "train_moving";

        Direction facing = info.state().getValue(WallMountedDecoBlock.FACING);
        Direction asm = cc.getAssemblyDirection();
        int index = train.carriages.indexOf(carriage);
        int splitAt;
        if (facing == asm.getOpposite()) splitAt = index;       // Kupplung an der Wagenfront
        else if (facing == asm) splitAt = index + 1;            // Kupplung am Wagenheck
        else return "not_at_carriage_end";
        if (splitAt <= 0 || splitAt >= train.carriages.size()) return "nothing_coupled";
        return split(train, splitAt) ? "decoupled" : "failed";
    }

    /** Fuer den Fahrplan: Teilt den Zug bei Wagen-Index splitAt, falls er steht. */
    public static String splitForSchedule(Train train, int splitAt) {
        if (!isStationary(train)) return "train_moving";
        return split(train, splitAt) ? "decoupled" : "failed";
    }

    /** Teilt den Zug: Wagen ab Index splitAt bilden einen neuen Zug. */
    private static boolean split(Train train, int splitAt) {
        if (!allLoaded(train)) return false;
        int size = train.carriages.size();

        List<Carriage> tail = new ArrayList<>(train.carriages.subList(splitAt, size));
        // carriageSpacing[i] liegt zwischen Wagen i und i+1
        List<Integer> tailSpacing = new ArrayList<>(train.carriageSpacing.subList(splitAt, size - 1));

        Train newTrain = new Train(UUID.randomUUID(), train.owner, train.graph, tail, tailSpacing,
                hasBackwardControls(tail));
        newTrain.name = Component.literal(train.name.getString() + " (2)");
        newTrain.icon = train.icon;
        newTrain.mapColorIndex = train.mapColorIndex;

        // Einheiten verteilen, solange der Zug noch vollstaendig ist
        UnitRegistry.SplitResult units = UnitRegistry.get().onSplit(train, newTrain, splitAt);

        train.carriages.subList(splitAt, size).clear();
        train.carriageSpacing.subList(splitAt - 1, size - 1).clear();
        resetStress(train);
        train.doubleEnded = hasBackwardControls(train.carriages);
        train.updateSignalBlocks = true;
        newTrain.updateSignalBlocks = true;

        // Fahrplaene: jeder Teil bekommt den Fahrplan seiner Einheit
        lastLiveTrain = units.liveInRear() ? newTrain : train;
        if (units.liveInRear()) {
            // der laufende Fahrplan (und Name) gehoert zum hinteren Teil
            newTrain.runtime.read(train.runtime.write());
            newTrain.name = train.name;
            train.runtime.discardSchedule();
            train.name = Component.literal(newTrain.name.getString() + " (2)");
            if (units.frontSchedule() != null) UnitRegistry.restore(train, units.frontSchedule());
        } else if (units.rearSchedule() != null) {
            UnitRegistry.restore(newTrain, units.rearSchedule());
        }

        Create.RAILWAYS.addTrain(newTrain);
        reindex(train);
        reindex(newTrain);
        newTrain.collectInitiallyOccupiedSignalBlocks();
        sync(List.of(train, newTrain), List.of(), Set.of());
        return true;
    }

    // ------------------------------------------------------------------ Hilfen

    private static boolean hasBackwardControls(List<Carriage> carriages) {
        for (Carriage c : carriages) {
            CarriageContraptionEntity e = c.anyAvailableEntity();
            if (e != null && e.getContraption() instanceof CarriageContraption cc && cc.hasBackwardControls())
                return true;
        }
        return false;
    }

    private static boolean isStationary(Train t) {
        return Math.abs(t.speed) < 0.01 && !t.derailed && allLoaded(t);
    }

    private static boolean allLoaded(Train t) {
        for (Carriage c : t.carriages)
            if (c.anyAvailableEntity() == null) return false;
        return !t.carriages.isEmpty();
    }

    /** Wagen und Entities an den (neuen) Zug binden und Positionsdaten neu senden lassen. */
    private static void reindex(Train t) {
        for (int i = 0; i < t.carriages.size(); i++) {
            Carriage c = t.carriages.get(i);
            c.setTrain(t);
            final int idx = i;
            c.forEachPresentEntity(e -> {
                e.trainId = t.id;
                e.carriageIndex = idx;
                e.syncCarriage();
                if (e.getCarriageData() != null) e.getCarriageData().setDirty(true);
            });
        }
    }

    private static void resetStress(Train t) {
        try {
            if (stressField == null) {
                stressField = Train.class.getDeclaredField("stress");
                stressField.setAccessible(true);
            }
            stressField.set(t, new double[t.carriageSpacing.size()]);
        } catch (ReflectiveOperationException e) {
            TrainCouplings.LOGGER.error("Konnte Zugspannung nicht zuruecksetzen", e);
        }
    }

    private static void sync(List<Train> changed, List<UUID> removed, Set<Carriage> fresh) {
        List<TrainSyncPacket.Rebind> rebinds = new ArrayList<>();
        for (Train t : changed)
            for (int i = 0; i < t.carriages.size(); i++) {
                final int idx = i;
                Carriage c = t.carriages.get(i);
                c.forEachPresentEntity(e -> rebinds.add(new TrainSyncPacket.Rebind(e.getId(), t.id, idx, fresh.contains(c))));
            }
        ModNetwork.CHANNEL.send(PacketDistributor.ALL.noArg(), new TrainSyncPacket(changed, removed, rebinds));
    }

    private static void msg(ServerPlayer p, String key) {
        p.displayClientMessage(Component.translatable("message.train_couplings." + key), true);
    }
}

package de.draketsx.traincouplings.coupling;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Merkt sich, aus welchen Einheiten ein gekuppelter Zug besteht (wie Triebzuege einer S-Bahn),
 * jeweils mit Wagenzahl und dem Fahrplan der Einheit. Der Fahrplan, den der Zug gerade faehrt,
 * gehoert zur "live"-Einheit; die anderen Einheiten haben ihren Fahrplan geparkt (stash).
 * Beim Trennen bekommt jeder Teil seinen eigenen Fahrplan zurueck.
 */
public class UnitRegistry extends SavedData {
    private static final String NAME = "train_couplings_units";

    public static final class Unit {
        public int size;
        public boolean live;
        @Nullable public CompoundTag stash;

        Unit(int size, boolean live, @Nullable CompoundTag stash) {
            this.size = size;
            this.live = live;
            this.stash = stash;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("Size", size);
            t.putBoolean("Live", live);
            if (stash != null) t.put("Stash", stash);
            return t;
        }

        static Unit load(CompoundTag t) {
            return new Unit(t.getInt("Size"), t.getBoolean("Live"), t.contains("Stash") ? t.getCompound("Stash") : null);
        }
    }

    private final Map<UUID, List<Unit>> units = new HashMap<>();
    private static MinecraftServer server;

    public static void setServer(MinecraftServer s) { server = s; }

    public static UnitRegistry get() {
        return server.overworld().getDataStorage().computeIfAbsent(UnitRegistry::load, UnitRegistry::new, NAME);
    }

    /** Einheiten des Zuges; unbekannte Zuege bestehen aus einer einzigen Einheit. */
    public List<Unit> of(Train t) {
        List<Unit> list = units.get(t.id);
        int total = list == null ? 0 : list.stream().mapToInt(u -> u.size).sum();
        if (list == null || total != t.carriages.size() || list.stream().noneMatch(u -> u.live)) {
            if (list != null) de.draketsx.traincouplings.TrainCouplings.LOGGER.debug("[Einheiten] zurueckgesetzt fuer {}: {} vs {} Wagen", t.name.getString(), describe(list), t.carriages.size());
            list = new ArrayList<>(List.of(new Unit(t.carriages.size(), true, null)));
            units.put(t.id, list);
            setDirty();
        }
        return list;
    }

    /** Fahrplan eines Zuges zum Parken vorbereiten: an einer Wartebedingung geht es danach mit dem naechsten Eintrag weiter. */
    public static CompoundTag stashOf(Train t) {
        if (t.runtime.getSchedule() == null) {
            CompoundTag tag = new CompoundTag();
            tag.putString("TCName", net.minecraft.network.chat.Component.Serializer.toJson(t.name));
            return tag;
        }
        CompoundTag tag = t.runtime.write();
        tag.putString("TCName", net.minecraft.network.chat.Component.Serializer.toJson(t.name));
        if (t.runtime.state == ScheduleRuntime.State.POST_TRANSIT) {
            tag.putInt("CurrentEntry", t.runtime.currentEntry + 1);
            tag.putString("State", ScheduleRuntime.State.PRE_TRANSIT.name());
            tag.putIntArray("ConditionProgress", new int[0]);
            tag.put("ConditionContext", new ListTag());
        }
        return tag;
    }

    /** survivor nimmt other auf (vorne oder hinten). Der Fahrplan von other wird geparkt. */
    public void onAttach(Train survivor, Train other, boolean otherInFront, List<Unit> otherUnitsBefore) {
        List<Unit> mine = of(survivor);
        List<Unit> theirs = new ArrayList<>();
        for (Unit u : otherUnitsBefore) {
            Unit c = new Unit(u.size, false, u.stash);
            if (u.live) c.stash = stashOf(other);
            theirs.add(c);
        }
        List<Unit> merged = new ArrayList<>();
        if (otherInFront) { merged.addAll(theirs); merged.addAll(mine); }
        else { merged.addAll(mine); merged.addAll(theirs); }
        units.put(survivor.id, merged);
        units.remove(other.id);
        de.draketsx.traincouplings.TrainCouplings.LOGGER.debug("[Einheiten] angekuppelt: {} -> {}", survivor.name.getString(), describe(merged));
        setDirty();
    }

    public void onReverse(Train t) {
        Collections.reverse(of(t));
        setDirty();
    }

    /**
     * Teilt die Einheitenliste bei Wagen-Index splitAt. Gibt zurueck, ob der hintere Teil die
     * live-Einheit enthaelt (dann gehoert der laufende Fahrplan ihm).
     */
    public SplitResult onSplit(Train front, Train rear, int splitAt) {
        List<Unit> all = of(front);
        List<Unit> f = new ArrayList<>(), r = new ArrayList<>();
        int pos = 0;
        for (Unit u : all) {
            if (pos + u.size <= splitAt) f.add(u);
            else if (pos >= splitAt) r.add(u);
            else {
                int inFront = splitAt - pos;
                f.add(new Unit(inFront, u.live, u.stash));
                r.add(new Unit(u.size - inFront, false, null));
            }
            pos += u.size;
        }
        boolean liveInRear = r.stream().anyMatch(u -> u.live);
        de.draketsx.traincouplings.TrainCouplings.LOGGER.debug("[Einheiten] trennen bei {}: alle={} vorne={} hinten={}", splitAt, describe(all), describe(f), describe(r));
        CompoundTag frontNew = null, rearNew = null;
        if (liveInRear) frontNew = promote(f);
        else rearNew = promote(r);
        units.put(front.id, f);
        units.put(rear.id, r);
        setDirty();
        return new SplitResult(liveInRear, frontNew, rearNew);
    }

    public record SplitResult(boolean liveInRear, @Nullable CompoundTag frontSchedule, @Nullable CompoundTag rearSchedule) {}

    /** Gespeicherten Fahrplan und Namen einer Einheit auf einen Zug uebertragen. */
    public static void restore(Train t, CompoundTag stash) {
        if (stash.contains("Schedule")) t.runtime.read(stash);
        if (stash.contains("TCName")) {
            var name = net.minecraft.network.chat.Component.Serializer.fromJson(stash.getString("TCName"));
            if (name != null) t.name = name;
        }
    }

    /** Erste Einheit mit geparktem Fahrplan wird zur live-Einheit; deren Fahrplan wird zurueckgegeben. */
    @Nullable
    private static CompoundTag promote(List<Unit> list) {
        for (Unit u : list) u.live = false;
        for (Unit u : list) {
            if (u.stash != null) {
                CompoundTag s = u.stash;
                u.stash = null;
                u.live = true;
                return s;
            }
        }
        if (!list.isEmpty()) list.get(0).live = true;
        return null;
    }

    /** Wagenindex nach den vorderen n Einheiten (fuer "Trennen" im Fahrplan). */
    public int indexAfterUnits(Train t, int n) {
        int idx = 0, i = 0;
        for (Unit u : of(t)) {
            if (i++ >= n) break;
            idx += u.size;
        }
        return idx;
    }

    public int count(Train t) { return of(t).size(); }

    static String describe(List<Unit> l) {
        StringBuilder sb = new StringBuilder("[");
        for (Unit u : l) sb.append(u.size).append(u.live ? "L" : "").append(u.stash != null ? "S" : "").append(' ');
        return sb.append(']').toString();
    }

    // ------------------------------------------------------------------ Speichern

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        units.forEach((id, us) -> {
            CompoundTag e = new CompoundTag();
            e.putUUID("Train", id);
            ListTag ul = new ListTag();
            for (Unit u : us) ul.add(u.save());
            e.put("Units", ul);
            list.add(e);
        });
        tag.put("Trains", list);
        return tag;
    }

    public static UnitRegistry load(CompoundTag tag) {
        UnitRegistry r = new UnitRegistry();
        ListTag list = tag.getList("Trains", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompound(i);
            List<Unit> us = new ArrayList<>();
            ListTag ul = e.getList("Units", Tag.TAG_COMPOUND);
            for (int j = 0; j < ul.size(); j++) us.add(Unit.load(ul.getCompound(j)));
            r.units.put(e.getUUID("Train"), us);
        }
        return r;
    }
}

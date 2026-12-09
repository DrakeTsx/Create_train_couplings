package de.draketsx.traincouplings.coupling;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.minecart.TrainCargoManager;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import de.draketsx.traincouplings.TrainCouplings;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Dreht einen Create-Zug logisch um, ohne dass er sich in der Welt bewegt:
 * Front und Heck tauschen, wie bei einer S-Bahn-Einheit, die an beiden Enden kuppeln kann.
 *
 * Pro Wagen wird der Inhalt um 180 Grad um die senkrechte Achse gedreht und der Ursprung
 * auf das andere Drehgestell gelegt. Da Create die Ausrichtung eines Wagens aus der Lage
 * seiner Drehgestelle berechnet, gleichen sich beide Drehungen aus: der Wagen sieht danach
 * genauso aus und steht an derselben Stelle, Create haelt ihn aber fuer umgekehrt aufgegleist.
 */
public final class TrainReverser {
    private TrainReverser() {}

    private static Field bogeyPointsField, bogeyLeadingField;
    private static Method setContraptionMethod;

    /** Prueft, ob der Zug sicher umgedreht werden kann. */
    public static boolean canReverse(Train train) {
        if (train.graph == null) return false;
        for (Carriage c : train.carriages) {
            if (!(c.anyAvailableEntity() != null && c.anyAvailableEntity().getContraption() instanceof CarriageContraption))
                return false;
            if (c.presentInMultipleDimensions()) return false;
            for (CarriageBogey b : bogeys(c)) {
                if (b.isUpsideDown()) return false;
                for (TravellingPoint p : points(b)) if (p.edge == null || p.node1 == null || p.node2 == null) return false;
            }
        }
        return true;
    }

    /** Dreht den Zug um. Vorher {@link #canReverse} pruefen. */
    public static void reverse(Train train, ServerLevel level) {
        for (Carriage c : train.carriages) reverseCarriage(c, level, train);
        Collections.reverse(train.carriages);
        Collections.reverse(train.carriageSpacing);
        train.speed = 0;
        train.targetSpeed = 0;
        if (train.navigation.destination != null) train.navigation.cancelNavigation();
        train.updateSignalBlocks = true;
    }

    /** Wagen-Entities bei allen Clients neu erscheinen lassen, damit sie den gedrehten Inhalt bekommen. */
    public static void respawnForClients(List<Carriage> carriages, ServerLevel level) {
        for (Carriage c : carriages)
            c.forEachPresentEntity(e -> {
                var chunks = level.getChunkSource();
                chunks.broadcast(e, new ClientboundRemoveEntitiesPacket(e.getId()));
                chunks.broadcast(e, e.getAddEntityPacket());
                var data = e.getEntityData().getNonDefaultValues();
                if (data != null) chunks.broadcast(e, new ClientboundSetEntityDataPacket(e.getId(), data));
                chunks.broadcast(e, new ClientboundSetPassengersPacket(e));
            });
    }

    // ------------------------------------------------------------------ einzelner Wagen

    private static void reverseCarriage(Carriage c, ServerLevel level, Train train) {
        CarriageContraptionEntity cce = c.anyAvailableEntity();
        CarriageContraption cc = (CarriageContraption) cce.getContraption();
        Direction asm = cc.getAssemblyDirection();
        int spacing = c.isOnTwoBogeys() ? c.bogeySpacing : 0;
        BlockPos pivot = BlockPos.ZERO.relative(asm, spacing);
        Transform tf = new Transform(pivot, spacing, level.holderLookup(Registries.BLOCK));

        // Wageninhalt
        CompoundTag tag = cc.writeNBT(false);
        tf.contraption(tag);
        CompoundTag storageTag = new CompoundTag();
        if (c.storage != null) {
            c.storage.write(storageTag, false);
            tf.storage(storageTag);
        }
        CarriageContraption fresh = new CarriageContraption();
        fresh.readNBT(level, tag, false);
        if (c.storage != null) {
            TrainCargoManager cargo = new TrainCargoManager();
            cargo.read(storageTag, false, fresh);
            c.storage = cargo;
        }
        setContraption(cce, fresh);
        fresh.swapStorageAfterAssembly(cce);

        // Drehgestelle: Reihenfolge tauschen, Messpunkte tauschen und umdrehen
        if (c.isOnTwoBogeys()) {
            CarriageBogey first = c.bogeys.getFirst();
            CarriageBogey second = c.bogeys.getSecond();
            c.bogeys.setFirst(second);
            c.bogeys.setSecond(first);
            setLeading(second, true);
            setLeading(first, false);
        }
        for (CarriageBogey b : bogeys(c)) {
            Couple<TravellingPoint> pts = points(b);
            TravellingPoint lead = pts.getFirst();
            TravellingPoint trail = pts.getSecond();
            lead.reverse(train.graph);
            trail.reverse(train.graph);
            pts.setFirst(trail);
            pts.setSecond(lead);
        }
        c.updateContraptionAnchors();
        c.alignEntity(level);
    }

    private static List<CarriageBogey> bogeys(Carriage c) {
        List<CarriageBogey> list = new ArrayList<>(2);
        list.add(c.bogeys.getFirst());
        if (c.isOnTwoBogeys()) list.add(c.bogeys.getSecond());
        return list;
    }

    @SuppressWarnings("unchecked")
    private static Couple<TravellingPoint> points(CarriageBogey b) {
        try {
            if (bogeyPointsField == null) {
                bogeyPointsField = CarriageBogey.class.getDeclaredField("points");
                bogeyPointsField.setAccessible(true);
            }
            return (Couple<TravellingPoint>) bogeyPointsField.get(b);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Create-Version passt nicht (CarriageBogey.points)", e);
        }
    }

    private static void setLeading(CarriageBogey b, boolean leading) {
        try {
            if (bogeyLeadingField == null) {
                bogeyLeadingField = CarriageBogey.class.getDeclaredField("isLeading");
                bogeyLeadingField.setAccessible(true);
            }
            bogeyLeadingField.setBoolean(b, leading);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Create-Version passt nicht (CarriageBogey.isLeading)", e);
        }
    }

    private static void setContraption(AbstractContraptionEntity e, Contraption c) {
        try {
            if (setContraptionMethod == null) {
                setContraptionMethod = AbstractContraptionEntity.class.getDeclaredMethod("setContraption", Contraption.class);
                setContraptionMethod.setAccessible(true);
            }
            setContraptionMethod.invoke(e, c);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Create-Version passt nicht (setContraption)", ex);
        }
    }

    // ------------------------------------------------------------------ NBT-Umrechnung

    /**
     * Drehung um 180 Grad um die senkrechte Achse durch die Mitte des Blocks {@code pivot},
     * danach liegt {@code pivot} im Ursprung: p' = pivot - p (x und z), y bleibt.
     */
    static final class Transform {
        final BlockPos pivot;
        final int spacing;
        final HolderGetter<Block> blocks;

        Transform(BlockPos pivot, int spacing, HolderGetter<Block> blocks) {
            this.pivot = pivot;
            this.spacing = spacing;
            this.blocks = blocks;
        }

        BlockPos pos(BlockPos p) {
            return new BlockPos(pivot.getX() - p.getX(), p.getY(), pivot.getZ() - p.getZ());
        }

        double vx(double x) { return pivot.getX() + 1 - x; }
        double vz(double z) { return pivot.getZ() + 1 - z; }

        CompoundTag posTag(CompoundTag t) {
            return NbtUtils.writeBlockPos(pos(NbtUtils.readBlockPos(t)));
        }

        void posKey(CompoundTag parent, String key) {
            if (parent.contains(key, Tag.TAG_COMPOUND)) parent.put(key, posTag(parent.getCompound(key)));
        }

        void eachCompound(CompoundTag parent, String listKey, java.util.function.Consumer<CompoundTag> f) {
            if (!parent.contains(listKey, Tag.TAG_LIST)) return;
            ListTag list = parent.getList(listKey, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) f.accept(list.getCompound(i));
        }

        void posList(CompoundTag parent, String listKey) {
            if (!parent.contains(listKey, Tag.TAG_LIST)) return;
            ListTag list = parent.getList(listKey, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) list.set(i, posTag(list.getCompound(i)));
        }

        void swap(CompoundTag t, String a, String b) {
            boolean va = t.getBoolean(a), vb = t.getBoolean(b);
            t.putBoolean(a, vb);
            t.putBoolean(b, va);
        }

        void contraption(CompoundTag tag) {
            // Bloecke (Palette + Liste)
            if (!tag.contains("Blocks", Tag.TAG_COMPOUND))
                throw new IllegalStateException("Altes Blockformat im Wagen, kann nicht umdrehen");
            CompoundTag blocksTag = tag.getCompound("Blocks");
            ListTag palette = blocksTag.getList("Palette", Tag.TAG_COMPOUND);
            for (int i = 0; i < palette.size(); i++) {
                BlockState s = NbtUtils.readBlockState(blocks, palette.getCompound(i));
                palette.set(i, NbtUtils.writeBlockState(s.rotate(Rotation.CLOCKWISE_180)));
            }
            ListTag list = blocksTag.getList("BlockList", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag c = list.getCompound(i);
                c.putLong("Pos", pos(BlockPos.of(c.getLong("Pos"))).asLong());
            }

            eachCompound(tag, "CapturedMultiblocks", c -> { posKey(c, "Controller"); posList(c, "Parts"); });
            eachCompound(tag, "Actors", c -> posKey(c, "Pos"));
            eachCompound(tag, "Interactors", c -> posKey(c, "Pos"));
            eachCompound(tag, "Superglue", this::box);
            posList(tag, "Seats");
            eachCompound(tag, "SubContraptions", c -> {
                CompoundTag loc = c.getCompound("Location");
                posKey(loc, "Pos");
                if (loc.contains("Face")) {
                    Direction d = Direction.from3DDataValue(loc.getInt("Face"));
                    if (d.getAxis().isHorizontal()) loc.putInt("Face", d.getOpposite().get3DDataValue());
                }
            });
            if (tag.contains("BoundsFront", Tag.TAG_LIST)) {
                ListTag b = tag.getList("BoundsFront", Tag.TAG_FLOAT);
                if (b.size() == 6) {
                    float x1 = b.getFloat(0), y1 = b.getFloat(1), z1 = b.getFloat(2);
                    float x2 = b.getFloat(3), y2 = b.getFloat(4), z2 = b.getFloat(5);
                    float nx1 = (float) vx(Math.max(x1, x2)), nx2 = (float) vx(Math.min(x1, x2));
                    float nz1 = (float) vz(Math.max(z1, z2)), nz2 = (float) vz(Math.min(z1, z2));
                    ListTag nb = new ListTag();
                    for (float f : new float[]{nx1, Math.min(y1, y2), nz1, nx2, Math.max(y1, y2), nz2})
                        nb.add(FloatTag.valueOf(f));
                    tag.put("BoundsFront", nb);
                }
            }
            storage(tag);

            // Wagen-spezifisch: vorne/hinten tauschen
            swap(tag, "FrontControls", "BackControls");
            swap(tag, "FrontBlazeConductor", "BackBlazeConductor");
            eachCompound(tag, "ConductorSeats", c -> { posKey(c, "Pos"); swap(c, "Forward", "Backward"); });
            if (tag.contains("SoundQueue", Tag.TAG_COMPOUND)) {
                CompoundTag sq = tag.getCompound("SoundQueue");
                eachCompound(sq, "Sources", c -> { posKey(c, "Pos"); c.putInt("Tick", spacing - c.getInt("Tick")); });
            }
        }

        void storage(CompoundTag tag) {
            eachCompound(tag, "items", c -> posKey(c, "pos"));
            eachCompound(tag, "fluids", c -> posKey(c, "pos"));
            posList(tag, "interactable_positions");
        }

        void box(CompoundTag c) {
            ListTag from = c.getList("From", Tag.TAG_DOUBLE);
            ListTag to = c.getList("To", Tag.TAG_DOUBLE);
            if (from.size() != 3 || to.size() != 3) return;
            double x1 = from.getDouble(0), x2 = to.getDouble(0), z1 = from.getDouble(2), z2 = to.getDouble(2);
            ListTag nf = new ListTag(), nt = new ListTag();
            nf.add(DoubleTag.valueOf(vx(Math.max(x1, x2))));
            nf.add(DoubleTag.valueOf(Math.min(from.getDouble(1), to.getDouble(1))));
            nf.add(DoubleTag.valueOf(vz(Math.max(z1, z2))));
            nt.add(DoubleTag.valueOf(vx(Math.min(x1, x2))));
            nt.add(DoubleTag.valueOf(Math.max(from.getDouble(1), to.getDouble(1))));
            nt.add(DoubleTag.valueOf(vz(Math.min(z1, z2))));
            c.put("From", nf);
            c.put("To", nt);
        }
    }

    static void log(String s) { TrainCouplings.LOGGER.info("[Kupplung] " + s); }
}

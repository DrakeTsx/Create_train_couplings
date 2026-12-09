package de.draketsx.traincouplings.schedule;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.condition.ScheduleWaitCondition;
import de.draketsx.traincouplings.TrainCouplings;
import net.createmod.catnip.data.Pair;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Fahrplan-Bedingung "Kuppeln" mit zwei Rollen:
 * <ul>
 *   <li>Fuehren: Der Zug wartet, bis ein passender Zug direkt davor oder dahinter steht, kuppelt ihn
 *       an und faehrt mit diesem Fahrplan weiter.</li>
 *   <li>Mitfahren: Der Zug wartet nur darauf, angekuppelt zu werden. Sein Fahrplan ruht, bis er
 *       wieder abgekuppelt wird, und geht dann mit dem naechsten Eintrag weiter.</li>
 * </ul>
 */
public class CoupleCondition extends ScheduleWaitCondition {
    public static final ResourceLocation ID = new ResourceLocation(TrainCouplings.MOD_ID, "couple");

    public CoupleCondition() {
        data.putInt("Mode", 0);
    }

    private boolean follow() {
        return intData("Mode") % 2 == 1;
    }

    @Override
    public boolean tickCompletion(Level level, Train train, CompoundTag context) {
        if (follow()) return false; // wird vom fuehrenden Zug angekuppelt
        if (ScheduleActions.consumeDone(train, true)) return true;
        int cd = context.getInt("Cooldown");
        if (cd > 0) {
            context.putInt("Cooldown", cd - 1);
            return false;
        }
        context.putInt("Cooldown", 10);
        String last = ScheduleActions.lastResult(train);
        if (!last.equals(context.getString("Last"))) {
            context.putString("Last", last);
            requestStatusToUpdate(context);
        }
        ScheduleActions.requestCouple(train);
        return false;
    }

    @Override
    public Pair<ItemStack, Component> getSummary() {
        return Pair.of(new ItemStack(TrainCouplings.SCHARFENBERG_COUPLING.get()),
                Component.translatable("train_couplings.schedule.condition.couple." + (follow() ? "follow" : "lead")));
    }

    @Override
    public java.util.List<Component> getTitleAs(String type) {
        return com.google.common.collect.ImmutableList.of(
                Component.translatable("train_couplings.schedule.condition.couple"),
                Component.translatable("train_couplings.schedule.condition.couple." + (follow() ? "follow" : "lead"))
                        .withStyle(net.minecraft.ChatFormatting.DARK_AQUA));
    }

    @Override
    @net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
    public void initConfigurationWidgets(com.simibubi.create.foundation.gui.ModularGuiLineBuilder builder) {
        builder.addSelectionScrollInput(0, 121, (i, l) -> i.forOptions(java.util.List.of(
                        Component.translatable("train_couplings.schedule.condition.couple.lead"),
                        Component.translatable("train_couplings.schedule.condition.couple.follow")))
                .titled(Component.translatable("train_couplings.schedule.condition.couple.mode")), "Mode");
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public MutableComponent getWaitingStatus(Level level, Train train, CompoundTag tag) {
        return Component.translatable("train_couplings.schedule.condition.couple.status" + (follow() ? "_follow" : ""));
    }
}

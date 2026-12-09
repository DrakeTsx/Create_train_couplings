package de.draketsx.traincouplings.schedule;

import com.google.common.collect.ImmutableList;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.condition.ScheduleWaitCondition;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import de.draketsx.traincouplings.TrainCouplings;
import net.createmod.catnip.data.Pair;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.List;

/**
 * Fahrplan-Bedingung "Trennen": Die vorderen N Einheiten behalten diesen Fahrplan, die hinteren
 * werden abgekuppelt und fahren mit ihrem eigenen Fahrplan weiter (falls sie einen hatten).
 */
public class UncoupleCondition extends ScheduleWaitCondition {
    public static final ResourceLocation ID = new ResourceLocation(TrainCouplings.MOD_ID, "uncouple");

    public UncoupleCondition() {
        data.putInt("Units", 1);
    }

    private int keepUnits() {
        return Math.max(1, intData("Units"));
    }

    @Override
    public boolean tickCompletion(Level level, Train train, CompoundTag context) {
        if (ScheduleActions.consumeDone(train, false)) return true;
        if (context.getBoolean("Requested") && context.getInt("Cooldown") > 0) {
            context.putInt("Cooldown", context.getInt("Cooldown") - 1);
            return false;
        }
        context.putBoolean("Requested", true);
        context.putInt("Cooldown", 10);
        ScheduleActions.requestUncouple(train, keepUnits());
        return false;
    }

    @Override
    public Pair<ItemStack, Component> getSummary() {
        return Pair.of(new ItemStack(TrainCouplings.COUPLING_WRENCH.get()),
                Component.translatable("train_couplings.schedule.condition.uncouple.summary", keepUnits()));
    }

    @Override
    public List<Component> getTitleAs(String type) {
        return ImmutableList.of(
                Component.translatable("train_couplings.schedule.condition.uncouple"),
                Component.translatable("train_couplings.schedule.condition.uncouple.keep", keepUnits())
                        .withStyle(ChatFormatting.DARK_AQUA));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void initConfigurationWidgets(ModularGuiLineBuilder builder) {
        builder.addScrollInput(0, 50, (i, l) -> {
            i.titled(Component.translatable("train_couplings.schedule.condition.uncouple.units"))
                    .withRange(1, 10);
            i.lockedTooltipX = -15;
            i.lockedTooltipY = 35;
        }, "Units");
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public MutableComponent getWaitingStatus(Level level, Train train, CompoundTag tag) {
        return Component.translatable("train_couplings.schedule.condition.uncouple.status");
    }
}

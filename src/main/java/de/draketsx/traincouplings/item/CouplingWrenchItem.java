package de.draketsx.traincouplings.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Kupplungsschluessel: Rechtsklick auf eine Kupplung am stehenden Zug trennt dort. */
public class CouplingWrenchItem extends Item {
    public CouplingWrenchItem(Properties props) {
        super(props);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.train_couplings.coupling_wrench.tooltip").withStyle(ChatFormatting.GRAY));
    }
}

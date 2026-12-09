package de.draketsx.traincouplings.coupling;

import com.simibubi.create.api.behaviour.interaction.MovingInteractionBehaviour;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.draketsx.traincouplings.item.CouplingWrenchItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

/** Rechtsklick mit dem Kupplungsschluessel auf eine Kupplung an einem Zug. */
public class CouplingInteraction extends MovingInteractionBehaviour {
    @Override
    public boolean handlePlayerInteraction(Player player, InteractionHand hand, BlockPos localPos,
                                           AbstractContraptionEntity entity) {
        if (!(player.getItemInHand(hand).getItem() instanceof CouplingWrenchItem)) return false;
        if (player.level().isClientSide) return true;
        if (entity instanceof CarriageContraptionEntity cce && player instanceof ServerPlayer sp)
            CouplingLogic.tryDecouple(sp, cce, localPos);
        return true;
    }
}

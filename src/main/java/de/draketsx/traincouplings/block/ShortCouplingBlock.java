package de.draketsx.traincouplings.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Kurzkupplung zwischen fest verbundenen Wagen. Keine Umschaltung. */
public class ShortCouplingBlock extends WallMountedDecoBlock {
    public ShortCouplingBlock(Properties props) {
        super(props, 4, 5, 0, 12, 11, 16);
        registerDefaultState(baseDefault());
    }

    @Override
    protected BooleanProperty toggleProperty(boolean sneaking) {
        return null;
    }
}

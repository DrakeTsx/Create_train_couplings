package de.draketsx.traincouplings.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Digitale Automatische Kupplung (DAK) fuer Gueterwagen. Klick: E-Kupplung an/aus. */
public class DacCouplingBlock extends WallMountedDecoBlock {
    public static final BooleanProperty TOGGLE = BooleanProperty.create("contacts");

    public DacCouplingBlock(Properties props) {
        super(props, 1, 2, 0, 15, 16, 16);
        registerDefaultState(baseDefault()
                .setValue(TOGGLE, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(TOGGLE);
    }

    @Override
    protected BooleanProperty toggleProperty(boolean sneaking) {
        return TOGGLE;
    }
}

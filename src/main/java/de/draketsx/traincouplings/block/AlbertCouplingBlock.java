package de.draketsx.traincouplings.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Albertkupplung (Strassenbahn). Klick: Kuppelstange eingesteckt/entfernt. */
public class AlbertCouplingBlock extends WallMountedDecoBlock {
    public static final BooleanProperty TOGGLE = BooleanProperty.create("bar");

    public AlbertCouplingBlock(Properties props) {
        super(props, 4, 5, 0, 12, 11, 16);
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

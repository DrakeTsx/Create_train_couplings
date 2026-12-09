package de.draketsx.traincouplings.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Russische SA-3. Klick: Entkupplungshebel angehoben/abgesenkt. */
public class Sa3CouplingBlock extends WallMountedDecoBlock {
    public static final BooleanProperty TOGGLE = BooleanProperty.create("lever_raised");

    public Sa3CouplingBlock(Properties props) {
        super(props, 1, 3, 0, 15, 16, 16);
        registerDefaultState(baseDefault()
                .setValue(TOGGLE, false));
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

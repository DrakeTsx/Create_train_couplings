package de.draketsx.traincouplings.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** UIC-Schraubenkupplung mit Zughaken. Klick: Bremsschlaeuche an/aus. */
public class ScrewCouplingBlock extends WallMountedDecoBlock {
    public static final BooleanProperty HOSES = BooleanProperty.create("hoses");

    public ScrewCouplingBlock(Properties props) {
        super(props, 3, 0, 2, 13, 12, 16);
        registerDefaultState(baseDefault()
                .setValue(HOSES, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(HOSES);
    }

    @Override
    protected BooleanProperty toggleProperty(boolean sneaking) {
        return HOSES;
    }
}

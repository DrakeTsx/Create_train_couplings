package de.draketsx.traincouplings.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Seitenpuffer. Wie beim Vorbild (UIC): in Blickrichtung auf die Stirnseite ist der
 * rechte Puffer gewoelbt, der linke flach. Klick schaltet zwischen flach und gewoelbt.
 */
public class BufferBlock extends WallMountedDecoBlock {
    public static final BooleanProperty CONVEX = BooleanProperty.create("convex");

    public BufferBlock(Properties props) {
        super(props, 1.5, 2.5, 1, 14.5, 13.5, 16);
        registerDefaultState(baseDefault()
                .setValue(CONVEX, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CONVEX);
    }

    @Override
    protected BooleanProperty toggleProperty(boolean sneaking) {
        return CONVEX;
    }
}

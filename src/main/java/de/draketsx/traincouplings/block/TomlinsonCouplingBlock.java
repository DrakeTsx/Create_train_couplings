package de.draketsx.traincouplings.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Tomlinson-Kupplung (US-U-Bahnen). Klick: E-Teil an/aus. */
public class TomlinsonCouplingBlock extends WallMountedDecoBlock {
    public static final BooleanProperty CONTACTS = BooleanProperty.create("contacts");

    public TomlinsonCouplingBlock(Properties props) {
        super(props, 1, 0, 0, 15, 15, 16);
        registerDefaultState(baseDefault().setValue(CONTACTS, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CONTACTS);
    }

    @Override
    protected BooleanProperty toggleProperty(boolean sneaking) {
        return CONTACTS;
    }
}

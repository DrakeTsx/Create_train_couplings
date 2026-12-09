package de.draketsx.traincouplings.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Japanische Shibata-Kupplung (Shinkansen, Triebzuege). Klick: E-Kupplung an/aus. */
public class ShibataCouplingBlock extends WallMountedDecoBlock {
    public static final BooleanProperty CONTACTS = BooleanProperty.create("contacts");

    public ShibataCouplingBlock(Properties props) {
        super(props, 1.5, 0, 0, 14.5, 14, 16);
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

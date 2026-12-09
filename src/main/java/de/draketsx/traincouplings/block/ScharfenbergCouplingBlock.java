package de.draketsx.traincouplings.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Scharfenbergkupplung (z. B. S-Bahn Hamburg). Klick: Schutzkappe, Shift-Klick: E-Kontakt. */
public class ScharfenbergCouplingBlock extends WallMountedDecoBlock {
    public static final BooleanProperty COVERED = BooleanProperty.create("covered");
    public static final BooleanProperty CONTACTS = BooleanProperty.create("contacts");

    public ScharfenbergCouplingBlock(Properties props) {
        super(props, 2, 0, 0, 14, 14, 16);
        registerDefaultState(baseDefault()
                .setValue(COVERED, false)
                .setValue(CONTACTS, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(COVERED, CONTACTS);
    }

    @Override
    protected BooleanProperty toggleProperty(boolean sneaking) {
        return sneaking ? CONTACTS : COVERED;
    }
}

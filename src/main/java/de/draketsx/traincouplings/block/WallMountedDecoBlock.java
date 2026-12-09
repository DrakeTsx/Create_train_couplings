package de.draketsx.traincouplings.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/**
 * Basis fuer alle Kupplungen/Puffer: wird an die Stirnseite eines Wagens gesetzt
 * (wie eine Wandfackel). FACING zeigt vom Wagen weg, also in Fahrtrichtung nach aussen.
 * Rechtsklick mit leerer Hand schaltet eine Variante um (rein optisch).
 */
public abstract class WallMountedDecoBlock extends HorizontalDirectionalBlock implements SimpleWaterloggedBlock {
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    /** Hoehenstufe: 0 = -8 px, 1 = -4 px, 2 = normal, 3 = +4 px, 4 = +8 px. */
    public static final IntegerProperty HEIGHT = IntegerProperty.create("height", 0, 4);
    public static final int DEFAULT_HEIGHT = 2;

    private final Map<Direction, VoxelShape[]> shapes = new EnumMap<>(Direction.class);

    /** Form fuer FACING = NORTH in Pixeln (0..16), Wagen liegt im Sueden (z = 16). */
    protected WallMountedDecoBlock(Properties props, double x1, double y1, double z1, double x2, double y2, double z2) {
        super(props);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            VoxelShape[] arr = new VoxelShape[5];
            for (int h = 0; h < 5; h++) {
                double off = (h - DEFAULT_HEIGHT) * 4;
                double ny1 = Math.max(0, Math.min(15, y1 + off));
                double ny2 = Math.max(ny1 + 1, Math.min(16, y2 + off));
                arr[h] = rotate(x1, ny1, z1, x2, ny2, z2, d);
            }
            shapes.put(d, arr);
        }
    }

    /** Grundzustand mit Standardhoehe, fuer registerDefaultState in den Unterklassen. */
    protected BlockState baseDefault() {
        return stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(WATERLOGGED, false)
                .setValue(HEIGHT, DEFAULT_HEIGHT);
    }

    private static VoxelShape rotate(double x1, double y1, double z1, double x2, double y2, double z2, Direction d) {
        return switch (d) {
            case SOUTH -> Block.box(16 - x2, y1, 16 - z2, 16 - x1, y2, 16 - z1);
            case EAST -> Block.box(16 - z2, y1, x1, 16 - z1, y2, x2);
            case WEST -> Block.box(z1, y1, 16 - x2, z2, y2, 16 - x1);
            default -> Block.box(x1, y1, z1, x2, y2, z2);
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WATERLOGGED, HEIGHT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        Direction facing = face.getAxis().isHorizontal() ? face : ctx.getHorizontalDirection().getOpposite();
        boolean water = ctx.getLevel().getFluidState(ctx.getClickedPos()).getType() == Fluids.WATER;
        BlockState state = defaultBlockState().setValue(FACING, facing).setValue(WATERLOGGED, water);
        // Hoehe von einem Nachbarn (links/rechts) uebernehmen, damit Puffer und Kupplung fluchten
        for (Direction side : new Direction[]{facing.getClockWise(), facing.getCounterClockWise()}) {
            BlockState n = ctx.getLevel().getBlockState(ctx.getClickedPos().relative(side));
            if (n.getBlock() instanceof WallMountedDecoBlock && n.getValue(FACING) == facing) {
                return state.setValue(HEIGHT, n.getValue(HEIGHT));
            }
        }
        return state;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        VoxelShape[] arr = shapes.get(state.getValue(FACING));
        return arr == null ? Shapes.block() : arr[state.getValue(HEIGHT)];
    }

    /** Welche Eigenschaft beim Rechtsklick umgeschaltet wird (null = keine). */
    protected abstract BooleanProperty toggleProperty(boolean sneaking);

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (isWrench(held)) {
            // oberer Teil angeklickt = hoeher, unterer Teil = tiefer
            double rel = hit.getLocation().y - pos.getY();
            int h = state.getValue(HEIGHT);
            double center = (8 + (h - DEFAULT_HEIGHT) * 4) / 16.0;
            int nh = Math.max(0, Math.min(4, rel >= center ? h + 1 : h - 1));
            if (!level.isClientSide) {
                if (nh != h) {
                    level.setBlock(pos, state.setValue(HEIGHT, nh), 3);
                    level.playSound(null, pos, getSoundType(state, level, pos, player).getPlaceSound(),
                            net.minecraft.sounds.SoundSource.BLOCKS, 0.7F, 1.4F);
                }
                int px = (nh - DEFAULT_HEIGHT) * 4;
                player.displayClientMessage(Component.translatable("message.train_couplings.height",
                        (px > 0 ? "+" : "") + px), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!held.isEmpty()) return InteractionResult.PASS;
        BooleanProperty prop = toggleProperty(player.isShiftKeyDown());
        if (prop == null) return InteractionResult.PASS;
        if (!level.isClientSide) {
            level.setBlock(pos, state.cycle(prop), 3);
            level.playSound(null, pos, getSoundType(state, level, pos, player).getHitSound(),
                    net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.2F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static final TagKey<Item> WRENCHES = ItemTags.create(new ResourceLocation("forge", "tools/wrench"));
    private static final ResourceLocation CREATE_WRENCH = new ResourceLocation("create", "wrench");

    /** Create-Schraubenschluessel oder jedes Item mit Tag forge:tools/wrench. */
    protected static boolean isWrench(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.is(WRENCHES) || CREATE_WRENCH.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    @Override
    @SuppressWarnings("deprecation")
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}

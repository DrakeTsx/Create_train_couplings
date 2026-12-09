package de.draketsx.traincouplings;

import de.draketsx.traincouplings.block.*;
import de.draketsx.traincouplings.block.ScharfenbergCouplingBlock;
import de.draketsx.traincouplings.block.ScrewCouplingBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import com.mojang.logging.LogUtils;
import com.simibubi.create.api.behaviour.interaction.MovingInteractionBehaviour;
import de.draketsx.traincouplings.coupling.CouplingInteraction;
import de.draketsx.traincouplings.item.CouplingWrenchItem;
import de.draketsx.traincouplings.network.ModNetwork;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

@Mod(TrainCouplings.MOD_ID)
public class TrainCouplings {
    public static final String MOD_ID = "train_couplings";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(2.0F, 6.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops()
                .noOcclusion();
    }

    public static final RegistryObject<Block> SCHARFENBERG_COUPLING =
            register("scharfenberg_coupling", () -> new ScharfenbergCouplingBlock(metal()));
    public static final RegistryObject<Block> SCREW_COUPLING =
            register("screw_coupling", () -> new ScrewCouplingBlock(metal()));
    public static final RegistryObject<Block> ROUND_BUFFER =
            register("round_buffer", () -> new BufferBlock(metal()));
    public static final RegistryObject<Block> SQUARE_BUFFER =
            register("square_buffer", () -> new BufferBlock(metal()));
    public static final RegistryObject<Block> SA3_COUPLING =
            register("sa3_coupling", () -> new Sa3CouplingBlock(metal()));
    public static final RegistryObject<Block> DAC_COUPLING =
            register("dac_coupling", () -> new DacCouplingBlock(metal()));
    public static final RegistryObject<Block> ALBERT_COUPLING =
            register("albert_coupling", () -> new AlbertCouplingBlock(metal()));
    public static final RegistryObject<Block> SHORT_COUPLING =
            register("short_coupling", () -> new ShortCouplingBlock(metal()));
    public static final RegistryObject<Block> SHIBATA_COUPLING =
            register("shibata_coupling", () -> new ShibataCouplingBlock(metal()));
    public static final RegistryObject<Block> TOMLINSON_COUPLING =
            register("tomlinson_coupling", () -> new TomlinsonCouplingBlock(metal()));

    public static final RegistryObject<Item> COUPLING_WRENCH =
            ITEMS.register("coupling_wrench", () -> new CouplingWrenchItem(new Item.Properties().stacksTo(1)));

    /** Bloecke, die echte Kupplungen sind (Puffer nicht). Gleicher Block = gleicher Kupplungstyp. */
    private static Set<Block> couplings;

    public static boolean isCoupling(Block block) {
        if (couplings == null) {
            couplings = Set.of(SCHARFENBERG_COUPLING.get(), SCREW_COUPLING.get(), SA3_COUPLING.get(),
                    DAC_COUPLING.get(), ALBERT_COUPLING.get(), SHORT_COUPLING.get(),
                    SHIBATA_COUPLING.get(), TOMLINSON_COUPLING.get());
        }
        return couplings.contains(block);
    }

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup." + MOD_ID))
            .icon(() -> new ItemStack(SCHARFENBERG_COUPLING.get()))
            .displayItems((params, output) -> ITEMS.getEntries().forEach(i -> output.accept(i.get())))
            .build());

    private static RegistryObject<Block> register(String name, Supplier<Block> block) {
        RegistryObject<Block> b = BLOCKS.register(name, block);
        ITEMS.register(name, () -> new BlockItem(b.get(), new Item.Properties()));
        return b;
    }

    public TrainCouplings() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
        bus.addListener(this::commonSetup);
        ModNetwork.register();
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CouplingInteraction interaction = new CouplingInteraction();
            for (RegistryObject<Block> b : List.of(SCHARFENBERG_COUPLING, SCREW_COUPLING, SA3_COUPLING, DAC_COUPLING,
                    ALBERT_COUPLING, SHORT_COUPLING, SHIBATA_COUPLING, TOMLINSON_COUPLING)) {
                MovingInteractionBehaviour.REGISTRY.register(b.get(), interaction);
            }
            // Fahrplan-Bedingungen "Kuppeln" und "Trennen"
            com.simibubi.create.content.trains.schedule.Schedule.CONDITION_TYPES.add(
                    net.createmod.catnip.data.Pair.of(de.draketsx.traincouplings.schedule.CoupleCondition.ID,
                            de.draketsx.traincouplings.schedule.CoupleCondition::new));
            com.simibubi.create.content.trains.schedule.Schedule.CONDITION_TYPES.add(
                    net.createmod.catnip.data.Pair.of(de.draketsx.traincouplings.schedule.UncoupleCondition.ID,
                            de.draketsx.traincouplings.schedule.UncoupleCondition::new));
        });
    }
}

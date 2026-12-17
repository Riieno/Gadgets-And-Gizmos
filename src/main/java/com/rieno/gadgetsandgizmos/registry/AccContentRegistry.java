package com.rieno.gadgetsandgizmos.registry;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlock;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockItem;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerMenu;
import com.rieno.gadgetsandgizmos.content.CreativeAdvancedContraptionControllerBlock;
import com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerItem;
import com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerPlaneBlock;
import com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerPlaneBlockEntity;
import com.rieno.gadgetsandgizmos.content.CTTooltipBlockItem;
import com.rieno.gadgetsandgizmos.content.ShipControlModuleBlock;
import com.rieno.gadgetsandgizmos.content.ShipControlModuleBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Share controller content definitions while every consuming mod retains its own namespace
public final class AccContentRegistry{
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        CONSTANTS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateThrusters.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateThrusters.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateThrusters.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, CreateThrusters.MOD_ID);

    public static final DeferredBlock<AdvancedContraptionControllerBlock> ADVANCED_CONTROLLER = CTFeatureToggles.isBlockEnabled("advanced_contraption_controller")
            ? BLOCKS.register("advanced_contraption_controller", () -> new AdvancedContraptionControllerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(2.5f).requiresCorrectToolForDrops().noOcclusion())) : null;
    public static final DeferredBlock<CreativeAdvancedContraptionControllerBlock> CREATIVE_ADVANCED_CONTROLLER = ADVANCED_CONTROLLER != null && CTFeatureToggles.isBlockEnabled("creative_advanced_contraption_controller")
            ? BLOCKS.register("creative_advanced_contraption_controller", () -> new CreativeAdvancedContraptionControllerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(2.5f).requiresCorrectToolForDrops().noOcclusion())) : null;
    public static final DeferredBlock<ContraptionNetworkLinkerPlaneBlock> LINKER_PLANE = CTFeatureToggles.isBlockEnabled("contraption_network_linker_plane")
            ? BLOCKS.register("contraption_network_linker_plane", () -> new ContraptionNetworkLinkerPlaneBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE).strength(0).noCollission().noOcclusion().replaceable().pushReaction(PushReaction.DESTROY))) : null;
    public static final DeferredBlock<ShipControlModuleBlock> SHIP_CONTROL_MODULE = hasShipSupport() && CTFeatureToggles.isBlockEnabled("ship_control_module")
            ? BLOCKS.register("ship_control_module", () -> new ShipControlModuleBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(3).requiresCorrectToolForDrops().noOcclusion())) : null;

    public static final DeferredItem<BlockItem> ADVANCED_CONTROLLER_ITEM = ADVANCED_CONTROLLER != null && CTFeatureToggles.isItemEnabled("advanced_contraption_controller")
            ? ITEMS.register("advanced_contraption_controller", () -> new AdvancedContraptionControllerBlockItem(ADVANCED_CONTROLLER.get(), new Item.Properties())) : null;
    public static final DeferredItem<BlockItem> CREATIVE_ADVANCED_CONTROLLER_ITEM = CREATIVE_ADVANCED_CONTROLLER != null && CTFeatureToggles.isItemEnabled("creative_advanced_contraption_controller")
            ? ITEMS.register("creative_advanced_contraption_controller", () -> new AdvancedContraptionControllerBlockItem(CREATIVE_ADVANCED_CONTROLLER.get(), new Item.Properties())) : null;
    public static final DeferredItem<ContraptionNetworkLinkerItem> NETWORK_LINKER = CTFeatureToggles.isItemEnabled("contraption_network_linker")
            ? ITEMS.register("contraption_network_linker", () -> new ContraptionNetworkLinkerItem(new Item.Properties().stacksTo(1))) : null;
    public static final DeferredItem<com.rieno.gadgetsandgizmos.content.NetworkLinkerItem> CASSETTE_LINKER = ITEMS.register("network_linker",
            () -> new com.rieno.gadgetsandgizmos.content.NetworkLinkerItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<com.rieno.gadgetsandgizmos.content.LinkerCassetteItem> CASSETTE = ITEMS.register("cassette",
            () -> new com.rieno.gadgetsandgizmos.content.LinkerCassetteItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BlockItem> SHIP_CONTROL_MODULE_ITEM = SHIP_CONTROL_MODULE != null && CTFeatureToggles.isItemEnabled("ship_control_module")
            ? ITEMS.register("ship_control_module", () -> new com.rieno.gadgetsandgizmos.content.ShipControlModuleBlockItem(SHIP_CONTROL_MODULE.get(), new Item.Properties())) : null;

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AdvancedContraptionControllerBlockEntity>> ADVANCED_CONTROLLER_ENTITY = ADVANCED_CONTROLLER == null ? null
            : ENTITIES.register("advanced_contraption_controller", () -> {
                var blocks = new java.util.ArrayList<net.minecraft.world.level.block.Block>();
                blocks.add(ADVANCED_CONTROLLER.get());
                if(CREATIVE_ADVANCED_CONTROLLER != null) blocks.add(CREATIVE_ADVANCED_CONTROLLER.get());
                return BlockEntityType.Builder.of(AdvancedContraptionControllerBlockEntity::new, blocks.toArray(net.minecraft.world.level.block.Block[]::new)).build(null);
            });
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ContraptionNetworkLinkerPlaneBlockEntity>> LINKER_PLANE_ENTITY = LINKER_PLANE == null ? null
            : ENTITIES.register("contraption_network_linker_plane", () -> BlockEntityType.Builder.of(ContraptionNetworkLinkerPlaneBlockEntity::new, LINKER_PLANE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ShipControlModuleBlockEntity>> SHIP_CONTROL_MODULE_ENTITY = SHIP_CONTROL_MODULE == null ? null
            : ENTITIES.register("ship_control_module", () -> BlockEntityType.Builder.of(ShipControlModuleBlockEntity::new, SHIP_CONTROL_MODULE.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<AdvancedContraptionControllerMenu>> ADVANCED_CONTROLLER_MENU = ADVANCED_CONTROLLER == null ? null
            : MENUS.register("advanced_contraption_controller", () -> IMenuTypeExtension.create(AdvancedContraptionControllerMenu::new));

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private AccContentRegistry(){}

    public static void register(IEventBus modEventBus){
        com.rieno.gadgetsandgizmos.lib.control.PlayerHeldKeys.register(player ->
                !(player.containerMenu instanceof com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerMenu)
                && !com.rieno.gadgetsandgizmos.content.ControllerRuntimeObserver.wornGoggles(player).isEmpty());
        modEventBus.addListener(AccContentRegistry::registerDeviceTypes);
        BLOCKS.register(modEventBus); ITEMS.register(modEventBus); ENTITIES.register(modEventBus); MENUS.register(modEventBus);
    }

    // Register shared device roles independently of optional integrations
    private static void registerDeviceTypes(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent evt){
        evt.enqueueWork(() -> {
            registerDevice(ADVANCED_CONTROLLER, com.rieno.gadgetsandgizmos.lib.control.ControlDeviceRegistry.Kind.COMPUTER);
            registerDevice(CREATIVE_ADVANCED_CONTROLLER, com.rieno.gadgetsandgizmos.lib.control.ControlDeviceRegistry.Kind.COMPUTER);
            registerDevice(SHIP_CONTROL_MODULE, com.rieno.gadgetsandgizmos.lib.control.ControlDeviceRegistry.Kind.SHIP_MODULE);
            registerDevice(CTBlocks.CAMERA, com.rieno.gadgetsandgizmos.lib.control.ControlDeviceRegistry.Kind.CAMERA);
            for(var block : java.util.Arrays.asList(CTBlocks.ACC_DISPLAY, CTBlocks.ACC_DISPLAY_BLOCK, CTBlocks.ACC_DISPLAY_PANEL,
                    CTBlocks.ACC_DISPLAY_HALF_PANEL, CTBlocks.ACC_DISPLAY_SLAB)){
                registerDevice(block, com.rieno.gadgetsandgizmos.lib.control.ControlDeviceRegistry.Kind.DISPLAY);
            }
        });
    }
    private static void registerDevice(java.util.function.Supplier<? extends net.minecraft.world.level.block.Block> block,
            com.rieno.gadgetsandgizmos.lib.control.ControlDeviceRegistry.Kind kind){
        if(block != null) com.rieno.gadgetsandgizmos.lib.control.ControlDeviceRegistry.register(block.get(), kind);
    }

    private static boolean hasShipSupport(){
        return ModList.get().isLoaded("create") && ModList.get().isLoaded("aeronautics")
                && ModList.get().isLoaded("sable") && ModList.get().isLoaded("simulated");
    }
}

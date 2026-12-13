package com.rieno.gadgetsandgizmos.registry;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.WorldHologramProjectorBlock;
import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.lib.create.encasing.CustomEncasedShaftBlock;
import com.rieno.gadgetsandgizmos.lib.create.encasing.CustomEncasedCogwheelBlock;
import com.rieno.gadgetsandgizmos.content.CameraBlock;
import com.rieno.gadgetsandgizmos.content.AlternatorBlock;
import com.rieno.gadgetsandgizmos.content.AdvancedNavigationTableBlock;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlock;
import com.rieno.gadgetsandgizmos.content.CreativeAdvancedContraptionControllerBlock;
import com.rieno.gadgetsandgizmos.content.AccDisplayBlock;
import com.rieno.gadgetsandgizmos.content.AileronBearingBlock;
import com.rieno.gadgetsandgizmos.content.AileronBearingLinkBlock;
import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlock;
import com.rieno.gadgetsandgizmos.content.AnalogueJoystickBlock;
import com.rieno.gadgetsandgizmos.content.AndesiteCableBlock;
import com.rieno.gadgetsandgizmos.content.BlackstoneAlloyBlock;
import com.rieno.gadgetsandgizmos.content.ClawBlock;
import com.rieno.gadgetsandgizmos.content.BiDirectionalGearboxBlock;
import com.rieno.gadgetsandgizmos.content.BiDirectionalGearshiftBlock;
import com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerPlaneBlock;
import com.rieno.gadgetsandgizmos.content.CopycatDoubleButtonBlock;
import com.rieno.gadgetsandgizmos.content.DoubleButtonBlock;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletBlock;
import com.rieno.gadgetsandgizmos.content.EntityLauncherAnchorBlock;
import com.rieno.gadgetsandgizmos.content.FuelOxidizerBlock;
import com.rieno.gadgetsandgizmos.content.GyroscopeLinkBlock;
import com.rieno.gadgetsandgizmos.content.IndustrialMotorBlock;
import com.rieno.gadgetsandgizmos.content.ShippingManifestBlock;
import com.rieno.gadgetsandgizmos.content.SmartBatteryBlock;
import com.rieno.gadgetsandgizmos.content.SmartTankBlock;
import com.rieno.gadgetsandgizmos.content.SmartVaultBlock;
import com.rieno.gadgetsandgizmos.content.WorkerPodBlock;
import com.rieno.gadgetsandgizmos.content.LauncherEndpointBlock;
import com.rieno.gadgetsandgizmos.content.PhysicsGantryCarriageBlock;
import com.rieno.gadgetsandgizmos.content.PhysicsGantryBeltWheelBlock;
import com.rieno.gadgetsandgizmos.content.PhysicsGantryShaftBlock;
import com.rieno.gadgetsandgizmos.content.PhysicsStaffAnchorBlock;
import com.rieno.gadgetsandgizmos.content.PlumeLightBlock;
import com.rieno.gadgetsandgizmos.content.PoweredZiplineBlock;
import com.rieno.gadgetsandgizmos.content.RopeKnotBlock;
import com.rieno.gadgetsandgizmos.content.RcsThrusterBlock;
import com.rieno.gadgetsandgizmos.content.CreativeRcsThrusterBlock;
import com.rieno.gadgetsandgizmos.content.RatchetCogwheelBlock;
import com.rieno.gadgetsandgizmos.content.ScissorPistonArmBlock;
import com.rieno.gadgetsandgizmos.content.ScissorPistonBlock;
import com.rieno.gadgetsandgizmos.content.ScissorPistonLinkBlock;
import com.rieno.gadgetsandgizmos.content.ShipControlModuleBlock;
import com.rieno.gadgetsandgizmos.content.ShipCouplerBlock;
import com.rieno.gadgetsandgizmos.content.ShipDockBlock;
import com.rieno.gadgetsandgizmos.content.ThrusterBearingBlock;
import com.rieno.gadgetsandgizmos.content.ThrusterBearingLinkBlock;
import com.rieno.gadgetsandgizmos.content.ThrusterBlock;
import com.rieno.gadgetsandgizmos.content.VariableTransmissionBlock;
import com.rieno.gadgetsandgizmos.content.VectorBearingBlock;
import com.rieno.gadgetsandgizmos.content.VectorBearingLinkBlock;
import com.rieno.gadgetsandgizmos.content.UniversalDisplayAdapterBlock;
import com.simibubi.create.content.decoration.encasing.CasingBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

// Register addon blocks
public final class CTBlocks {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final DeferredRegister.Blocks REGISTRAR = DeferredRegister.createBlocks(CreateThrusters.MOD_ID);

    public static final DeferredBlock<com.rieno.gadgetsandgizmos.content.ComputeModuleBlock> COMPUTE_MODULE = register("compute_module",
            () -> new com.rieno.gadgetsandgizmos.content.ComputeModuleBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(3.0F).requiresCorrectToolForDrops().noOcclusion().dynamicShape()));

    public static final DeferredBlock<WorldHologramProjectorBlock> WORLD_HOLOGRAM_PROJECTOR = register("world_hologram_projector",
            () -> new WorldHologramProjectorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(2.5F).sound(SoundType.METAL).lightLevel(state -> 12).noOcclusion()));

    public static final DeferredBlock<CameraBlock> CAMERA = register("camera",
            () -> new CameraBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(2.0F).sound(SoundType.METAL).noOcclusion().dynamicShape()));

    @Nullable
    public static final DeferredBlock<ThrusterBlock> THRUSTER = register("thruster",
            () -> new ThrusterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    public static final DeferredBlock<ThrusterBlock> CELEBRATION_THRUSTER = register("celebration_thruster",
            () -> new ThrusterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD)
                    .strength(3.0F).requiresCorrectToolForDrops().noOcclusion()));

    public static final DeferredBlock<PlumeLightBlock> PLUME_LIGHT = register("plume_light",
            () -> new PlumeLightBlock(BlockBehaviour.Properties.of().mapColor(MapColor.NONE)
                    .noCollission().noOcclusion().replaceable().noLootTable()
                    .lightLevel(state -> 15).pushReaction(PushReaction.DESTROY)));

    @Nullable
    public static final DeferredBlock<RcsThrusterBlock> RCS_THRUSTER = register("rcs_thruster",
            () -> new RcsThrusterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0f).sound(SoundType.NETHERITE_BLOCK)
                    .requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<CreativeRcsThrusterBlock> CREATIVE_RCS_THRUSTER = register("creative_rcs_thruster",
            () -> new CreativeRcsThrusterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0f).sound(SoundType.NETHERITE_BLOCK)
                    .requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<BlackstoneAlloyBlock> BLACKSTONE_ALLOY_BLOCK =
            register("blackstone_alloy_block",
                    () -> new BlackstoneAlloyBlock(BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_BLACK).strength(5.0f, 8.0f)
                            .sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops()));

    @Nullable
    public static final DeferredBlock<CasingBlock> BLACKSTONE_CASING = register("blackstone_casing",
            () -> new CasingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE)
                    .mapColor(MapColor.COLOR_BLACK).sound(SoundType.WOOD)));

    public static final DeferredBlock<CustomEncasedShaftBlock> BLACKSTONE_ENCASED_SHAFT = register("blackstone_encased_shaft",
            () -> new CustomEncasedShaftBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE)
                    .mapColor(MapColor.COLOR_BLACK).noOcclusion(), BLACKSTONE_CASING::get,
                    () -> CTBlockEntities.BLACKSTONE_ENCASED_SHAFT.get()));

    public static final DeferredBlock<CustomEncasedCogwheelBlock> BLACKSTONE_ENCASED_COGWHEEL = register("blackstone_encased_cogwheel",
            () -> new CustomEncasedCogwheelBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE)
                    .mapColor(MapColor.COLOR_BLACK).noOcclusion(), false, BLACKSTONE_CASING::get,
                    () -> CTBlockEntities.BLACKSTONE_ENCASED_COGWHEEL.get()));

    public static final DeferredBlock<CustomEncasedCogwheelBlock> BLACKSTONE_ENCASED_LARGE_COGWHEEL = register("blackstone_encased_large_cogwheel",
            () -> new CustomEncasedCogwheelBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE)
                    .mapColor(MapColor.COLOR_BLACK).noOcclusion(), true, BLACKSTONE_CASING::get,
                    () -> CTBlockEntities.BLACKSTONE_ENCASED_LARGE_COGWHEEL.get()));

    @Nullable
    public static final DeferredBlock<FuelOxidizerBlock> FUEL_OXIDIZER = register("fuel_oxidizer",
            () -> new FuelOxidizerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<ThrusterBearingBlock> THRUSTER_BEARING = register("thruster_bearing",
            () -> new ThrusterBearingBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f).requiresCorrectToolForDrops().noOcclusion().forceSolidOn()));

    @Nullable
    public static final DeferredBlock<ThrusterBearingLinkBlock> THRUSTER_BEARING_LINK = register("thruster_bearing_link",
            () -> new ThrusterBearingLinkBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<AileronBearingBlock> AILERON_BEARING = register("aileron_bearing",
            () -> new AileronBearingBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f).requiresCorrectToolForDrops().noOcclusion().forceSolidOn()));

    @Nullable
    public static final DeferredBlock<AileronBearingLinkBlock> AILERON_BEARING_LINK = register("aileron_bearing_link",
            () -> new AileronBearingLinkBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f).requiresCorrectToolForDrops().noOcclusion().dynamicShape()));

    @Nullable
    public static final DeferredBlock<VectorBearingBlock> VECTOR_BEARING = register("vector_bearing",
            () -> new VectorBearingBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f).requiresCorrectToolForDrops().noOcclusion().forceSolidOn()));

    @Nullable
    public static final DeferredBlock<VectorBearingLinkBlock> VECTOR_BEARING_LINK = register("vector_bearing_link",
            () -> new VectorBearingLinkBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f).requiresCorrectToolForDrops().noOcclusion().dynamicShape()));

    @Nullable
    public static final DeferredBlock<ScissorPistonBlock> SCISSOR_PISTON = register("scissor_piston",
            () -> new ScissorPistonBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f).requiresCorrectToolForDrops().noOcclusion().forceSolidOn()));

    @Nullable
    public static final DeferredBlock<ScissorPistonLinkBlock> SCISSOR_PISTON_LINK = register("scissor_piston_link",
            () -> new ScissorPistonLinkBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f).requiresCorrectToolForDrops().noOcclusion().dynamicShape()));

    @Nullable
    public static final DeferredBlock<ScissorPistonArmBlock> SCISSOR_PISTON_ARM = register("scissor_piston_arm",
            () -> new ScissorPistonArmBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.5f).requiresCorrectToolForDrops().noOcclusion().dynamicShape()));

    @Nullable
    public static final DeferredBlock<GyroscopeLinkBlock> GYROSCOPE_LINK = register("gyroscope_link",
            () -> new GyroscopeLinkBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0f).requiresCorrectToolForDrops()));

    @Nullable
    public static final DeferredBlock<DoubleButtonBlock> DOUBLE_BUTTON = register("double_button",
            () -> new DoubleButtonBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<CopycatDoubleButtonBlock> COPYCAT_DOUBLE_BUTTON = register("copycat_double_button",
            () -> new CopycatDoubleButtonBlock(BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(2.0f).noOcclusion()));

    @Nullable
    public static final DeferredBlock<BiDirectionalGearboxBlock> BIDIRECTIONAL_GEARBOX = register("bidirectional_gearbox",
            () -> new BiDirectionalGearboxBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<BiDirectionalGearshiftBlock> BI_DIRECTIONAL_GEARSHIFT = register("bi_directional_gearshift",
            () -> new BiDirectionalGearshiftBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<RatchetCogwheelBlock> RATCHET_COGWHEEL = register("ratchet_cogwheel",
            () -> new RatchetCogwheelBlock(false, BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<RatchetCogwheelBlock> LARGE_RATCHET_COGWHEEL = register("large_ratchet_cogwheel",
            () -> new RatchetCogwheelBlock(true, BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<AnalogueJoystickBlock> ANALOGUE_JOYSTICK = register("analogue_joystick",
            () -> new AnalogueJoystickBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<AnalogueContraptionControllerBlock> ANALOGUE_CONTRAPTION_CONTROLLER = register("analogue_contraption_controller",
            () -> new AnalogueContraptionControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<ContraptionNetworkLinkerPlaneBlock> CONTRAPTION_NETWORK_LINKER_PLANE = AccContentRegistry.LINKER_PLANE;

    @Nullable
    public static final DeferredBlock<AdvancedContraptionControllerBlock> ADVANCED_CONTRAPTION_CONTROLLER = AccContentRegistry.ADVANCED_CONTROLLER;
    public static final DeferredBlock<CreativeAdvancedContraptionControllerBlock> CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER = AccContentRegistry.CREATIVE_ADVANCED_CONTROLLER;

    @Nullable
    public static final DeferredBlock<ShipControlModuleBlock> SHIP_CONTROL_MODULE = AccContentRegistry.SHIP_CONTROL_MODULE;

    @Nullable
    public static final DeferredBlock<ShipCouplerBlock> SHIP_COUPLER = register("ship_coupler",
            () -> new ShipCouplerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(4.0f, 8.0f).sound(SoundType.NETHERITE_BLOCK)
                    .requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<AccDisplayBlock> ACC_DISPLAY = register("acc_display",
            () -> accDisplay(AccDisplayBlock.DisplayType.BOARD));
    @Nullable
    public static final DeferredBlock<AccDisplayBlock> ACC_DISPLAY_BLOCK = register("acc_display_block",
            () -> accDisplay(AccDisplayBlock.DisplayType.BLOCK));
    @Nullable
    public static final DeferredBlock<AccDisplayBlock> ACC_DISPLAY_PANEL = register("acc_display_panel",
            () -> accDisplay(AccDisplayBlock.DisplayType.PANEL));
    @Nullable
    public static final DeferredBlock<AccDisplayBlock> ACC_DISPLAY_HALF_PANEL = register("acc_display_half_panel",
            () -> accDisplay(AccDisplayBlock.DisplayType.HALF_PANEL));
    @Nullable
    public static final DeferredBlock<AccDisplayBlock> ACC_DISPLAY_SLAB = register("acc_display_slab",
            () -> accDisplay(AccDisplayBlock.DisplayType.SLAB));
    @Nullable
    public static final DeferredBlock<UniversalDisplayAdapterBlock> UNIVERSAL_DISPLAY_ADAPTER =
            register("universal_display_adapter", () -> new UniversalDisplayAdapterBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f)
                            .requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<ShipDockBlock> SHIP_DOCK = register("ship_dock",
            () -> new ShipDockBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<com.rieno.gadgetsandgizmos.content.SpeakerBlock> SPEAKER = register("speaker",
            () -> new com.rieno.gadgetsandgizmos.content.SpeakerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK)
                    .strength(1.5f).sound(SoundType.METAL).noOcclusion()));

    @Nullable
    public static final DeferredBlock<DiagnosticTabletBlock> DIAGNOSTIC_TABLET = register("diagnostic_tablet",
            () -> new DiagnosticTabletBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK)
                    .strength(1.5f).sound(SoundType.METAL).noOcclusion()));

    @Nullable
    public static final DeferredBlock<AdvancedNavigationTableBlock> ADVANCED_NAVIGATION_TABLE = register("advanced_navigation_table",
            () -> new AdvancedNavigationTableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<ShippingManifestBlock> SHIPPING_MANIFEST = register("shipping_manifest",
            () -> new ShippingManifestBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5f).noCollission().noOcclusion()));

    @Nullable
    public static final DeferredBlock<SmartVaultBlock> SMART_VAULT = register("smart_vault",
            () -> new SmartVaultBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0f).requiresCorrectToolForDrops()));

    @Nullable
    public static final DeferredBlock<SmartBatteryBlock> SMART_BATTERY = register("smart_battery",
            () -> new SmartBatteryBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0f).requiresCorrectToolForDrops()));

    @Nullable
    public static final DeferredBlock<SmartTankBlock> SMART_TANK = register("smart_tank",
            () -> new SmartTankBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<WorkerPodBlock> WORKER_POD = register("worker_pod",
            () -> new WorkerPodBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(2.5f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<AlternatorBlock> ALTERNATOR = register("alternator",
            () -> new AlternatorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<ClawBlock> CLAW = register("claw",
            () -> new ClawBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<EntityLauncherAnchorBlock> ENTITY_LAUNCHER_ANCHOR = register("entity_launcher_anchor",
            () -> new EntityLauncherAnchorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<PoweredZiplineBlock> POWERED_ZIPLINE = register("powered_zipline",
            () -> new PoweredZiplineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<RopeKnotBlock> ROPE_KNOT = register("rope_knot",
            () -> new RopeKnotBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(0.2f).noCollission().noOcclusion()));

    @Nullable
    public static final DeferredBlock<LauncherEndpointBlock> LAUNCHER_ENDPOINT = register("launcher_endpoint",
            () -> new LauncherEndpointBlock(BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(0.0f).noCollission().noOcclusion()));

    @Nullable
    public static final DeferredBlock<AndesiteCableBlock> ANDESITE_CABLE = register("andesite_cable",
            () -> new AndesiteCableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(0.5f).noOcclusion()));

    @Nullable
    public static final DeferredBlock<com.rieno.gadgetsandgizmos.content.BlackstonePipeBlock> BLACKSTONE_PIPE = register("blackstone_pipe",
            () -> new com.rieno.gadgetsandgizmos.content.BlackstonePipeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.0f).noOcclusion()));

    @Nullable
    public static final DeferredBlock<IndustrialMotorBlock> INDUSTRIAL_MOTOR = register("industrial_motor",
            () -> new IndustrialMotorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<VariableTransmissionBlock> VARIABLE_TRANSMISSION = register("variable_transmission",
            () -> new VariableTransmissionBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<PhysicsGantryCarriageBlock> PHYSICS_GANTRY_CARRIAGE = register("physics_gantry_carriage",
            () -> new PhysicsGantryCarriageBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PODZOL).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<PhysicsGantryShaftBlock> PHYSICS_GANTRY_SHAFT = register("physics_gantry_shaft",
            () -> new PhysicsGantryShaftBlock(BlockBehaviour.Properties.of().mapColor(MapColor.NETHER).strength(3.0f).requiresCorrectToolForDrops().forceSolidOn()));

    @Nullable
    public static final DeferredBlock<PhysicsGantryBeltWheelBlock> PHYSICS_GANTRY_BELT_WHEEL = register("physics_gantry_belt_wheel",
            () -> new PhysicsGantryBeltWheelBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(3.0f).requiresCorrectToolForDrops().noOcclusion()));

    @Nullable
    public static final DeferredBlock<PhysicsStaffAnchorBlock> PHYSICS_STAFF_ANCHOR = register("physics_staff_anchor",
            () -> new PhysicsStaffAnchorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.0f).noOcclusion().pushReaction(PushReaction.BLOCK)));

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Register the CT blocks
    @Nullable
    private static <T extends net.minecraft.world.level.block.Block> DeferredBlock<T> register(String id, Supplier<T> supplier) {
        return REGISTRAR.register(id, supplier);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the ACC display
    private static AccDisplayBlock accDisplay(AccDisplayBlock.DisplayType type) {
        var properties = BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f)
                .requiresCorrectToolForDrops().noOcclusion();
        return type == AccDisplayBlock.DisplayType.SLAB
                ? new com.rieno.gadgetsandgizmos.content.AccDisplaySlabBlock(properties) : new AccDisplayBlock(type, properties);
    }

    // Initialize the CT blocks
    private CTBlocks() {
    }
}

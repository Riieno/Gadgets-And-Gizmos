package com.rieno.gadgetsandgizmos.mixin;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.mojang.logging.LogUtils;
import com.rieno.gadgetsandgizmos.lib.compat.MixinArrayCloneCompatibility;
import com.rieno.gadgetsandgizmos.lib.compat.MixinCompatibility;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.fml.loading.moddiscovery.ModFileInfo;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

// Load optional mixins only when the addon and version they target are actually available
public final class CTMixinConfigPlugin implements IMixinConfigPlugin {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final Logger CT_LOGGER = LogUtils.getLogger();
    private static final AtomicBoolean CT_LOGGED_WHEEL_MOUNT_SKIP = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_WHEEL_MOUNT_DBW_COMPAT = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_TOMS_RANGE_COMPAT = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_AEROWORKS_COMPAT = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_SIMULATED_ROPE_LEGACY = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_SIMULATED_ROPE_CURRENT = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_DIMENSIONAL_SABLE_BRIDGE = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_BITS_N_BOBS_GANTRY_BELT = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_PROPULSION_VECTOR_ANGLES = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_PROPULSION_CC_ANGLES = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_PROPULSION_PRECISE_THROTTLE = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_BASIC_NAVIGATION_CC = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_SABLE_COLLISION_SKIP = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_COMPUTED_EVENTS = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_SYNAXIS_EVENTS = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_PROPULSION_PLATINUM_TANK = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_PROPULSION_OXIDIZED_FUEL = new AtomicBoolean(false);
    private static final AtomicBoolean CT_LOGGED_PROPULSION_THRUSTER_WIDTH_ACCESSOR = new AtomicBoolean(false);

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Handle the load event
    @Override
    public void onLoad(String mixinPackage) {
        if(MixinCompatibility.isModLoaded("create_flight_control")){
            com.rieno.gadgetsandgizmos.lib.compat.MixinMethodCompatibility.registerPrivateStaticHandler(
                    "com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsInputHandler",
                    "ace.flight.neoforge.mixin.compat.ToolGunValueSettingsMixin", "cfc$preferBearingToolGun");
            MixinArrayCloneCompatibility.register("com.rieno.gadgetsandgizmos.content.ThrusterBlockEntity",
                    "ace.flight.neoforge.mixin.compat.GadgetsThrusterFCCMixin");
        }
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the ref mapper config
    @Override
    public String getRefMapperConfig() {
        return null;
    }

    // Check if this should apply mixin
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith(".SubLevelEntityCollisionPlayerBypassMixin")) {
            boolean supported = MixinCompatibility.canApply(targetClassName, "sable")
                    && MixinCompatibility.hasMethod("dev.ryanhcode.sable.ActiveSableCompanion", "getTrackingSubLevel",
                    "(Lnet/minecraft/world/entity/Entity;)Ldev/ryanhcode/sable/sublevel/SubLevel;")
                    && MixinCompatibility.hasMethod("dev.ryanhcode.sable.ActiveSableCompanion", "getAllIntersecting",
                    "(Lnet/minecraft/world/level/Level;Ldev/ryanhcode/sable/companion/math/BoundingBox3dc;)Ljava/lang/Iterable;");
            if (!supported && CT_LOGGED_SABLE_COLLISION_SKIP.compareAndSet(false, true)) {
                CT_LOGGER.warn("[G&G][Compat] Disabled rope-winch Sable collision bypass because the expected Sable API is unavailable");
            }
            return supported;
        }
        if(mixinClassName.endsWith(".SwivelBearingLinkShapeMixin")) return MixinCompatibility.canApply(targetClassName, "simulated", "create");
        if(mixinClassName.endsWith(".ComputeModuleCreateContractsMixin") || mixinClassName.endsWith(".ComputeModuleBlockCreateContractsMixin"))
            return MixinCompatibility.isModLoaded("create");
        if(mixinClassName.endsWith(".ComputeModuleBlockSableContractsMixin")) return MixinCompatibility.isModLoaded("sable");
        // Consumer integration: native_peripheral_owner
        // End consumer integration: native_peripheral_owner
        if(!com.rieno.gadgetsandgizmos.lib.compat.OptionalModules.isAvailable(mixinClassName, "/META-INF/createthrusters/modules.properties")) return false;
        if(mixinClassName.endsWith(".ControllerCreateContractsMixin") || mixinClassName.endsWith(".DirectionalBlockCreateContractsMixin"))
            return MixinCompatibility.isModLoaded("create");
        if(mixinClassName.endsWith(".ControllerSableContractsMixin") || mixinClassName.endsWith(".ControllerBlockSableContractsMixin"))
            return MixinCompatibility.isModLoaded("sable");
        if(mixinClassName.endsWith(".LetItWalkFlightControlMixin") || mixinClassName.endsWith(".LetItWalkAllayControlMixin")) return MixinCompatibility.canApply(targetClassName, "let_it_walk");
        String targetMod = optionalTargetMod(targetClassName);
        if(targetMod != null && !MixinCompatibility.canApply(targetClassName, targetMod)) return false;
        if(mixinClassName.contains(".FlightControl")) return MixinCompatibility.canApply(targetClassName, "create_flight_control");
        // ---------------------------------------------------DIRECT MOD GATES---------------------------------------------------
        if ("com.rieno.gadgetsandgizmos.mixin.WaystonesTeleportMomentumMixin".equals(mixinClassName)) {
            return MixinCompatibility.isModLoaded("waystones");
        }
        if ("com.rieno.gadgetsandgizmos.mixin.ComputerCraftRemoteDesktopMenuMixin"
                .equals(mixinClassName)) {
            return MixinCompatibility.hasField(targetClassName, "lockCode", "Lnet/minecraft/world/LockCode;")
                    && MixinCompatibility.hasMethod(targetClassName, "isUsable", "(Lnet/minecraft/world/entity/player/Player;)Z");
        }
        if ("com.rieno.gadgetsandgizmos.mixin.CreateAdditionEnergyThresholdConditionMixin"
                .equals(mixinClassName)) {
            return MixinCompatibility.isModLoaded("createaddition");
        }

        // ------------------------------------------------SIMULATED / SABLE APIS------------------------------------------------
        if (isSimulatedCreateRopeMixin(mixinClassName)) {
            boolean currentApi = hasSimulatedCreateRopeBooleanParameter();
            logSimulatedRopeApi(currentApi);
            return mixinClassName.endsWith("LegacyMixin") ? !currentApi : currentApi;
        }

        if (isSimulatedDestroyRopeMixin(mixinClassName)) {
            boolean currentApi = hasSimulatedDestroyRopeBooleanParameter();
            logSimulatedRopeApi(currentApi);
            return mixinClassName.endsWith("LegacyMixin") ? !currentApi : currentApi;
        }

        if ("com.rieno.gadgetsandgizmos.mixin.SableServerLevelPlotContraptionsBridgeMixin".equals(mixinClassName)) {
            boolean apply = MixinCompatibility.isModLoaded("dimensional_sable")
                    && needsSablePlotContraptionsBridge();
            if (apply && CT_LOGGED_DIMENSIONAL_SABLE_BRIDGE.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Dimensional Sable ServerLevelPlot#getContraptions bridge");
            }
            return apply;
        }

        // ------------------------------------------------CONTROLLER / STORAGE-------------------------------------------------
        if ("com.rieno.gadgetsandgizmos.mixin.AeroworksMechanicalServoRedstoneMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.AeroworksStepperServoRedstoneMixin".equals(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("aeroworks");
            if (loaded && CT_LOGGED_AEROWORKS_COMPAT.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Aeroworks controller redstone compatibility");
            }
            return loaded;
        }

        if ("com.rieno.gadgetsandgizmos.mixin.WheelMountDirectControlMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.WheelMountDirectControlDbwCompatMixin".equals(mixinClassName)) {
            boolean driveByWireLoaded = MixinCompatibility.isModLoaded("drivebywire");
            if ("com.rieno.gadgetsandgizmos.mixin.WheelMountDirectControlMixin".equals(mixinClassName)) {
                if (!driveByWireLoaded) {
                    return true;
                }

                if (CT_LOGGED_WHEEL_MOUNT_SKIP.compareAndSet(false, true)) {
                    CT_LOGGER.warn("[G&G][Compat] Disabled WheelMountDirectControlMixin because drivebywire is loaded");
                }
                return false;
            }

            if (!driveByWireLoaded) {
                return false;
            }
            if (CT_LOGGED_WHEEL_MOUNT_DBW_COMPAT.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled WheelMountDirectControlDbwCompatMixin because drivebywire is loaded");
            }
            return true;
        }

        if ("com.rieno.gadgetsandgizmos.mixin.TomsStorageTerminalRangeCompatMixin".equals(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("toms_storage");

            if (loaded && CT_LOGGED_TOMS_RANGE_COMPAT.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Tom's Storage terminal range shim");
            }
            return loaded;
        }

        if ("com.rieno.gadgetsandgizmos.mixin.AeroworksConsoleControllerCompatMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.AeroworksConsoleDeskControllerCompatMixin".equals(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("aeroworks");
            String version = getLoadedModVersion("aeroworks");
            // Aeroworks 1.5 moved the console into its own package beside the new control stands
            boolean current = mixinClassName.endsWith(".AeroworksConsoleDeskControllerCompatMixin");
            boolean apply = loaded && version != null
                    && compareVersions(version, current ? "1.5.0" : "1.3.0") >= 0
                    && (current || compareVersions(version, "1.5.0") < 0)
                    && MixinCompatibility.canApply(targetClassName, "aeroworks");
            if (apply && CT_LOGGED_AEROWORKS_COMPAT.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Aeroworks controller compatibility");
            }
            return apply;
        }

        if ("com.rieno.gadgetsandgizmos.mixin.SophisticatedCoreMusicDiscFilterMixin".equals(mixinClassName)) {
            return MixinCompatibility.isModLoaded("sophisticatedcore");
        }

        if ("com.rieno.gadgetsandgizmos.mixin.BitsNBobsCogwheelChainPlacementInteractionMixin".equals(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("bits_n_bobs");
            if (loaded && CT_LOGGED_BITS_N_BOBS_GANTRY_BELT.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Bits'n'Bobs gantry belt wheel interaction compatibility");
            }
            return loaded;
        }

        // -----------------------------------------------------PROPULSION------------------------------------------------------
        if(mixinClassName.endsWith(".PropulsionQueuedPlumeStateMixin") || mixinClassName.endsWith(".PropulsionQueuedPlumeRenderMixin")){
            return MixinCompatibility.canApply(targetClassName, "createpropulsion")
                    && MixinCompatibility.hasMethod("dev.propulsionteam.propulsionsimulated.client.render.plume.PlumeRenderer", "draw",
                    "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Ldev/propulsionteam/propulsionsimulated/client/render/plume/PlumeRenderParams;FLnet/minecraft/world/phys/Vec3;Lorg/joml/Quaternionf;)V");
        }
        if (isPropulsionVectorAngleMixin(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("createpropulsion");
            if (loaded && CT_LOGGED_PROPULSION_VECTOR_ANGLES.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Create Propulsion vector angle controls");
            }
            return loaded;
        }

        if (isPropulsionComputerCraftAngleMixin(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("createpropulsion")
                    && MixinCompatibility.isModLoaded("computercraft");
            if (loaded && CT_LOGGED_PROPULSION_CC_ANGLES.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Create Propulsion ComputerCraft vector angle controls");
            }
            return loaded;
        }

        if (isPropulsionComputerCraftThrottleMixin(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("createpropulsion")
                    && MixinCompatibility.isModLoaded("computercraft");
            if (loaded && CT_LOGGED_PROPULSION_PRECISE_THROTTLE.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled precise Create Propulsion ComputerCraft throttle control");
            }
            return loaded;
        }

        if (isPropulsionGraphThrottleMixin(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("createpropulsion");
            if (loaded && CT_LOGGED_PROPULSION_PRECISE_THROTTLE.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Create Propulsion direct graph and ship throttle control");
            }
            return loaded;
        }

        if (isPropulsionPlatinumTankMixin(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("createpropulsion");
            if (loaded && CT_LOGGED_PROPULSION_PLATINUM_TANK.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Create Propulsion Platinum Tank oxidized fuel storage");
            }
            return loaded;
        }

        if (isPropulsionSimulatedThrusterWidthAccessor(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("createpropulsion");
            if (loaded && CT_LOGGED_PROPULSION_THRUSTER_WIDTH_ACCESSOR.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Create Propulsion Simulated Thruster Width Accessor");
            }
            return loaded;
        }

        if (isPropulsionSimulatedOxidizedFuelThrusterSupportMixin(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("createpropulsion");
            if (loaded && CT_LOGGED_PROPULSION_OXIDIZED_FUEL.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Create Propulsion Simulated oxidized fuel Thruster bonus");
            }
            return loaded;
        }

        // --------------------------------------------------COMPUTERS / EVENTS--------------------------------------------------
        if (isBasicNavTableComputerCraftMixin(mixinClassName)) {
            boolean loaded = MixinCompatibility.canApply(targetClassName, "simulated", "computercraft");
            if (loaded && CT_LOGGED_BASIC_NAVIGATION_CC.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled basic navigation table ComputerCraft position methods");
            }
            return loaded;
        }

        if (isComputedEventMixin(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("computed");
            if (loaded && CT_LOGGED_COMPUTED_EVENTS.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Computed named event compatibility");
            }
            return loaded;
        }

        if (isSynaxisEventMixin(mixinClassName)) {
            boolean loaded = MixinCompatibility.isModLoaded("synaxis");
            if (loaded && CT_LOGGED_SYNAXIS_EVENTS.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Enabled Synaxis named event compatibility");
            }
            return loaded;
        }

        return true;
    }

    // Identify the owning mod for optional addon targets
    private static String optionalTargetMod(String targetClassName){
        if(targetClassName.startsWith("com.verr1.synaxis.")) return "synaxis";
        if(targetClassName.startsWith("de.mrjulsen.crn.")) return "createrailwaysnavigator";
        if(targetClassName.startsWith("dev.ryanhcode.offroad.")) return "offroad";
        if(targetClassName.startsWith("com.tom.storagemod.")) return "toms_storage";
        if(targetClassName.startsWith("dev.architectury.")) return "architectury";
        if(targetClassName.startsWith("dan200.computercraft.")) return "computercraft";
        if(targetClassName.startsWith("dev.propulsionteam.computed.")) return "computed";
        if(targetClassName.startsWith("dev.propulsionteam.propulsionsimulated.")) return "createpropulsion";
        if(targetClassName.startsWith("com.mred231.aeroworks.")) return "aeroworks";
        if(targetClassName.startsWith("com.kipti.bnb.")) return "bits_n_bobs";
        if(targetClassName.startsWith("com.mrh0.createaddition.")) return "createaddition";
        if(targetClassName.startsWith("net.p3pp3rf1y.sophisticatedcore.")) return "sophisticatedcore";
        if(targetClassName.startsWith("net.blay09.mods.waystones.")) return "waystones";
        return null;
    }

    // Check if this is a simulated create rope mixin
    private static boolean isSimulatedCreateRopeMixin(String mixinClassName) {
        return "com.rieno.gadgetsandgizmos.mixin.PoweredZiplineMultiRopeCreateMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.PoweredZiplineMultiRopeCreateLegacyMixin".equals(mixinClassName);
    }

    // Check if this is a simulated destroy rope mixin
    private static boolean isSimulatedDestroyRopeMixin(String mixinClassName) {
        return "com.rieno.gadgetsandgizmos.mixin.PoweredZiplineRopeHolderDestroyMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.PoweredZiplineRopeHolderDestroyLegacyMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.EntityLauncherRopeDropSuppressMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.EntityLauncherRopeDropSuppressLegacyMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.EntityLauncherRopeSubLevelValidationMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.EntityLauncherRopeSubLevelValidationLegacyMixin".equals(mixinClassName);
    }

    // Check if this is propulsion ComputerCraft angle mixin
    private static boolean isPropulsionComputerCraftAngleMixin(String mixinClassName) {
        return "com.rieno.gadgetsandgizmos.mixin.PropulsionVectorThrusterPeripheralMixin".equals(mixinClassName);
    }

    // Check if this is propulsion vector angle mixin
    private static boolean isPropulsionVectorAngleMixin(String mixinClassName) {
        return "com.rieno.gadgetsandgizmos.mixin.PropulsionVectorThrusterAngleMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.PropulsionLiquidVectorThrusterAngleMixin".equals(mixinClassName);
    }

    // Check if this is propulsion ComputerCraft throttle mixin
    private static boolean isPropulsionComputerCraftThrottleMixin(String mixinClassName) {
        return "com.rieno.gadgetsandgizmos.mixin.PropulsionPreciseThrottleMixin".equals(mixinClassName);
    }

    // Check if this is the Propulsion Simulated Thruster Width Accessor
    private static boolean isPropulsionSimulatedThrusterWidthAccessor(String mixinClassName){
        return "com.rieno.gadgetsandgizmos.mixin.PropulsionSimulatedThrusterWidthAccessor".equals(mixinClassName);
    }

    // Check if this is the propulsion OxidizedFuel Thruster Mixin
    private static boolean isPropulsionSimulatedOxidizedFuelThrusterSupportMixin(String mixinClassName){
        return "com.rieno.gadgetsandgizmos.mixin.PropulsionSimulatedOxidizedFuelThrusterSupportMixin".equals(mixinClassName);
    }

    // Check if this is propulsion graph throttle mixin
    private static boolean isPropulsionGraphThrottleMixin(String mixinClassName) {
        return "com.rieno.gadgetsandgizmos.mixin.PropulsionThrusterGraphDataMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.PropulsionSpecializedThrusterDirectPowerMixin"
                .equals(mixinClassName);
    }

    // Check if this is the propulsion Platinum Tank storage mixin
    private static boolean isPropulsionPlatinumTankMixin(String mixinClassName) {
        return "com.rieno.gadgetsandgizmos.mixin.PropulsionPlatinumTankOxidizedFuelStorageMixin"
                .equals(mixinClassName);
    }

    // Check if this is basic nav table ComputerCraft mixin
    private static boolean isBasicNavTableComputerCraftMixin(String mixinClassName) {
        return "com.rieno.gadgetsandgizmos.mixin.BasicNavigationTablePeripheralMixin".equals(mixinClassName);
    }

    // Check if this is computed event mixin
    private static boolean isComputedEventMixin(String mixinClassName) {
        return "com.rieno.gadgetsandgizmos.mixin.ComputedComputerBlockEntityMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.ComputedPendingLuaInvocationMixin"
                .equals(mixinClassName);
    }

    // Check if this is a Synaxis named event mixin
    private static boolean isSynaxisEventMixin(String mixinClassName) {
        return "com.rieno.gadgetsandgizmos.mixin.SynaxisCimulinkWorldRuntimesMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.SynaxisCircuitLdGraphMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.SynaxisCircuitNodeLibraryMixin".equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.SynaxisCircuitLdGraphBlueprintAdapterAccessor"
                .equals(mixinClassName)
                || "com.rieno.gadgetsandgizmos.mixin.SynaxisCircuitLdGraphBlueprintAdapterMixin"
                .equals(mixinClassName);
    }

    // Check if this has simulated create rope boolean parameter
    private static boolean hasSimulatedCreateRopeBooleanParameter() {
        return isCurrentSimulatedRopeApi();
    }

    // Check if this has simulated destroy rope boolean parameter
    private static boolean hasSimulatedDestroyRopeBooleanParameter() {
        return isCurrentSimulatedRopeApi();
    }

    // Check if this is current simulated rope API
    private static boolean isCurrentSimulatedRopeApi() {
        String version = getLoadedModVersion("simulated");
        if (version == null || version.isBlank()) {
            return true;
        }
        return compareVersions(version, "1.3.0") >= 0;
    }

    // Get the loaded mod version
    private static String getLoadedModVersion(String modId) {
        LoadingModList loadingModList = LoadingModList.get();
        if (loadingModList != null) {
            ModFileInfo fileInfo = loadingModList.getModFileById(modId);
            if (fileInfo != null && !fileInfo.getMods().isEmpty()) {
                return fileInfo.getMods().getFirst().getVersion().toString();
            }
        }
        ModList modList = ModList.get();
        if (modList != null) {
            return modList.getModContainerById(modId)
                    .map(container -> container.getModInfo().getVersion().toString())
                    .orElse(null);
        }
        return null;
    }

    // Check if this needs sable plot contraptions bridge
    private static boolean needsSablePlotContraptionsBridge() {
        String version = getLoadedModVersion("sable");
        return version != null && compareVersions(version, "2.0.0") >= 0;
    }

    // Get the compare versions
    private static int compareVersions(String left, String right) {
        int[] leftParts = parseVersionParts(left);
        int[] rightParts = parseVersionParts(right);
        int length = Math.max(leftParts.length, rightParts.length);
        for (int i = 0; i < length; i++) {
            int leftPart = i < leftParts.length ? leftParts[i] : 0;
            int rightPart = i < rightParts.length ? rightParts[i] : 0;
            if (leftPart != rightPart) {
                return Integer.compare(leftPart, rightPart);
            }
        }
        return 0;
    }

    // Parse the version parts
    private static int[] parseVersionParts(String version) {
        String sanitized = version == null ? "" : version;
        int plusIndex = sanitized.indexOf('+');
        if (plusIndex >= 0) {
            sanitized = sanitized.substring(0, plusIndex);
        }
        String[] tokens = sanitized.split("[^0-9]+");
        int count = 0;
        for (String token : tokens) {
            if (!token.isEmpty()) {
                count++;
            }
        }
        int[] parts = new int[count];
        int idx = 0;
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            try {
                parts[idx++] = Integer.parseInt(token);
            } catch (NumberFormatException ignored) {
                parts[idx - 1] = 0;
            }
        }
        return parts;
    }

    // Log the simulated rope API
    private static void logSimulatedRopeApi(boolean currentApi) {
        if (currentApi) {
            if (CT_LOGGED_SIMULATED_ROPE_CURRENT.compareAndSet(false, true)) {
                CT_LOGGER.info("[G&G][Compat] Detected Simulated rope API with boolean create/destroy parameters");
            }
            return;
        }
        if (CT_LOGGED_SIMULATED_ROPE_LEGACY.compareAndSet(false, true)) {
            CT_LOGGER.info("[G&G][Compat] Detected legacy Simulated rope API without boolean create/destroy parameters");
        }
    }

    // Accept the targets
    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    // Get the mixins
    @Override
    public List<String> getMixins() {
        return null;
    }

    // Prepare a mod mixin application
    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    // Post the apply
    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}

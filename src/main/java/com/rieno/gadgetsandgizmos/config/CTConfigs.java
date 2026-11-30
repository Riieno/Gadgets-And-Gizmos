package com.rieno.gadgetsandgizmos.config;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.registry.CTFeatureToggles;
import com.rieno.gadgetsandgizmos.lib.scm.ScmBuiltinControlModes;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAppPurchaseScope;
import com.rieno.gadgetsandgizmos.lib.hologram.HologramResolution;

import java.util.LinkedHashMap;
import java.util.Map;

// Define every common, server and client setting exposed by the addon
public final class CTConfigs {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final Client CLIENT;
    public static final Common COMMON;
    public static final Server SERVER;

    public static final ModConfigSpec CLIENT_SPEC;
    public static final ModConfigSpec COMMON_SPEC;
    public static final ModConfigSpec SERVER_SPEC;
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Shared feature toggle snapshot
    private static volatile FeatureToggleSnapshot featureToggleSnapshot;
    private static final com.rieno.gadgetsandgizmos.lib.config.LinkedBooleanSettings CPU_REQUIREMENT = new com.rieno.gadgetsandgizmos.lib.config.LinkedBooleanSettings();
    private static final com.rieno.gadgetsandgizmos.lib.config.LinkedBooleanSettings RAM_REQUIREMENT = new com.rieno.gadgetsandgizmos.lib.config.LinkedBooleanSettings();
    private static boolean syncingComputeRequirements;
    private static boolean localServerFeatureConfig;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the shared state
    static {
        ModConfigSpec.Builder clientBuilder = new ModConfigSpec.Builder();
        CLIENT = new Client(clientBuilder);
        CLIENT_SPEC = clientBuilder.build();

        ModConfigSpec.Builder commonBuilder = new ModConfigSpec.Builder();
        COMMON = new Common(commonBuilder);
        COMMON_SPEC = commonBuilder.build();

        ModConfigSpec.Builder serverBuilder = new ModConfigSpec.Builder();
        SERVER = new Server(serverBuilder);
        SERVER_SPEC = serverBuilder.build();

        featureToggleSnapshot = defaultFeatureToggleSnapshot();
        ScmBuiltinControlModes.setGroundSeaEnabled(false);
        ScmBuiltinControlModes.setPlaneEnabled(false);
    }

    // Initialize the CT configs
    private CTConfigs() {
    }

    // Read the live server setting and retain the enabled default before configuration is loaded
    public static boolean commandNodesEnabled(){
        try{ return SERVER.enableCommandNodes.get(); }
        catch(IllegalStateException err){ return true; }
    }

    // Register the CT configs
    public static void register(ModContainer modContainer) {
        TabletAppsServerConfig.register(modContainer);
        modContainer.registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC, CreateThrusters.MOD_ID + "-client.toml");
        modContainer.registerConfig(ModConfig.Type.COMMON, COMMON_SPEC, CreateThrusters.MOD_ID + "-common.toml");
        modContainer.registerConfig(ModConfig.Type.SERVER, SERVER_SPEC, CreateThrusters.MOD_ID + "-server.toml");
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Handle the load event
    public static void onLoad(ModConfigEvent.Loading evt) {
        if(evt.getConfig().getSpec() == SERVER_SPEC){
            CPU_REQUIREMENT.reset(); RAM_REQUIREMENT.reset();
        }
        syncServerFeatureConfig(evt.getConfig());
    }

    // Handle the reload event
    public static void onReload(ModConfigEvent.Reloading evt) {
        syncServerFeatureConfig(evt.getConfig());
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Define the feature group
    private static Map<String, ModConfigSpec.ConfigValue<Boolean>> defineFeatureGroup(ModConfigSpec.Builder builder,
                                                                                      String group,
                                                                                      Map<String, Boolean> defaults) {
        Map<String, ModConfigSpec.ConfigValue<Boolean>> values = new LinkedHashMap<>();
        builder.push(group);
        for (Map.Entry<String, Boolean> entry : defaults.entrySet()) {
            String featureLabel = CTFeatureToggles.featureLabel(entry.getKey());
            String key = "diagnostic_tablet".equals(entry.getKey())
                    ? CTFeatureToggles.DIAGNOSTIC_TABLET_CONFIG_KEY : entry.getKey();
            values.put(entry.getKey(), builder
                    .comment("Allow " + featureLabel + " on this server. Existing content is not removed automatically.")
                    .define(key, entry.getValue()));
        }
        builder.pop();
        return Map.copyOf(values);
    }

    // Sync the server feature config
    private static synchronized void syncServerFeatureConfig(ModConfig config) {
        if(syncingComputeRequirements) return;
        if(config.getSpec() == SERVER_SPEC){
            try{ config.getFullPath(); localServerFeatureConfig = true; }
            catch(IllegalStateException err){ localServerFeatureConfig = false; }
            ScmBuiltinControlModes.setGroundSeaEnabled(Boolean.TRUE.equals(SERVER.enableScmGroundSea.get()));
            ScmBuiltinControlModes.setPlaneEnabled(Boolean.TRUE.equals(SERVER.enableScmPlane.get()));
        }else if(config.getSpec() == COMMON_SPEC){
            ScmBuiltinControlModes.setIkEnabled(Boolean.TRUE.equals(COMMON.enableScmIk.get()));
        }else return;
        if(!SERVER_SPEC.isLoaded() || !localServerFeatureConfig) return;
        if(COMMON_SPEC.isLoaded()) syncComputeRequirements();
        featureToggleSnapshot = new FeatureToggleSnapshot(
                snapshotFeatureValues(SERVER.blockFeatures, CTFeatureToggles.blockDefaults()),
                snapshotFeatureValues(SERVER.itemFeatures, CTFeatureToggles.itemDefaults()),
                snapshotFeatureValues(SERVER.entityFeatures, CTFeatureToggles.entityDefaults()));
        FeatureToggleSnapshot snapshot = featureToggleSnapshot;
        CTFeatureToggles.applyServerOverrides(snapshot.blocks(), snapshot.items(), snapshot.entities());
        com.rieno.gadgetsandgizmos.neoforge.AccSettingsSync.syncFeatureTogglesToAllPlayers();
    }

    // Persist both aliases together and suppress the reload events caused by saving them
    private static void syncComputeRequirements(){
        syncingComputeRequirements = true;
        try{
            boolean module = Boolean.TRUE.equals(SERVER.blockFeatures.get("compute_module").get());
            var cpu = SERVER.itemFeatures.get("cpu_upgrades");
            var ram = SERVER.itemFeatures.get("ram_upgrades");
            boolean requiresCpu = CPU_REQUIREMENT.resolve(module, COMMON.requiresCpu.get(), cpu.get());
            boolean requiresRam = RAM_REQUIREMENT.resolve(module, COMMON.requiresRam.get(), ram.get());
            boolean commonChanged = COMMON.requiresCpu.get() != requiresCpu || COMMON.requiresRam.get() != requiresRam;
            boolean serverChanged = cpu.get() != requiresCpu || ram.get() != requiresRam;
            COMMON.requiresCpu.set(requiresCpu); COMMON.requiresRam.set(requiresRam);
            cpu.set(requiresCpu); ram.set(requiresRam);
            if(commonChanged) COMMON_SPEC.save();
            if(serverChanged) SERVER_SPEC.save();
        }finally{
            syncingComputeRequirements = false;
        }
    }

    // Create the feature toggle snapshot
    public static FeatureToggleSnapshot createFeatureToggleSnapshot() {
        return featureToggleSnapshot;
    }

    // Create the default feature toggle snapshot
    private static FeatureToggleSnapshot defaultFeatureToggleSnapshot() {
        return new FeatureToggleSnapshot(
                CTFeatureToggles.blockDefaults(),
                CTFeatureToggles.itemDefaults(),
                CTFeatureToggles.entityDefaults());
    }

    // Get the snapshot feature values
    private static Map<String, Boolean> snapshotFeatureValues(
            Map<String, ModConfigSpec.ConfigValue<Boolean>> configuredValues,
            Map<String, Boolean> defaults) {
        Map<String, Boolean> snapshot = new LinkedHashMap<>(defaults);
        for (Map.Entry<String, ModConfigSpec.ConfigValue<Boolean>> entry : configuredValues.entrySet()) {
            snapshot.put(entry.getKey(), Boolean.TRUE.equals(entry.getValue().get()));
        }
        return Map.copyOf(snapshot);
    }

    // Keep visual and input settings on the client
    public static final class Client {
        // Minimum zoom for ACC node body controls, labels and ports
        public final ModConfigSpec.DoubleValue accNodeDetailZoomThreshold;
        // Refresh rate for each visible camera feed
        public final ModConfigSpec.IntValue cameraMinimumRefreshRate;
        // Pixel resolution of the longest edge of each camera feed
        public final ModConfigSpec.IntValue cameraFeedResolution;
        // Opt into additional distant-terrain passes for local camera feeds
        public final ModConfigSpec.BooleanValue cameraFeedLods;
        // Surface detail of miniature world and ship projections
        public final ModConfigSpec.EnumValue<HologramResolution> worldHologramProjectorResolution;
        // Show detailed goggle tooltips
        public final ModConfigSpec.BooleanValue showDetailedGoggleTooltips;
        // Show shipping manifest goggle tooltip
        public final ModConfigSpec.BooleanValue showShippingManifestGoggleTooltip;
        // Render shipping manifest contents
        public final ModConfigSpec.BooleanValue renderShippingManifestContents;
        // Show link status chat
        public final ModConfigSpec.BooleanValue showLinkStatusChat;
        // Enable mannequin poser GUI
        public final ModConfigSpec.BooleanValue enableMannequinPoserGui;
        // Prefer straw statues poser GUI
        public final ModConfigSpec.BooleanValue preferStrawStatuesPoserGui;
        // Thruster max volume
        public final ModConfigSpec.DoubleValue thrusterMaxVolume;
        // Thruster particle scale
        public final ModConfigSpec.DoubleValue thrusterParticleScale;
        // Use the V2 Thruster plume renderer
        public final ModConfigSpec.BooleanValue useThrusterPlumeV2Renderer;
        // Use animated metaballs for V2 thruster plumes
        public final ModConfigSpec.BooleanValue usePlumeMetaballRendering;
        // Select the active seasonal visual effect
        public final ModConfigSpec.EnumValue<SeasonalPlumeEffects.Force> forceSeasonalEffects;
        // Select the Pride Month plume cycle
        public final ModConfigSpec.EnumValue<SeasonalPlumeEffects.PrideEffect> pridePlumeEffect;
        // Select the Pride Month plume colors
        public final ModConfigSpec.EnumValue<SeasonalPlumeEffects.PridePalette> prideColorPalette;
        // Claw marker render mode
        public final ModConfigSpec.EnumValue<ClawMarkerRenderMode> clawMarkerRenderMode;

        // Initialize the client
        private Client(ModConfigSpec.Builder builder) {
            builder.comment("Client-side visuals and UX").push("client");
            accNodeDetailZoomThreshold = builder
                    .comment("Minimum graph zoom at which ACC node body controls, ports and labels are rendered. 0 always shows details; 1 is 100% zoom. Changes apply immediately.")
                    .translation("createthrusters.configuration.accNodeDetailZoomThreshold")
                    .defineInRange("accNodeDetailZoomThreshold", .55D, 0D, 1.75D);
            cameraMinimumRefreshRate = builder
                    .comment("Target frames per second for each visible ACC Display or CCTV tablet camera feed. Actual FPS is limited by your computer's frame rate. Changes apply to active feeds.")
                    .defineInRange("cameraMinimumRefreshRate", 10, 1, 60);
            cameraFeedResolution = builder
                    .comment("Pixel resolution of the longest edge of ACC Display and CCTV tablet camera feeds. Aspect ratio is preserved. Higher values improve detail and use more GPU resources. Changes apply to active feeds.")
                    .defineInRange("cameraFeedResolution", 320, 64, 2048);
            cameraFeedLods = builder
                    .comment("Render cached Distant Horizons or Voxy LOD terrain in camera feeds. Disabled by default. Additional rendering uses more GPU time and memory, can reduce FPS and may lower feed refresh rates under load. Changes apply to active feeds.")
                    .translation("createthrusters.configuration.cameraFeedLods")
                    .define("cameraFeedLods", false);
            worldHologramProjectorResolution = builder
                    .comment("World Hologram Projector Resolution. FULL keeps original textured models. HIGH simplifies small projected blocks. MEDIUM always averages eligible solid faces; LOW also groups their colors, including nearby and layered terrain such as grass. Glass, thin blocks and block entity partials retain their models. Distant surfaces simplify further. Changes apply to active holograms.")
                    .translation("createthrusters.configuration.worldHologramProjectorResolution")
                    .defineEnum("worldHologramProjectorResolution", HologramResolution.FULL);
            showDetailedGoggleTooltips = builder
                    .comment("Legacy option; addon goggle tooltip details now follow Create's Sneak detail behavior")
                    .define("showDetailedGoggleTooltips", false);
            showShippingManifestGoggleTooltip = builder
                    .comment("Show the attached inventory preview when looking at a Shipping Manifest while wearing Create goggles")
                    .define("showShippingManifestGoggleTooltip", true);
            renderShippingManifestContents = builder
                    .comment("Render the attached inventory contents on placed Shipping Manifests and enable mouse-wheel scrolling while looking at them")
                    .define("renderShippingManifestContents", true);
            showLinkStatusChat = builder
                    .comment("Show gyro/link status messages in chat when interacting with blocks")
                    .define("showLinkStatusChat", true);
            enableMannequinPoserGui = builder
                    .comment("Enable Mannequin Poser GUI")
                    .define("enableMannequinPoserGui", true);
            preferStrawStatuesPoserGui = builder
                    .comment("Use the StrawStatues/Statue Menus armor stand GUI for armor stands and player mannequins when StrawStatues is installed. StrawStatues entities always keep their own GUI.")
                    .define("preferStrawStatuesPoserGui", true);
            thrusterMaxVolume = builder
                    .comment("Maximum local volume multiplier for thruster sounds (0 disables local thruster audio)")
                    .defineInRange("thrusterMaxVolume", 1.0D, 0.0D, 2.0D);
            thrusterParticleScale = builder
                    .comment("Local thruster particle multiplier (0 disables local thruster particles)")
                    .defineInRange("thrusterParticleScale", 1.0D, 0.0D, 1.0D);
            useThrusterPlumeV2Renderer = builder
                    .comment("Use Thruster Plume V2 Renderer with blue, orange/yellow, and burnt sienna exhaust")
                    .define("useThrusterPlumeV2Renderer", true);
            usePlumeMetaballRendering = builder
                    .comment("Use Plume metaball rendering for the active V2 exhaust")
                    .define("usePlumeMetaballRendering", true);
            clawMarkerRenderMode = builder
                    .comment("Claw marker render mode is disabled; OFF is enforced")
                    .defineEnum("clawMarkerRenderMode", ClawMarkerRenderMode.OFF);
            builder.comment("Seasonal visual effects").push("seasonal");
            forceSeasonalEffects = builder
                    .comment("Default uses the current season; Off disables seasonal effects; the other values force a season")
                    .defineEnum("forceSeasonalEffects", SeasonalPlumeEffects.Force.DEFAULT);
            builder.comment("Pride Month effects").push("pride_month");
            pridePlumeEffect = builder
                    .comment("Solid cycles one color across the plume; Rainbow moves a gradient along it")
                    .defineEnum("thrusterPlumeEffect", SeasonalPlumeEffects.PrideEffect.SOLID);
            prideColorPalette = builder
                    .comment("Color palette for Pride Month thruster exhaust")
                    .defineEnum("colorPalette", SeasonalPlumeEffects.PridePalette.DEFAULT);
            builder.pop();
            builder.comment("Hallows Eve effects").push("hallows_eve");
            builder.pop();
            builder.comment("Christmas effects").push("christmas");
            builder.pop();
            builder.pop();
            builder.pop();
        }
    }

        // Store the feature toggle snapshot
        public record FeatureToggleSnapshot(Map<String, Boolean> blocks,
                                                                                Map<String, Boolean> items,
                                                                                Map<String, Boolean> entities) {
        }

    // Keep shared mechanics in the common config
    public static final class Common {
        // Allow optional plume presets on each installation
        public final ModConfigSpec.BooleanValue dyeApplicatorFlightControl;
        public final ModConfigSpec.BooleanValue dyeApplicatorPropulsionSimulated;
        // Thruster base thrust
        public final ModConfigSpec.DoubleValue thrusterBaseThrust;
        // Maximum thrust from each RCS nozzle
        public final ModConfigSpec.DoubleValue rcsThrusterMaxThrust;
        // Thruster base airflow
        public final ModConfigSpec.DoubleValue thrusterBaseAirflow;
        // Thruster base fuel use per tick
        public final ModConfigSpec.DoubleValue thrusterBaseFuelUsePerTick;
        // Thruster fuel throttle exponent
        public final ModConfigSpec.DoubleValue thrusterFuelThrottleExponent;
        // Enable thruster entity damage
        public final ModConfigSpec.BooleanValue enableThrusterEntityDamage;
        // Enable thruster mob haunting
        public final ModConfigSpec.BooleanValue enableThrusterMobHaunting;
        // Beam thrust multiplier
        public final ModConfigSpec.DoubleValue beamThrustMultiplier;
        // Oxidized fuel thrust multiplier
        public final ModConfigSpec.DoubleValue oxidizedFuelThrustMultiplier;
        // Oxidized Fuel Propulsion Simulated share
        public final ModConfigSpec.DoubleValue propulsionSimulatedOxidizedFuelBonusShare;
        // Dense fuel efficiency multiplier
        public final ModConfigSpec.DoubleValue denseFuelEfficiencyMultiplier;
        // Light fuel efficiency multiplier
        public final ModConfigSpec.DoubleValue lightFuelEfficiencyMultiplier;
        // Bearing max pivot angle in degrees
        public final ModConfigSpec.DoubleValue bearingMaxPivotAngleDeg;
        // Bearing smoothing
        public final ModConfigSpec.DoubleValue bearingSmoothing;
        // Bearing debounce tick count
        public final ModConfigSpec.IntValue bearingDebounceTicks;
        // Gearbox max static angle in degrees
        public final ModConfigSpec.DoubleValue gearboxMaxStaticAngleDeg;
        // Gearbox reverse with redstone
        public final ModConfigSpec.BooleanValue gearboxReverseWithRedstone;
        // Allow servo faces to provide network stress capacity
        public final ModConfigSpec.BooleanValue enablePerpetualEngine;
        // Total SU provided by each face with a repeating two-angle target
        public final ModConfigSpec.IntValue perpetualEngineSuOutput;
        // Scissor piston max range
        public final ModConfigSpec.IntValue scissorPistonMaxRange;
        // Enable mob head drops
        public final ModConfigSpec.BooleanValue enableMobHeadDrops;
        // Focused mode FE per tick
        public final ModConfigSpec.DoubleValue focusedModeFePerTick;
        // Focused mode FE capacity
        public final ModConfigSpec.IntValue focusedModeFeCapacity;
        // Propulsion upgrade max multiplier
        public final ModConfigSpec.DoubleValue propulsionUpgradeMaxMultiplier;
        // FE at max RPM
        public final ModConfigSpec.IntValue feAtMaxRpm;
        // Maximum stress
        public final ModConfigSpec.IntValue maxStress;
        // Electric motor RPM range
        public final ModConfigSpec.IntValue electricMotorRpmRange;
        // Electric motor minimum consumption
        public final ModConfigSpec.IntValue electricMotorMinimumConsumption;
        // Electric motor max input
        public final ModConfigSpec.IntValue electricMotorMaxInput;
        // Electric motor capacity
        public final ModConfigSpec.IntValue electricMotorCapacity;
        // Alternator max output
        public final ModConfigSpec.IntValue alternatorMaxOutput;
        // Alternator capacity
        public final ModConfigSpec.IntValue alternatorCapacity;
        // Alternator efficiency
        public final ModConfigSpec.DoubleValue alternatorEfficiency;
        // Powered zipline rope attachment inertia damping
        public final ModConfigSpec.DoubleValue poweredZiplineRopeAttachmentInertiaDamping;
        // Claw can grab entities
        public final ModConfigSpec.BooleanValue clawCanGrabEntities;
        // Entity launcher max knockback
        public final ModConfigSpec.DoubleValue entityLauncherMaxKnockback;
        // Entity launcher grapple reel velocity
        public final ModConfigSpec.DoubleValue entityLauncherGrappleReelVelocity;
        // Entity launcher grapple slack pull velocity
        public final ModConfigSpec.DoubleValue entityLauncherGrappleSlackPullVelocity;
        // Entity launcher grapple max velocity
        public final ModConfigSpec.DoubleValue entityLauncherGrappleMaxVelocity;
        // Entity launcher grapple swing acceleration
        public final ModConfigSpec.DoubleValue entityLauncherGrappleSwingAcceleration;
        public final ModConfigSpec.BooleanValue requiresCpu;
        public final ModConfigSpec.BooleanValue requiresRam;
        public final ModConfigSpec.BooleanValue requiresSsd;
        public final ModConfigSpec.BooleanValue computeModuleTopBlockDisplay;
        // Advanced controller max nodes
        public final ModConfigSpec.IntValue advancedControllerMaxNodes;
        // Enable experimental SCM IK
        public final ModConfigSpec.BooleanValue enableScmIk;
        // Allow Flight Control graph nodes without their dedicated blocks
        public final ModConfigSpec.BooleanValue easyFlightControlIntegration;
        public final ModConfigSpec.IntValue scmTrafficStandoffTicks;
        public final ModConfigSpec.IntValue scmTrafficStandoffReleaseTicks;
        public final ModConfigSpec.DoubleValue scmHeadOnPassingDistance;
        public final ModConfigSpec.DoubleValue scmCruiseAltitudeMaxClimb;
        public final ModConfigSpec.DoubleValue scmVectorNozzleMaxStep;
        public final ModConfigSpec.DoubleValue scmVectorNozzleSmoothing;
        public final ModConfigSpec.DoubleValue scmFaceIntegralRate;
        public final ModConfigSpec.DoubleValue scmFaceProportional;
        public final ModConfigSpec.DoubleValue scmBearingSlewDegreesPerSecond;
        public final ModConfigSpec.DoubleValue scmSteeringLagScale;
        public final ModConfigSpec.DoubleValue scmBearingTiltResponse;
        // App purchase Ownership Scope
        public final ModConfigSpec.EnumValue<TabletAppPurchaseScope> appPurchaseScope;
        // Initialize the common
        private Common(ModConfigSpec.Builder builder) {
            builder.comment("Gameplay values shared between client and server").push("common");
            builder.comment("Dye Applicator").translation("createthrusters.configuration.dye_applicator").push("dye_applicator");
            dyeApplicatorFlightControl = builder
                    .comment("Allow the Dye Applicator on Flight Control thruster plumes. The server controls application; each client controls visibility. Disabled clients see the native plume. Saved presets are retained.")
                    .translation("createthrusters.configuration.dyeApplicatorFlightControl")
                    .define("flightControl", true);
            dyeApplicatorPropulsionSimulated = builder
                    .comment("Allow the Dye Applicator on Propulsion Simulated thruster plumes. The server controls application; each client controls visibility. Disabled clients see the native plume. Saved presets are retained.")
                    .translation("createthrusters.configuration.dyeApplicatorPropulsionSimulated")
                    .define("propulsionSimulated", true);
            builder.pop();
            builder.comment("Flight Control graph integration").push("flight_control");
            easyFlightControlIntegration = builder
                    .comment("Easy Flight control integration. Allow control nodes without dedicated Flight Control blocks. A Creative Flight Control Computer on the sublevel also enables this. Its node always requires the physical block. Existing blocks synchronize with their nodes in either mode. The HUD node is always available.")
                    .translation("createthrusters.configuration.easyFlightControlIntegration")
                    .define("easyFlightControlIntegration", false);
            builder.pop();
            builder.comment("Ship Control Module autopilot tuning").push("scm_autopilot");
            scmTrafficStandoffTicks = builder
                    .comment("Ticks a yielding ship waits on a stopped right-of-way holder before it finds its own way around.")
                    .translation("createthrusters.configuration.scmTrafficStandoffTicks")
                    .defineInRange("scmTrafficStandoffTicks", 60, 10, 1200);
            scmTrafficStandoffReleaseTicks = builder
                    .comment("Ticks a released ship keeps right-of-way while it clears a standoff.")
                    .translation("createthrusters.configuration.scmTrafficStandoffReleaseTicks")
                    .defineInRange("scmTrafficStandoffReleaseTicks", 200, 20, 2400);
            scmHeadOnPassingDistance = builder
                    .comment("Distance in blocks to a head-on conflict at which both ships move to their own right to pass. 0 disables passing.")
                    .translation("createthrusters.configuration.scmHeadOnPassingDistance")
                    .defineInRange("scmHeadOnPassingDistance", 32.0D, 0.0D, 256.0D);
            scmCruiseAltitudeMaxClimb = builder
                    .comment("Highest climb in blocks a blocked aircraft searches for a clear cruising altitude. 0 disables climbing.")
                    .translation("createthrusters.configuration.scmCruiseAltitudeMaxClimb")
                    .defineInRange("scmCruiseAltitudeMaxClimb", 64.0D, 0.0D, 256.0D);
            scmVectorNozzleMaxStep = builder
                    .comment("Largest change per tick of a vector engine's nozzle, as a share of its half angle.")
                    .translation("createthrusters.configuration.scmVectorNozzleMaxStep")
                    .defineInRange("scmVectorNozzleMaxStep", 1.0D, 0.01D, 1.0D);
            scmVectorNozzleSmoothing = builder
                    .comment("Share of the remaining nozzle error closed each tick. Lower values are smoother but slower.")
                    .translation("createthrusters.configuration.scmVectorNozzleSmoothing")
                    .defineInRange("scmVectorNozzleSmoothing", 1.0D, 0.05D, 1.0D);
            scmFaceIntegralRate = builder
                    .comment("Share of the demand added each tick to the held level of redstone face controls such as hot air burners.")
                    .translation("createthrusters.configuration.scmFaceIntegralRate")
                    .defineInRange("scmFaceIntegralRate", 0.02D, 0.0D, 0.5D);
            scmFaceProportional = builder
                    .comment("Immediate share of the demand applied on top of a redstone face control's held level.")
                    .translation("createthrusters.configuration.scmFaceProportional")
                    .defineInRange("scmFaceProportional", 0.5D, 0.0D, 2.0D);
            scmBearingSlewDegreesPerSecond = builder
                    .comment("Fastest rate in degrees per second an SCM-driven bearing head moves toward its target.")
                    .translation("createthrusters.configuration.scmBearingSlewDegreesPerSecond")
                    .defineInRange("scmBearingSlewDegreesPerSecond", 180.0D, 5.0D, 720.0D);
            scmSteeringLagScale = builder
                    .comment("Scale on the response delay assumed for easing nozzles and tilting bearing heads. Higher values steer more gently and stably. 0 removes the delay compensation.")
                    .translation("createthrusters.configuration.scmSteeringLagScale")
                    .defineInRange("scmSteeringLagScale", 1.0D, 0.0D, 5.0D);
            scmBearingTiltResponse = builder
                    .comment("Share of its remaining tilt a vector bearing head closes each tick while the SCM steers it. Higher is faster; 1 is instant.")
                    .translation("createthrusters.configuration.scmBearingTiltResponse")
                    .defineInRange("scmBearingTiltResponse", 0.6D, 0.05D, 1.0D);
            builder.pop();
            builder.comment("Thruster propulsion, fuel, beam mode, and upgrade scaling").push("thruster");
            thrusterBaseThrust = builder
                    .comment("Base thrust at 100% throttle for normal thrusters. Default 900.")
                    .defineInRange("thrusterBaseThrust", 900.0D, 1.0D, 100000.0D);
            thrusterBaseAirflow = builder
                    .comment("Base airflow at 100% throttle")
                    .defineInRange("thrusterBaseAirflow", 80.0D, 0.0D, 100000.0D);
            thrusterBaseFuelUsePerTick = builder
                    .comment("Base fuel usage in mB/t at 100% throttle for a neutral fuel")
                    .defineInRange("thrusterBaseFuelUsePerTick", 5.6D, 0.01D, 1000.0D);
            thrusterFuelThrottleExponent = builder
                    .comment("Fuel curve exponent: >1 makes low throttle significantly more efficient")
                    .defineInRange("thrusterFuelThrottleExponent", 1.35D, 0.1D, 4.0D);
            enableThrusterEntityDamage = builder
                    .comment("Allow active thruster exhaust to damage living entities")
                    .define("enableThrusterEntityDamage", true);
            enableThrusterMobHaunting = builder
                    .comment("Allow haunting-upgraded thrusters to convert supported mobs instead of dropping loot on death")
                    .define("enableThrusterMobHaunting", true);
            beamThrustMultiplier = builder
                    .comment("Thrust multiplier for beam (focused/lense) thruster mode. Default 1.5")
                    .defineInRange("beamThrustMultiplier", 1.5D, 0.0D, 100.0D);
            oxidizedFuelThrustMultiplier = builder
                    .comment("Thrust multiplier applied to oxidized thruster fuels")
                    .defineInRange("oxidizedFuelThrustMultiplier", 1.5D, 0.0D, 100.0D);
            propulsionSimulatedOxidizedFuelBonusShare = builder
                    .comment("Propulsion Simulated Oxidized Fuel Bonus Offset")
                    .defineInRange("propulsionSimulatedOxidizedFuelBonusShare", 0.45D, 0.0D, 1.0D);
            denseFuelEfficiencyMultiplier = builder
                    .comment("Fuel efficiency multiplier for fluids tagged as dense thruster fuels")
                    .defineInRange("denseFuelEfficiencyMultiplier", 1.45D, 0.01D, 100.0D);
            lightFuelEfficiencyMultiplier = builder
                    .comment("Fuel efficiency multiplier for fluids tagged as light thruster fuels")
                    .defineInRange("lightFuelEfficiencyMultiplier", 1.0D, 0.01D, 100.0D);
            focusedModeFePerTick = builder
                    .comment("FE consumed per tick at 100% throttle when a thruster is in focused/beam mode. Scales linearly with throttle.")
                    .defineInRange("focusedModeFePerTick", 30.0D, 1.0D, 100000.0D);
            focusedModeFeCapacity = builder
                    .comment("Maximum FE a beam thruster can store internally")
                    .defineInRange("focusedModeFeCapacity", 100000, 1000, 10000000);
            propulsionUpgradeMaxMultiplier = builder
                    .comment("Maximum multiplier allowed from propulsion upgrades. Tiers apply 2x, 4x, 8x, and 16x before this cap.")
                    .defineInRange("propulsionUpgradeMaxMultiplier", 32.0D, 1.0D, 64.0D);
            builder.pop();

            builder.comment("RCS Thruster propulsion").push("rcs_thruster");
            rcsThrusterMaxThrust = builder
                    .comment("Maximum thrust in pN per RCS nozzle at full power. Shaft power scales up to this value at 256 RPM.")
                    .translation("createthrusters.configuration.rcsThrusterMaxThrust")
                    .defineInRange("rcsThrusterMaxThrust", 215.0D, 0.0D, 100000.0D);
            builder.pop();

            // ------------------------------------BEARINGS / GEARBOXES------------------------------------
            builder.comment("Servo Bearing pivot controls").push("thruster_bearing");
            bearingMaxPivotAngleDeg = builder
                    .comment("Maximum pivot angle in degrees when bearing receives full redstone differential")
                    .defineInRange("bearingMaxPivotAngleDeg", 90.0D, 1.0D, 180.0D);
            bearingSmoothing = builder
                    .comment("Bearing interpolation factor per tick (0 = no movement, 1 = snap)")
                    .defineInRange("bearingSmoothing", 0.25D, 0.0D, 1.0D);
            bearingDebounceTicks = builder
                    .comment("Bearing target debounce ticks before motion updates")
                    .defineInRange("bearingDebounceTicks", 2, 0, 40);
            builder.pop();

            builder.comment("Gyroscope and gearbox controls").push("gearbox");
            gearboxMaxStaticAngleDeg = builder
                    .comment("Default per-face angle limit for gyro input; explicit Smart Gearbox face limits override this value")
                    .defineInRange("gearboxMaxStaticAngleDeg", 90.0D, 1.0D, 180.0D);
            gearboxReverseWithRedstone = builder
                    .comment("Invert gearbox gyro-derived face angles and redstone outputs when the gearbox is powered")
                    .define("gearboxReverseWithRedstone", true);
            enablePerpetualEngine = builder
                    .comment("Allow Smart Gearboxes to generate SU in servo mode. False disables all servo SU output; bearings can still follow servo angles without SU.")
                    .translation("createthrusters.configuration.enablePerpetualEngine")
                    .define("enablePerpetualEngine", true);
            perpetualEngineSuOutput = builder
                    .comment("Constant SU provided per Smart Gearbox face while its target consistently loops between two angles.")
                    .translation("createthrusters.configuration.perpetualEngineSuOutput")
                    .defineInRange("perpetualEngineSuOutput", 32768, 0, Integer.MAX_VALUE);
            builder.pop();

            // ------------------------------------PISTONS / LOOT------------------------------------
            builder.comment("Scissor Piston extension limits").push("scissor_piston");
            scissorPistonMaxRange = builder
                    .comment("Maximum extension range, in blocks, after adding Scissor Arms")
                    .defineInRange("maxRange", 32, 1, 32);
            builder.pop();

            builder.comment("Optional loot and entity drops").push("loot");
            enableMobHeadDrops = builder
                    .comment("Allow mobs and players to drop heads through the addon's head-drop system")
                    .define("enableMobHeadDrops", true);
            builder.pop();

            // -----------------------------------------------------ENERGY-----------------------------------------------------
            builder.comment("Shared kinetic and Forge Energy conversion values").push("energy");
            feAtMaxRpm = builder
                    .comment("Forge Energy conversion rate in FE/t at 256 RPM. The alternator multiplies this by its efficiency; default 5883 keeps alternator output at 5000 FE/t with 0.85 efficiency.")
                    .defineInRange("feAtMaxRpm", 5883, 0, Integer.MAX_VALUE);
            maxStress = builder
                    .comment("Maximum stress for the Alternator and Industrial Motor in SU at 256 RPM.")
                    .defineInRange("maxStress", 96800, 0, Integer.MAX_VALUE);
            builder.pop();

            builder.comment("Industrial Motor energy input and speed limits").push("industrial_motor");
            electricMotorRpmRange = builder
                    .comment("Industrial Motor min/max RPM range.")
                    .defineInRange("motorRpmRange", 256, 1, Integer.MAX_VALUE);
            electricMotorMinimumConsumption = builder
                    .comment("Industrial Motor minimum required energy consumption in FE/t.")
                    .defineInRange("motorMinConsumption", 8, 0, Integer.MAX_VALUE);
            electricMotorMaxInput = builder
                    .comment("Industrial Motor max FE input transfer rate.")
                    .defineInRange("motorMaxInput", 5000, 0, Integer.MAX_VALUE);
            electricMotorCapacity = builder
                    .comment("Industrial Motor internal FE buffer.")
                    .defineInRange("motorCapacity", 5000, 0, Integer.MAX_VALUE);
            builder.pop();

            builder.comment("Alternator energy output and efficiency").push("alternator");
            alternatorMaxOutput = builder
                    .comment("Alternator max FE output transfer rate.")
                    .defineInRange("generatorMaxOutput", 5000, 0, Integer.MAX_VALUE);
            alternatorCapacity = builder
                    .comment("Alternator internal FE buffer.")
                    .defineInRange("generatorCapacity", 5000, 0, Integer.MAX_VALUE);
            alternatorEfficiency = builder
                    .comment("Alternator efficiency relative to the shared FE-at-256-RPM conversion rate.")
                    .defineInRange("generatorEfficiency", 0.85D, 0.01D, 1.0D);
            builder.pop();

            // ------------------------------------MOVEMENT / INTERACTIONS------------------------------------
            builder.comment("Powered Zipline movement and rope attachment behavior").push("powered_zipline");
            poweredZiplineRopeAttachmentInertiaDamping = builder
                    .comment("Powered Zipline hanging-rope anchor motion damping while ropes are attached. 0 = instant start/stop, 1 = strongest smoothing/coasting. Higher values reduce sway from hard starts and stops.")
                    .defineInRange("poweredZiplineRopeAttachmentInertiaDamping", 0.45D, 0.0D, 1.0D);
            builder.pop();

            builder.comment("Claw block targeting and entity pickup behavior").push("claw");
            clawCanGrabEntities = builder
                    .comment("Allow the Claw block to scan for and pick up living entities")
                    .define("clawCanGrabEntities", true);
            builder.pop();

            builder.comment("Entity Launcher throw and grapple behavior").push("entity_launcher");
            entityLauncherMaxKnockback = builder
                    .comment("Maximum knockback applied when a fully charged Entity Launcher throws a held entity")
                    .defineInRange("entityLauncherMaxKnockback", 4.0D, 0.1D, 64.0D);
            entityLauncherGrappleReelVelocity = builder
                    .comment("Maximum player pull velocity per tick while actively reeling toward a grapple anchor")
                    .defineInRange("entityLauncherGrappleReelVelocity", 0.62D, 0.01D, 8.0D);
            entityLauncherGrappleSlackPullVelocity = builder
                    .comment("Maximum player pull velocity per tick when only enforcing rope slack/length without active reel")
                    .defineInRange("entityLauncherGrappleSlackPullVelocity", 0.18D, 0.0D, 8.0D);
            entityLauncherGrappleMaxVelocity = builder
                    .comment("Maximum grapple movement velocity cap applied to the player")
                    .defineInRange("entityLauncherGrappleMaxVelocity", 0.78D, 0.1D, 16.0D);
            entityLauncherGrappleSwingAcceleration = builder
                    .comment("Tangential swing acceleration applied from movement input while grappling")
                    .defineInRange("entityLauncherGrappleSwingAcceleration", 0.045D, 0.0D, 2.0D);
            builder.pop();

            // ------------------------------------CONTROLLERS / TABLETS------------------------------------
            builder.comment("Advanced Contraption Controller graph limits").push("advanced_controller");
            computeModuleTopBlockDisplay = builder
                    .comment("[Experimental] Render an automatic, non-interactive ACC Display Slab on exposed Compute Modules. Shows installed cluster hardware usage; placing a block above hides it without affecting placement.")
                    .translation("createthrusters.configuration.computeModuleTopBlockDisplay")
                    .define("computeModuleTopBlockDisplay", false);
            requiresCpu = builder
                    .comment("Requires CPU. Enforce the ACC CPU budget: graphs whose average load exceeds the built-in 500 MHz CPU plus connected CPUs do not execute. Linked bidirectionally to Server > Features > Items > CPU Upgrades; disabled when Compute Modules are disabled.")
                    .translation("createthrusters.configuration.requiresCpu")
                    .define("requiresCpu", false);
            requiresRam = builder
                    .comment("Requires RAM. Enforce the ACC RAM budget: nodes and wires cannot be added beyond the built-in 256 MB plus connected RAM. Linked bidirectionally to Server > Features > Items > RAM Upgrades; disabled when Compute Modules are disabled.")
                    .translation("createthrusters.configuration.requiresRam")
                    .define("requiresRam", false);
            requiresSsd = builder
                    .comment("Requires SSD. Enforce the ACC storage budget: graphs cannot be saved beyond the built-in drive plus connected SSDs. When disabled, graphs of any size can be saved without an SSD, the same as disabling Compute Modules; always disabled when Compute Modules are disabled.")
                    .translation("createthrusters.configuration.requiresSsd")
                    .define("requiresSsd", false);
            advancedControllerMaxNodes = builder
                    .comment("Maximum number of nodes allowed across an Advanced Contraption Controller graph and its functions. Ignored while Requires RAM is enabled; the RAM budget limits nodes instead.")
                    .defineInRange("maxNodes", 512, 32, 4096);
            enableScmIk = builder
                    .comment("Enable experimental inverse-kinematics locomotion in the Advanced Contraption Controller")
                    .define("enableIk", false);
            builder.pop();

            builder.comment("App Ownership and persistance").push("diagnostic_tablet");
            appPurchaseScope = builder
                    .comment("Who owns the paid apps, PLAYER is shared across tablets, DEVICE is not.")
                    .defineEnum("appPurchaseScope", TabletAppPurchaseScope.PLAYER);
            builder.pop();
        }
    }

    // Keep world rules and feature gates on the server
    public static final class Server {
        // Gate optional compiled graph profiling on the server
        public final ModConfigSpec.BooleanValue nodeGraphProfiler;
        // Gate saved command execution and new command instances on this server
        public final ModConfigSpec.BooleanValue enableCommandNodes;
        // Hide buried ores in server-generated world hologram data
        public final ModConfigSpec.BooleanValue worldHologramObfuscateOres;
        // Enable thruster particles
        public final ModConfigSpec.BooleanValue enableThrusterParticles;
        // Thruster particle intensity
        public final ModConfigSpec.DoubleValue thrusterParticleIntensity;
        // Enable thruster bulk processing
        public final ModConfigSpec.BooleanValue enableThrusterBulkProcessing;
        // Thruster bulk processing full throttle multiplier
        public final ModConfigSpec.DoubleValue thrusterBulkProcessingFullThrottleMultiplier;
        // Enable gyroscope linking
        public final ModConfigSpec.BooleanValue enableGyroscopeLinking;
        // Gyroscope link range
        public final ModConfigSpec.IntValue gyroscopeLinkRange;
        // Controller orientation source max tilt in degrees
        public final ModConfigSpec.DoubleValue controllerOrientationSourceMaxTiltDegrees;
        // Allow thruster manual toggle
        public final ModConfigSpec.BooleanValue allowThrusterManualToggle;
        // Allow graphs to send chat to nearby players
        public final ModConfigSpec.BooleanValue allowNearbyChatBroadcast;
        // Retain the previous Java accessor for existing integrations
        @Deprecated
        public final ModConfigSpec.BooleanValue allowGlobalChatBroadcast;
        // Physics gantry belt wheel max distance
        public final ModConfigSpec.IntValue physicsGantryBeltWheelMaxDistance;
        // Shipping schedule work spread tick count
        public final ModConfigSpec.IntValue shippingScheduleWorkSpreadTicks;
        // Allow incomplete ground/sea vehicle and steering modes
        public final ModConfigSpec.BooleanValue enableScmGroundSea;
        // Allow incomplete plane vehicle mode
        public final ModConfigSpec.BooleanValue enableScmPlane;
        // Tracked block features
        public final Map<String, ModConfigSpec.ConfigValue<Boolean>> blockFeatures;
        // Tracked item features
        public final Map<String, ModConfigSpec.ConfigValue<Boolean>> itemFeatures;
        // Tracked entity features
        public final Map<String, ModConfigSpec.ConfigValue<Boolean>> entityFeatures;

        // Initialize the server
        private Server(ModConfigSpec.Builder builder) {
            builder.comment("Authoritative server-side behavior").push("server");
            builder.comment("World Hologram Projector").push("world_hologram_projector");
            worldHologramObfuscateOres = builder
                    .comment("Obfuscate Ores: replace ores below each column's surface with stone or deepslate before sending hologram data to clients.")
                    .translation("createthrusters.configuration.obfuscateOres")
                    .define("obfuscateOres", true);
            builder.pop();
            builder.comment("Server-owned content availability. Clients use these values while connected.").push("features");
            blockFeatures = defineFeatureGroup(builder, "blocks", CTFeatureToggles.blockDefaults());
            itemFeatures = defineFeatureGroup(builder, "items", CTFeatureToggles.itemDefaults());
            entityFeatures = defineFeatureGroup(builder, "entities", CTFeatureToggles.entityDefaults());
            builder.pop();
            builder.comment("Advanced Contraption Controller settings").push("advanced_controller");
            nodeGraphProfiler = builder
                    .comment("Experimental diagnostic feature. Not intended to be enabled. Collects graph and node timings only while a profiler sidebar is open; measurements add overhead while active.")
                    .translation("createthrusters.configuration.nodeGraphProfiler")
                    .define("nodeGraphProfiler", false);
            enableCommandNodes = builder
                    .comment("Allow Command nodes to execute and new Command nodes to be created. Disabled nodes remain saved but do not execute or appear in node libraries.")
                    .define("enableCommandNodes", true);
            allowNearbyChatBroadcast = builder
                    .comment("Allow Send Chat Message nodes to broadcast nearby: the same sub-level, or a centered 3x3 chunk area in the main world. Private messages remain available when disabled. The legacy config key is retained so existing opt-outs keep working.")
                    .define("allowGlobalChatBroadcast", true);
            allowGlobalChatBroadcast = allowNearbyChatBroadcast;
            builder.pop();
            enableThrusterParticles = builder
                    .comment("Spawn thruster exhaust particles while active")
                    .define("enableThrusterParticles", true);
            thrusterParticleIntensity = builder
                    .comment("Multiplier for active thruster particle count")
                    .defineInRange("thrusterParticleIntensity", 1.0D, 0.0D, 4.0D);
            enableThrusterBulkProcessing = builder
                    .comment("Force thruster air streams to bulk-process items using Create fan blasting or haunting")
                    .define("enableThrusterBulkProcessing", true);
            thrusterBulkProcessingFullThrottleMultiplier = builder
                    .comment("Bulk processing rate multiplier at 100% throttle, relative to Create's default fan processing speed. Processing scales linearly with throttle, so 50% throttle matches Create when this is 2.0")
                    .defineInRange("thrusterBulkProcessingFullThrottleMultiplier", 2.0D, 0.0D, 64.0D);
            enableGyroscopeLinking = builder
                    .comment("Allow linking Advanced Data Link blocks to Simulated gyro sensors")
                    .define("enableGyroscopeLinking", true);
            gyroscopeLinkRange = builder
                    .comment("Maximum block distance between selected gyro sensor and placed Advanced Data Link, matching Create's Display Link flow")
                    .defineInRange("gyroscopeLinkRange", 128, 1, 1024);
            controllerOrientationSourceMaxTiltDegrees = builder
                    .comment("Maximum tilt magnitude (degrees) when deriving orientation from Analogue Contraption Controller pitch/roll axes")
                    .defineInRange("controllerOrientationSourceMaxTiltDegrees", 45.0D, 1.0D, 89.0D);
            allowThrusterManualToggle = builder
                    .comment("Allow Use-key toggling of the enabled state on thrusters")
                    .define("allowThrusterManualToggle", true);
            physicsGantryBeltWheelMaxDistance = builder
                    .comment("Maximum allowed link distance for Physics Gantry Belt Wheel (hard capped to 64 blocks)")
                    .defineInRange("physicsGantryBeltWheelMaxDistance", 64, 1, 64);
            builder.comment("Advanced Contraption Controller and Ship Control Module tuning")
                    .push("ship_control");
            enableScmGroundSea = builder
                    .comment("Incomplete: enable SCM Ground/Sea vehicles and front-wheel, rear-wheel, four-wheel and tank steering. Disabled by default.")
                    .define("enableScmGroundSea", false);
            enableScmPlane = builder
                    .comment("Incomplete: enable SCM Plane vehicles. Disabled by default. Rudder steering remains available for airships.")
                    .define("enableScmPlane", false);
            shippingScheduleWorkSpreadTicks = builder
                    .comment("Spread shipping schedule maintenance and state updates over this many ticks. Ship physics control still runs every tick.")
                    .defineInRange("shippingScheduleWorkSpreadTicks", 2, 1, 4);
            builder.pop();
            builder.pop();
        }
    }
}

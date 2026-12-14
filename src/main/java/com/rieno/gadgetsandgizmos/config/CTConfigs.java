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
        COMMON.requiresCpu = SERVER.requiresCpu; COMMON.requiresRam = SERVER.requiresRam; COMMON.requiresSsd = SERVER.requiresSsd;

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

    public static boolean newControllerContentEnabled(){
        return !SERVER_SPEC.isLoaded() || SERVER.newAdvancedControllerModel.get();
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
        syncServerFeatureConfig(evt.getConfig());
        if(evt.getConfig().getSpec() == SERVER_SPEC && localServerFeatureConfig && SERVER.boilerDefaultsVersion.get() < 2){
            if(SERVER.boilerHeatedTemperature.get() == 65 && SERVER.boilerSeethingTemperature.get() == 80
                    || SERVER.boilerDefaultsVersion.get() == 0 && SERVER.boilerHeatedTemperature.get() == 75 && SERVER.boilerSeethingTemperature.get() == 90){
                SERVER.boilerHeatedTemperature.set(45D);
                SERVER.boilerSeethingTemperature.set(75D);
            }
            SERVER.boilerDefaultsVersion.set(2);
            SERVER_SPEC.save();
        }
    }

    // Handle the reload event
    public static void onReload(ModConfigEvent.Reloading evt) {
        syncServerFeatureConfig(evt.getConfig());
        if(evt.getConfig().getSpec() == SERVER_SPEC){
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if(server != null) server.execute(com.rieno.gadgetsandgizmos.lib.inventory.ContainerStorageNetworks::invalidate);
        }
    }

    public static boolean smartStorageRequiresEnderLink(){ return !SERVER_SPEC.isLoaded() || SERVER.smartStorageRequiresEnderLink.get(); }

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

        if(config.getSpec() == SERVER_SPEC){
            try{ config.getFullPath(); localServerFeatureConfig = true; }
            catch(IllegalStateException err){ localServerFeatureConfig = false; }
            ScmBuiltinControlModes.setGroundSeaEnabled(Boolean.TRUE.equals(SERVER.enableScmGroundSea.get()));
            ScmBuiltinControlModes.setPlaneEnabled(Boolean.TRUE.equals(SERVER.enableScmPlane.get()));
        }else return;
        if(!SERVER_SPEC.isLoaded() || !localServerFeatureConfig) return;

        featureToggleSnapshot = new FeatureToggleSnapshot(
                snapshotFeatureValues(SERVER.blockFeatures, CTFeatureToggles.blockDefaults()),
                snapshotFeatureValues(SERVER.itemFeatures, CTFeatureToggles.itemDefaults()),
                snapshotFeatureValues(SERVER.entityFeatures, CTFeatureToggles.entityDefaults()));
        FeatureToggleSnapshot snapshot = featureToggleSnapshot;
        CTFeatureToggles.applyServerOverrides(snapshot.blocks(), snapshot.items(), snapshot.entities());
        com.rieno.gadgetsandgizmos.neoforge.AccSettingsSync.syncFeatureTogglesToAllPlayers();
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
        // Select the alternative ACC body, translucent lid and local selection shape
        // Minimum zoom for ACC node body controls, labels and ports
        public final ModConfigSpec.DoubleValue accNodeDetailZoomThreshold;
        // Refresh rate for each visible camera feed
        public final ModConfigSpec.IntValue cameraMinimumRefreshRate;
        // Pixel resolution of the longest edge of each camera feed
        public final ModConfigSpec.IntValue cameraFeedResolution;
        // Terrain distance in chunks for camera feeds
        public final ModConfigSpec.IntValue cameraFeedRenderDistance;
        // Opt into additional distant-terrain passes for local camera feeds
        public final ModConfigSpec.BooleanValue cameraFeedLods;
        // Surface detail of miniature world and ship projections
        public final ModConfigSpec.EnumValue<HologramResolution> worldHologramProjectorResolution;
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
            cameraFeedRenderDistance = builder
                    .comment("Terrain distance in chunks for camera feeds. Remote feeds stream terrain already loaded around the camera. Higher values use more bandwidth and rendering time. Changes apply to active feeds.")
                    .translation("createthrusters.configuration.cameraFeedRenderDistance")
                    .defineInRange("cameraFeedRenderDistance", 6,
                            com.rieno.gadgetsandgizmos.lib.view.ViewSceneStreams.MIN_RENDER_DISTANCE,
                            com.rieno.gadgetsandgizmos.lib.view.ViewSceneStreams.MAX_RENDER_DISTANCE);
            cameraFeedLods = builder
                    .comment("Render cached Distant Horizons or Voxy LOD terrain in camera feeds. Disabled by default. Additional rendering uses more GPU time and memory, can reduce FPS and may lower feed refresh rates under load. Changes apply to active feeds.")
                    .translation("createthrusters.configuration.cameraFeedLods")
                    .define("cameraFeedLods", false);
            worldHologramProjectorResolution = builder
                    .comment("World Hologram Projector Resolution. FULL keeps original textured models. HIGH simplifies small projected blocks. MEDIUM always averages eligible solid faces; LOW also groups their colors, including nearby and layered terrain such as grass. Glass, thin blocks and block entity partials retain their models. Distant surfaces simplify further. Changes apply to active holograms.")
                    .translation("createthrusters.configuration.worldHologramProjectorResolution")
                    .defineEnum("worldHologramProjectorResolution", HologramResolution.FULL);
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
                    .comment("Use volumetric afterburner plumes for fuel thrusters and volumetric ion plumes for focused thrusters")
                    .define("useThrusterPlumeV2Renderer", true);
            usePlumeMetaballRendering = builder
                    .comment("Use Plume metaball rendering for the active V2 exhaust, including focused ion haze; disabled uses a smooth plume")
                    .define("usePlumeMetaballRendering", true);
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
        @Deprecated public ModConfigSpec.BooleanValue requiresCpu;
        @Deprecated public ModConfigSpec.BooleanValue requiresRam;
        @Deprecated public ModConfigSpec.BooleanValue requiresSsd;
        public final ModConfigSpec.BooleanValue computeModuleTopBlockDisplay;
        // Advanced controller max nodes
        public final ModConfigSpec.IntValue advancedControllerMaxNodes;
        // Allow Flight Control graph nodes without their dedicated blocks
        public final ModConfigSpec.BooleanValue easyFlightControlIntegration;
        public final ModConfigSpec.IntValue scmTrafficStandoffTicks;
        public final ModConfigSpec.IntValue scmTrafficStandoffReleaseTicks;
        public final ModConfigSpec.DoubleValue scmHeadOnPassingDistance;
        public final ModConfigSpec.DoubleValue scmCruiseAltitudeMaxClimb;
        public final ModConfigSpec.DoubleValue scmMinimumCruiseHeight;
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
            scmMinimumCruiseHeight = builder
                    .comment("Minimum flight cruise clearance in blocks above the surveyed terrain, measured below the ship hull. Docking and final arrival retain their required heights.")
                    .translation("createthrusters.configuration.scmMinimumCruiseHeight")
                    .defineInRange("scmMinimumCruiseHeight", 20.0D, 0.0D, 256.0D);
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
                    .comment("Render an automatic, non-interactive ACC Display Slab on exposed Compute Modules. Shows installed cluster hardware usage; placing a block above hides it without affecting placement.")
                    .translation("createthrusters.configuration.computeModuleTopBlockDisplay")
                    .define("computeModuleTopBlockDisplay", true);
            advancedControllerMaxNodes = builder
                    .comment("Maximum number of nodes allowed across an Advanced Contraption Controller graph and its functions. Ignored while Requires RAM is enabled; the RAM budget limits nodes instead.")
                    .defineInRange("maxNodes", 512, 32, 4096);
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
        public final ModConfigSpec.BooleanValue newAdvancedControllerModel;
        public final ModConfigSpec.DoubleValue rcsThrusterMaxSuPerNozzle;
        public final ModConfigSpec.BooleanValue requiresCpu, requiresRam, requiresSsd, moduleOverclocking;
        public final ModConfigSpec.DoubleValue simulatedWorkMultiplier;
        public final ModConfigSpec.IntValue enderLinkFePerTick;
        public final ModConfigSpec.BooleanValue smartStorageRequiresEnderLink;
        public final ModConfigSpec.IntValue overclockFePerQuantum, overclockTemperatureFeAtSeething, overclockLoadFeAtLimit, boilerDefaultsVersion;
        public final ModConfigSpec.DoubleValue computeTier1Watts, computeTier2Watts, computeTier3Watts, computeFePerWatt;
        public final ModConfigSpec.DoubleValue ocDemandPerUpgrade, ocHeatDemandPerCpu, ocTier2DemandMultiplier, ocTier3DemandMultiplier,
                ocTier2HeatMultiplier, ocTier3HeatMultiplier;
        public final ModConfigSpec.DoubleValue coolingFans, coolingWater, coolingCopper, coolingTanks, coolingBoilers,
                coolingThermalMass, coolingThermalInterface, boilerStartTemperature, boilerHeatedTemperature, boilerSeethingTemperature;
        public final ModConfigSpec.DoubleValue overclockLoadQuantumMicros, overclockMultiplier, overclockHeatPerFullLoad, overclockPassiveCooling;
        public final ModConfigSpec.DoubleValue overclockWarmupHeatMultiplier, overclockSustainedHeatMultiplier;
        public final ModConfigSpec.DoubleValue overclockHeatWarmupStart, overclockHeatWarmupEnd, overclockTemperatureFeReference;
        public final ModConfigSpec.DoubleValue coolingBoilerTransferStart, coolingBoilerTransferEnd;
        public final ModConfigSpec.DoubleValue overclockHeatExponent, baseFanCooling, baseWaterCooling, baseCopperCooling,
                baseTankCooling, baseBoilerCooling, baseInterfaceCooling, coolingSaturationStart, coolingSaturationRange, coolingSaturationExponent, coolingMinimumEfficiency,
                coolingTemperatureBoostLimit;

        // Gate optional compiled graph profiling on the server
        public final ModConfigSpec.BooleanValue nodeGraphProfiler;
        public final ModConfigSpec.BooleanValue accMultiplayerEditing;
        // Gate saved command execution and new command instances on this server
        public final ModConfigSpec.BooleanValue enableCommandNodes;
        // Hide buried ores in server-generated world hologram data
        public final ModConfigSpec.BooleanValue worldHologramObfuscateOres;
        public final ModConfigSpec.IntValue worldHologramMaxChunkRange;
        // Enable thruster particles
        public final ModConfigSpec.BooleanValue enableThrusterParticles;
        // Allow experimental shared thruster multiblocks
        public final ModConfigSpec.BooleanValue thrusterMultiblocksEnabled;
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

        public static double simulatedWorkMultiplier(){
            return SERVER_SPEC.isLoaded() ? SERVER.simulatedWorkMultiplier.get()
                    : com.rieno.gadgetsandgizmos.lib.control.SimulatedComputeProfiler.DEFAULT_WORK_MULTIPLIER;
        }

        public com.rieno.gadgetsandgizmos.lib.control.ComputeOverclockDemand.Settings demandSettings(){
            return new com.rieno.gadgetsandgizmos.lib.control.ComputeOverclockDemand.Settings(
                    ocDemandPerUpgrade.get(), ocHeatDemandPerCpu.get(), ocTier2DemandMultiplier.get(), ocTier3DemandMultiplier.get(),
                    ocTier2HeatMultiplier.get(), ocTier3HeatMultiplier.get());
        }
        public com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.Settings coolingSettings(){
            return new com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.Settings(coolingFans.get(), coolingWater.get(), coolingCopper.get(),
                    coolingTanks.get(), coolingBoilers.get(), coolingThermalMass.get(), coolingThermalInterface.get());
        }
        public com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.TransferSettings transferSettings(){
            return new com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.TransferSettings(baseFanCooling.get(), baseWaterCooling.get(),
                    baseCopperCooling.get(), baseTankCooling.get(), baseBoilerCooling.get(), baseInterfaceCooling.get(),
                    coolingSaturationStart.get(), coolingSaturationRange.get(), coolingSaturationExponent.get(), coolingMinimumEfficiency.get())
                    .withTemperatureBoostLimit(coolingTemperatureBoostLimit.get());
        }
        public com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.BoilerSettings boilerSettings(){
            return new com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.BoilerSettings(
                    boilerStartTemperature.get(), boilerHeatedTemperature.get(), boilerSeethingTemperature.get());
        }
        public com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.BoilerSettings boilerCoolingSettings(){
            double start = coolingBoilerTransferStart.get(), end = Math.max(start, coolingBoilerTransferEnd.get());
            return new com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.BoilerSettings(start, start, end);
        }

        // Initialize the server
        private Server(ModConfigSpec.Builder builder) {
            builder.comment("Authoritative server-side behavior").push("server");
            newAdvancedControllerModel = builder
                    .comment("Use the new ACC and Smart Tablet models and enable crafting and listing Network Linkers and Cassettes. Synced to all players. Smart container tablets keep their original model; existing legacy linkers remain functional.")
                    .translation("createthrusters.configuration.newAdvancedControllerModel")
                    .define("newAdvancedControllerModel", true);
            smartStorageRequiresEnderLink = builder
                    .comment("Require an active Ender Link in the ACC compute cluster to form Smart Storage networks, including within the same world. Does not change SCM logistics or docking transfers.")
                    .translation("createthrusters.configuration.smartStorageRequiresEnderLink")
                    .define("smartStorageRequiresEnderLink", true);
            builder.comment("RCS Thruster kinetic load").push("rcs_thruster");
            rcsThrusterMaxSuPerNozzle = builder
                    .comment("Maximum SU per nozzle at full throttle and 256 RPM. Each nozzle scales independently with throttle and absolute shaft speed, up to this maximum. Self-powered RCS thrusters do not consume shaft stress.")
                    .translation("createthrusters.configuration.rcsThrusterMaxSuPerNozzle")
                    .defineInRange("maxSuPerNozzle", 32.0D, 0.0D, 1000000.0D);
            builder.pop();
            builder.comment("Compute module and cluster operating rules").push("compute_module");
            simulatedWorkMultiplier = builder.comment("Gameplay cost multiplier for cached graph, Lua and SCM work after baseline balancing. Simple graphs fit the built-in CPU; normal upgrades add capacity; overclocking is an optional boost. Does not scale cooling, FE tariffs or RAM/SSD capacity.").defineInRange("simulatedWorkMultiplier", 24D, .01D, 1000D);
            enderLinkFePerTick = builder.comment("Passive FE consumed per tick per installed Ender Link. Charged once per physical compute cluster, shared by its ACCs. Zero disables the energy cost.")
                    .translation("createthrusters.configuration.enderLinkFePerTick").defineInRange("enderLinkFePerTick", 500, 0, 1000000000);
            requiresCpu = builder.comment("Require enough CPU capacity for ACC workloads.").translation("createthrusters.configuration.requiresCpu").define("requiresCpu", true);
            requiresRam = builder.comment("Require enough installed RAM for ACC graphs.").translation("createthrusters.configuration.requiresRam").define("requiresRam", true);
            requiresSsd = builder.comment("Require enough fixed SSD capacity to save ACC graphs.").translation("createthrusters.configuration.requiresSsd").define("requiresSsd", true);
            moduleOverclocking = builder.comment("Enable FE-powered module overclocking, cooling and thermal shutdown.")
                    .translation("createthrusters.configuration.moduleOverclocking").define("moduleOverclocking", true);
            overclockFePerQuantum = builder.comment("FE consumed per normalized CPU load quantum each server tick. One fully used cluster represents one reference CPU, regardless of installed clock speeds.").defineInRange("fePerLoadQuantum", 10, 0, 1000000);
            overclockLoadQuantumMicros = builder.comment("Normalized reference CPU work in microseconds per energy quantum.").defineInRange("loadQuantumMicros", 5D, .001D, 1000000D);
            overclockMultiplier = builder.comment("Multiplier for installed CPU and RAM capacity while fully powered and below thermal shutdown. SSD capacity is unchanged.").defineInRange("overclockMultiplier", 1.25D, 1D, 16D);
            computeTier1Watts = builder.comment("Base operating watts per physical Tier 1 CPU, shared by FE and 240 V Power Grid inputs. Cores are not billed as additional CPUs.").defineInRange("tier1CpuWatts", 70D, 0D, 1000000D);
            computeTier2Watts = builder.comment("Base operating watts per physical Tier 2 CPU.").defineInRange("tier2CpuWatts", 140D, 0D, 1000000D);
            computeTier3Watts = builder.comment("Base operating watts per physical Tier 3 CPU.").defineInRange("tier3CpuWatts", 240D, 0D, 1000000D);
            computeFePerWatt = builder.comment("FE per watt per tick when Power Grid is absent. When installed, the smart-battery Power Grid conversion config is used for both inputs.").defineInRange("fePerWatt", 10D, .000001D, 1000000D);
            overclockLoadFeAtLimit = builder.comment("Additional FE/t once per cluster at its configured CPU overclock limit. Scales quadratically with executed utilization, and is converted to equivalent watts for Power Grid. No heat contribution and no draw during thermal shutdown.").defineInRange("loadFeAtOverclockLimit", 20000, 0, 1000000000);
            overclockHeatPerFullLoad = builder.comment("Base heat from executed simulated work, limited per physical CPU upgrade before bounded utilization amplification. RAM and SSD usage generate no heat.").defineInRange("heatPerFullLoad", .10D, 0D, 10D);
            overclockWarmupHeatMultiplier = builder.comment("CPU heat multiplier at and below heatWarmupStartTemperature. Independent of boiler output thresholds.").defineInRange("warmupHeatMultiplier", 4D, 1D, 10D);
            overclockSustainedHeatMultiplier = builder.comment("CPU heat multiplier at and above heatWarmupEndTemperature. Independent of boiler output thresholds, FE tariffs and idle temperature.").defineInRange("sustainedHeatMultiplier", 2.5D, 1D, 10D);
            overclockHeatWarmupStart = builder.comment("Start of the CPU heat warm-up curve. Boiler steam settings never affect this temperature.").defineInRange("heatWarmupStartTemperature", 40D, 20D, 1000D);
            overclockHeatWarmupEnd = builder.comment("End of the CPU heat warm-up curve. Uses the original 75 C thermal reference, independently of boiler heated output.").defineInRange("heatWarmupEndTemperature", 75D, 20.01D, 1000D);
            overclockPassiveCooling = builder.comment("Base passive cooling coefficient: multiplied by 60 thermal units/t and the nonlinear temperature/saturation factor.").defineInRange("passiveCooling", .0005D, 0D, .1D);
            overclockHeatExponent = builder.comment("Exponential cluster utilization amplification applied on top of simulated work. At 100% usage the multiplier is 2; 0 disables amplification while keeping heat proportional to simulated work.").defineInRange("heatExponent", 3D, 0D, 10D);
            ocDemandPerUpgrade = builder.comment("OC demand per upgrade: scalar for small idle FE maintenance per installed CPU, RAM and SSD, using fePerLoadQuantum FE/t as the Tier 1 baseline. The temperature surcharge is charged once per cluster.").defineInRange("ocDemandPerUpgrade", 1D, 0D, 100D);
            ocHeatDemandPerCpu = builder.comment("OC heat demand per CPU: scalar applied to simulated CPU work after distribution across CPUs. CPU count is not multiplied into the work again. RAM and SSD never add heat.").defineInRange("ocHeatDemandPerCpu", 1D, 0D, 100D);
            ocTier2DemandMultiplier = builder.comment("Tier 2 demand multiplier for upgrade FE maintenance and CPU energy usage. Tier 1 uses 1.0. Default 1.1 makes Tier 2 ten percent less efficient.").defineInRange("ocTier2DemandMultiplier", 1.1D, 1D, 10D);
            ocTier3DemandMultiplier = builder.comment("Tier 3 demand multiplier for CPU, RAM and SSD FE maintenance and CPU energy usage. Default 1.15 makes Tier 3 fifteen percent less efficient than Tier 1. RAM and SSD add no heat.").defineInRange("ocTier3DemandMultiplier", 1.15D, 1D, 10D);
            ocTier2HeatMultiplier = builder.comment("Tier 2 CPU heat multiplier, independent of FE demand. Default adds 2.5 percent heat over Tier 1.").defineInRange("ocTier2HeatMultiplier", 1.025D, 1D, 10D);
            ocTier3HeatMultiplier = builder.comment("Tier 3 CPU heat multiplier, independent of FE demand. Default adds 5 percent heat over Tier 1.").defineInRange("ocTier3HeatMultiplier", 1.05D, 1D, 10D);
            overclockTemperatureFeAtSeething = builder.comment("Extra FE/t for the entire cluster at temperatureFeReferenceTemperature. Charged once, independent of upgrade count, and scaled linearly from 20 C. Separate from CPU usage and small per-upgrade idle maintenance.")
                    .defineInRange("temperatureFeAtSeething", 9500, 0, 1000000000);
            overclockTemperatureFeReference = builder.comment("Reference temperature for the thermal FE surcharge. Independent of boiler steam thresholds, so adjusting steam output cannot change the cluster power requirement.").defineInRange("temperatureFeReferenceTemperature", 90D, 20.01D, 1000D);
            builder.comment("Cooling performance multipliers. Zero disables the respective contribution; geometry, flow and RPM still scale it.").push("cooling");
            coolingFans = builder.comment("Cooling strength of each blowing fan, scaled by its RPM.").defineInRange("fanMultiplier", 1D, 0D, 100D);
            coolingWater = builder.comment("Cooling per mB/t actually pumped into module coolant buffers.").defineInRange("waterFlowMultiplier", 1D, 0D, 100D);
            coolingCopper = builder.comment("Heat dissipation from exposed copper surfaces.").defineInRange("copperMultiplier", 1D, 0D, 100D);
            coolingTanks = builder.comment("Heat dissipation from tank surfaces, including the bonus from stored water.").defineInRange("tankMultiplier", 1D, 0D, 100D);
            coolingBoilers = builder.comment("Additional boiler heat extraction from water supply and seething steam.").defineInRange("boilerMultiplier", 1D, 0D, 100D);
            coolingThermalMass = builder.comment("Heat capacity added by copper, tanks, boilers and stored water, with diminishing returns for large radiators. Higher values slow heating and cooling.").defineInRange("thermalMassMultiplier", 1D, 0D, 100D);
            coolingThermalInterface = builder.comment("Heat transfer through each contact between modules and their connected radiator.").defineInRange("thermalInterfaceMultiplier", 1D, 0D, 100D);
            baseFanCooling = builder.comment("Unsaturated heat moved per tick by one blowing fan at 64 RPM, before its multiplier and RPM scaling.").defineInRange("fanBaseCoolingPerTick", .21D, 0D, 10000D);
            baseWaterCooling = builder.comment("Unsaturated heat moved per tick for each mB/t delivered into a module coolant buffer.").defineInRange("waterBaseCoolingPerMilliBucket", .06D, 0D, 10000D);
            baseCopperCooling = builder.comment("Unsaturated heat moved per tick per exposed copper face.").defineInRange("copperBaseCoolingPerFace", .0156D, 0D, 10000D);
            baseTankCooling = builder.comment("Unsaturated heat moved per tick per exposed dry tank face. Water filling increases this up to twice the base.").defineInRange("tankBaseCoolingPerFace", .009D, 0D, 10000D);
            baseBoilerCooling = builder.comment("Base extra heat transfer per boiler steam face; also scales boiler body and water-flow extraction.").defineInRange("boilerBaseCoolingPerTick", .018D, 0D, 10000D);
            baseInterfaceCooling = builder.comment("Unsaturated heat transfer per module/copper contact face per tick. Tank contacts use 75% of this base.").defineInRange("timBaseCoolingPerFace", .48D, 0D, 10000D);
            coolingSaturationStart = builder.comment("Degrees C where exponential TIM saturation begins reducing cooling effectiveness.").defineInRange("saturationStartTemperature", 40D, 20D, 1000D);
            coolingSaturationRange = builder.comment("Temperature rise above saturation start used to scale exponential decay. Larger ranges saturate more slowly.").defineInRange("saturationTemperatureRange", 60D, .01D, 1000D);
            coolingSaturationExponent = builder.comment("TIM saturation decay strength. Higher values lose TIM efficiency faster down to minimumTimEfficiency; zero disables saturation. Temperature difference still drives heat transfer.").defineInRange("saturationExponent", 1.5D, 0D, 10D);
            coolingMinimumEfficiency = builder.comment("Minimum fraction of TIM transfer efficiency retained after saturation. Prevents hot clusters losing all cooling; 0 restores unbounded decay.").defineInRange("minimumTimEfficiency", .35D, 0D, 1D);
            coolingTemperatureBoostLimit = builder.comment("Maximum temperature-difference boost before TIM saturation. Transfer approaches this limit gradually so rising temperature cannot multiply cooling without bound. Default 10 preserves useful hot cooling while allowing heavy CPU work to heat a boiler. 0 restores the previous linear temperature boost.").defineInRange("temperatureBoostLimit", 10D, 0D, 100D);
            coolingBoilerTransferStart = builder.comment("Start of the boiler radiator heat-transfer curve. Independent of steam output thresholds.").defineInRange("boilerTransferStartTemperature", 40D, 20.01D, 1000D);
            coolingBoilerTransferEnd = builder.comment("Full reference transfer temperature for boiler radiator cooling. Preserves the original 90 C thermal reference independently of boiler seething output.").defineInRange("boilerTransferReferenceTemperature", 90D, 20.01D, 1000D);
            builder.pop();
            builder.comment("Boiler heat curve in degrees C. Full heated output is raised to at least the start temperature; seething is raised to at least full heated output.").push("boiler");
            boilerDefaultsVersion = builder.comment("Tracks migration of the previous default boiler thresholds to 45/75 C. Custom threshold pairs are preserved.").defineInRange("defaultsVersion", 0, 0, 2);
            boilerStartTemperature = builder.comment("Start providing one total heat bar across the boiler's module contacts.").defineInRange("startTemperature", 40D, 20.01D, 1000D);
            boilerHeatedTemperature = builder.comment("Reach the output of ordinary heated blaze burners across the available module contacts, capped by boiler size.").defineInRange("heatedTemperature", 45D, 20.01D, 1000D);
            boilerSeethingTemperature = builder.comment("Reach seething burner output. Affects steam output only; cluster heat, cooling and power curves have separate settings.").defineInRange("seethingTemperature", 75D, 20.01D, 1000D);
            builder.pop();
            builder.pop();

            builder.comment("World Hologram Projector").push("world_hologram_projector");
            worldHologramMaxChunkRange = builder
                    .comment("Maximum side length in chunks for World Hologram Projector scans. 9 means 9x9 chunks.")
                    .translation("createthrusters.configuration.worldHologramMaxChunkRange")
                    .defineInRange("maxChunkRange", 9, 1, 31);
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
            accMultiplayerEditing = builder
                    .comment("Experimental: share one draft and live collaborator cursors between players editing the same ACC. Apply remains manual.")
                    .translation("createthrusters.configuration.accMultiplayerEditing")
                    .define("accMultiplayerEditing", false);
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
            builder.comment("Thruster multiblock settings").translation("createthrusters.configuration.thrusters").push("thrusters");
            thrusterMultiblocksEnabled = builder
                    .comment("[EXPERIMENTAL] Allow matching thrusters to form filled multiblocks up to 3x3x3 with shared controls and resources. Disabled groups return to individual thrusters. Plume merging remains enabled independently.")
                    .translation("createthrusters.configuration.thrusterMultiblocksEnabled")
                    .define("multiblockEnabled", false);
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

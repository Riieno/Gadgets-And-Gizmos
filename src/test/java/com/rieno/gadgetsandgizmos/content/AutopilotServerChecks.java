package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.lib.access.LoadedBlockEntities;
import com.rieno.gadgetsandgizmos.lib.navigation.ObstacleDetourPlanner;
import com.rieno.gadgetsandgizmos.lib.navigation.SablePathfinder;
import com.rieno.gadgetsandgizmos.lib.physics.SubLevelParticleOcclusion;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.rieno.gadgetsandgizmos.registry.CTItems;
import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// Exercise loaded world and Sable collision shapes, RCS teardown and registered tooltip consumers
@EventBusSubscriber(modid = "createthrusters")
public final class AutopilotServerChecks{
    private static int checks;
    private static final List<ServerSubLevel> bodies = new ArrayList<>();

    @EventBusSubscriber(modid = "createthrusters", bus = EventBusSubscriber.Bus.MOD)
    public static final class FixtureItems{
        private static Item tooltip;
        @SubscribeEvent public static void register(RegisterEvent event){
            if(!Boolean.getBoolean("createthrusters.autopilotChecks") || !event.getRegistryKey().equals(Registries.ITEM)) return;
            event.register(Registries.ITEM, net.minecraft.resources.ResourceLocation.parse("createthrusters:autopilot_tooltip_check"), () -> {
                tooltip = new CTTooltipBlockItem(CTBlocks.RCS_THRUSTER.get(), new Item.Properties()){
                    @Override protected void appendCreateDescription(ItemStack stack, List<Component> lines){
                        lines.add(Component.literal("Hold [Shift] for summary"));
                    }
                };
                return tooltip;
            });
        }
    }

    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(!Boolean.getBoolean("createthrusters.autopilotChecks")) return;
        try{
            var level = event.getServer().overworld();
            for(int x = -3; x <= 5; x++) for(int z = -3; z <= 3; z++) level.getChunk(x, z);
            terrain(level);
            otherShip(level);
            rcs(level);
            unloadedNetwork(level);
            telemetryOrientation(level);
            com.mojang.logging.LogUtils.getLogger().info("AUTOPILOT SERVER CHECKS PASSED: {} assertions", checks);
        }catch(Throwable error){
            com.mojang.logging.LogUtils.getLogger().error("AUTOPILOT SERVER CHECKS FAILED", error);
        }finally{
            var container = SubLevelContainer.getContainer(event.getServer().overworld());
            for(var body : bodies) container.removeSubLevel(body, dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
            container.processSubLevelRemovals();
            bodies.clear();
            event.getServer().halt(false);
        }
    }

    private static void telemetryOrientation(ServerLevel level) throws Exception{
        var pose = new Pose3d();
        pose.position().set(0, 160, 0);
        var body = (ServerSubLevel)SubLevelContainer.getContainer(level).allocateNewSubLevel(pose);
        bodies.add(body);
        BlockPos pos = body.getPlot().getCenterBlock();
        body.getPlot().newEmptyChunk(new net.minecraft.world.level.ChunkPos(pos));
        body.logicalPose().rotationPoint().set(pos.getX() + .5D, pos.getY() + .5D, pos.getZ() + .5D);
        level.setBlock(pos, CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState(), 3);
        body.getPlot().updateBoundingBox(); body.forceUpdateGlobalBounds();
        var controller = (AdvancedContraptionControllerBlockEntity)level.getBlockEntity(pos);
        var runtime = new ShipControlModuleRuntime(controller);
        try{
            set(runtime, "rootSubLevel", body);
            set(runtime, "map", new ShipControlMap(java.util.UUID.randomUUID(), "minecraft:overworld", body.getUniqueId(),
                    pos, Vec3.atCenterOf(pos), List.of(), level.getGameTime()));
            Class<?> telemetry = Class.forName(ShipControlModuleRuntime.class.getName() + "$Telemetry");
            var constructor = telemetry.getDeclaredConstructor(boolean.class, Vec3.class, Vec3.class, Vec3.class, Vec3.class, Vec3.class);
            constructor.setAccessible(true);
            set(runtime, "cachedTelemetry", constructor.newInstance(true, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO));
            set(runtime, "telemetryTick", level.getGameTime());
            set(runtime, "telemetryRootId", body.getUniqueId());
            Class<?> command = Class.forName(ShipControlModuleRuntime.class.getName() + "$ActiveShipCommand");
            var target = command.getDeclaredMethod("target", String.class, String.class, Vec3.class, double.class, double.class, boolean.class);
            target.setAccessible(true);
            var scheduled = ShipControlModuleRuntime.class.getDeclaredMethod("isScheduledTraffic", command);
            scheduled.setAccessible(true);
            for(String id : List.of("shipping_schedule_route", "shipping_schedule_queue_hover", "shipping_schedule_route_terminal",
                    "graph_dock:shipping_schedule_departure:exit")){
                check((boolean)scheduled.invoke(null, target.invoke(null, id, "ship_navigate", new Vec3(25, 64, 10), 8D, 1D, true)),
                        "The scheduler owns traffic targets for " + id);
            }
            check(!(boolean)scheduled.invoke(null, target.invoke(null, "player_navigate", "ship_navigate", new Vec3(25, 64, 10), 8D, 1D, true)),
                    "Ordinary Navigate commands retain independent traffic avoidance");
            for(Direction forward : Direction.values()) for(Direction up : Direction.values()){
                if(!com.rieno.gadgetsandgizmos.lib.scm.ScmOrientation.isValid(forward, up)) continue;
                var frame = new com.rieno.gadgetsandgizmos.lib.scm.ScmOrientation(forward, up);
                controller.getScmConfigurationProfile().setOrientationOverride(frame);
                for(Vec3 angles : List.of(Vec3.ZERO, new Vec3(24, 130, -37), new Vec3(-32, -145, 62))){
                    var world = new org.joml.Quaterniond().rotationYXZ(Math.toRadians(angles.y), Math.toRadians(angles.x), Math.toRadians(angles.z));
                    var physical = new org.joml.Quaterniond(world).mul(frame.rotation().conjugate());
                    body.logicalPose().orientation().set(physical);
                    var raw = physical.getEulerAnglesXYZ(new org.joml.Vector3d());
                    set(runtime, "cachedTelemetry", constructor.newInstance(true, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO,
                            new Vec3(Math.toDegrees(raw.x), Math.toDegrees(raw.y), Math.toDegrees(raw.z)),
                            com.rieno.gadgetsandgizmos.lib.control.OrientationMath.pitchYawRollDegrees(physical)));
                    Vec3 reported = new Vec3(runtime.graphValue("pitch").asNumber(), runtime.graphValue("yaw").asNumber(), runtime.graphValue("roll").asNumber());
                    check(reported.distanceTo(angles) < 1.0E-4D,
                            "Ship Telemetry respects live SCM axes " + forward + "/" + up + " at " + angles + ": " + reported);
                }
            }
            set(runtime, "cachedTelemetry", constructor.newInstance(false, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO));
            check(runtime.graphValue("yaw").asNumber() == 0 && runtime.graphValue("pitch").asNumber() == 0
                    && runtime.graphValue("roll").asNumber() == 0, "Unavailable ships keep zero attitude outputs");
        }finally{
            var live = ShipControlModuleRuntime.class.getDeclaredField("LIVE_RUNTIMES"); live.setAccessible(true);
            ((java.util.Set<?>)live.get(null)).remove(runtime);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private static void set(Object object, String name, Object value) throws Exception{
        var field = object.getClass().getDeclaredField(name); field.setAccessible(true); field.set(object, value);
    }

    private static void terrain(ServerLevel level){
        for(int x = 12; x <= 24; x++) for(int z = -24; z <= 24; z++) for(int y = 75; y <= 108; y++)
            level.setBlock(new BlockPos(x, y, z), (y > 104 ? Blocks.OAK_LEAVES : Blocks.STONE).defaultBlockState(), 2);
        Vec3 start = new Vec3(0, 82, 0), target = new Vec3(40, 82, 0);
        var plan = ObstacleDetourPlanner.queue(new ObstacleDetourPlanner.Request(start, target,
                new Vec3(1, 0, 0), 3, 3, 64, true, true));
        var hull = List.of(new AABB(-1, -1, -1, 1, 1, 1), new AABB(-1, -1, 2, 1, 1, 4));
        SablePathfinder.Validator validator = SablePathfinder.compoundCollisionValidator(
                SablePathfinder.CollisionOptions.DEFAULT, query -> hull.stream().map(box -> box.move(query.start())).toList(), 0.125D);
        var safety = new SablePathfinder.Safety(4, 2, 1);
        for(int step = 0; !plan.finished() && step < 2000; step++) plan.advancePending((from, to) -> validator.validate(
                new SablePathfinder.Query(level, from, to, safety, SablePathfinder.RouteMode.FLIGHT)).result(), 4, () -> true);
        check(!plan.waypoints().isEmpty(), "Native world shapes permit a complete terrain bypass");
        Vec3 cursor = start;
        for(Vec3 point : plan.waypoints()){
            check(validator.validate(new SablePathfinder.Query(level, cursor, point, safety,
                    SablePathfinder.RouteMode.FLIGHT)).result() == SablePathfinder.TraversalResult.CLEAR,
                    "Every native terrain leg clears the connected compound hull");
            cursor = point;
        }
        var straight = validator.validate(new SablePathfinder.Query(level, start, target, safety, SablePathfinder.RouteMode.FLIGHT));
        check(straight.result() == SablePathfinder.TraversalResult.BLOCKED, "Terrain and leaves block a direct world-level route");
    }

    private static void otherShip(ServerLevel level){
        var pose = new Pose3d();
        pose.position().set(8, 130, 0);
        var body = (ServerSubLevel)SubLevelContainer.getContainer(level).allocateNewSubLevel(pose);
        bodies.add(body);
        var plot = body.getPlot();
        BlockPos centre = plot.getCenterBlock();
        plot.newEmptyChunk(new net.minecraft.world.level.ChunkPos(centre));
        body.logicalPose().rotationPoint().set(centre.getX() + 0.5D, centre.getY() + 0.5D, centre.getZ() + 0.5D);
        level.setBlock(centre, Blocks.STONE.defaultBlockState(), 3);
        plot.updateBoundingBox();
        body.forceUpdateGlobalBounds();
        var hull = List.of(new AABB(-0.5, 129.5, -0.5, 0.5, 130.5, 0.5));
        var sweep = SubLevelParticleOcclusion.beginSweptBoundsBlockingDistanceScan(level, null,
                new Vec3(0, 130, 0), new Vec3(1, 0, 0), 16, hull, true, Set.of(), true, 0);
        sweep.advance(Integer.MAX_VALUE, Long.MAX_VALUE);
        check(sweep.result() < 16, "A root-world hull sweep sees a different Sable sublevel");
        var rise = SubLevelParticleOcclusion.beginDepartureBoundsBlockingDistanceScan(level, null,
                new Vec3(0, 130, 0), new Vec3(0, 1, 0), 8, hull, true, Set.of(), true, 0);
        rise.advance(Integer.MAX_VALUE, Long.MAX_VALUE);
        check(rise.result() >= 8, "A blocked forward route retains a clear vertical escape");
        BlockPos nozzlePos = centre.relative(Direction.NORTH);
        level.setBlock(nozzlePos, CTBlocks.RCS_THRUSTER.get().defaultBlockState(), 3);
        var nozzle = (RcsThrusterBlockEntity)level.getBlockEntity(nozzlePos);
        check(nozzle != null, "The native sublevel contains a registered RCS block entity");
        nozzle.setSpeed(256); nozzle.setControllerThrottle(Direction.NORTH, "checks", 1F);
        var network = new KineticNetwork();
        network.members.put(nozzle, nozzle.calculateStressApplied());
        check(Math.abs(network.calculateStress() - 32) < 1.0E-6D && network.members.containsKey(nozzle),
                "Nonblocking kinetic validation preserves live Sable RCS members");
    }

    private static void rcs(ServerLevel level) throws Exception{
        BlockPos pos = new BlockPos(2, 140, 2);
        level.setBlock(pos, CTBlocks.RCS_THRUSTER.get().defaultBlockState(), 3);
        var rcs = new TrackedRcs(pos, level.getBlockState(pos));
        rcs.setLevel(level); level.setBlockEntity(rcs); rcs.initialize();
        rcs.setSpeed(256);
        rcs.setFrequency(Direction.NORTH, new ItemStack(Items.STICK), new ItemStack(Items.PAPER));
        Method throttle = RcsThrusterBlockEntity.class.getDeclaredMethod("setRedstoneThrottle", Direction.class, float.class);
        throttle.setAccessible(true);
        rcs.network = 123L;
        throttle.invoke(rcs, Direction.NORTH, 1F);
        List<Component> goggles = new ArrayList<>();
        rcs.addToGoggleTooltip(goggles, false);
        check(goggles.stream().filter(line -> line.getString().contains("SU")).count() == 4,
                "Goggles display stress for every face without requiring Shift");
        check(goggles.stream().anyMatch(line -> line.getString().contains("32.00 SU")), "A full-power face displays its actual stress demand");
        var previous = CTConfigs.SERVER.rcsThrusterMaxSuPerNozzle.get();
        CTConfigs.SERVER.rcsThrusterMaxSuPerNozzle.set(47.5D);
        try{
            List<Component> tooltip = new ArrayList<>();
            // Create's description renderer is client-only; keep the actual item header with a description callback
            Item item = FixtureItems.tooltip;
            item.appendHoverText(new ItemStack(CTItems.RCS_THRUSTER.get()), Item.TooltipContext.of(level), tooltip, TooltipFlag.NORMAL);
            var content = tooltip.getFirst().getContents();
            check(content instanceof TranslatableContents text && text.getKey().equals("createthrusters.rcs_thruster.tooltip.stress")
                    && text.getArgs()[0].equals("47.5") && tooltip.get(1).getString().equals("Hold [Shift] for summary"),
                    "The configured per-nozzle maximum precedes the description callback");
        }finally{ CTConfigs.SERVER.rcsThrusterMaxSuPerNozzle.set(previous); }
        int before = rcs.updates;
        rcs.invalidate();
        check(rcs.updates == before, "Receiver teardown cannot recalculate kinetic stress during chunk unload");
        throttle.invoke(rcs, Direction.NORTH, 0.5F);
        check(rcs.updates == before, "Late redstone callbacks cannot refresh an invalidated kinetic network");
        rcs.network = null;
    }

    private static void unloadedNetwork(ServerLevel level){
        BlockPos pos = new BlockPos(100000, 100, 100000);
        check(LoadedBlockEntities.get(level, pos) == null, "The stress lookup fixture starts in an unloaded chunk");
        var rcs = new RcsThrusterBlockEntity(pos, CTBlocks.RCS_THRUSTER.get().defaultBlockState());
        rcs.setLevel(level); rcs.setSpeed(256);
        var network = new KineticNetwork();
        network.members.put(rcs, 1F);
        check(network.calculateStress() == 0 && network.members.isEmpty(), "Unavailable kinetic members are pruned without a blocking block-entity request");
        check(level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null,
                "Kinetic validation does not load a missing chunk");
    }

    private static final class TrackedRcs extends RcsThrusterBlockEntity{
        private int updates;
        private final KineticNetwork tracked = new KineticNetwork(){
            @Override public void updateStressFor(KineticBlockEntity entity, float stress){ updates++; }
        };
        private TrackedRcs(BlockPos pos, BlockState state){ super(pos, state); }
        @Override public KineticNetwork getOrCreateNetwork(){ return tracked; }
    }

    private static void check(boolean passed, String message){ if(!passed) throw new AssertionError(message); checks++; }
}

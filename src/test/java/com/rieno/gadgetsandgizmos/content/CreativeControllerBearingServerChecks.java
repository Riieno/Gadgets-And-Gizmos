package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.acc.AccComputeBudget;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphNodeFactory;
import com.rieno.gadgetsandgizmos.lib.control.ComputeBudget;
import com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking;
import com.rieno.gadgetsandgizmos.lib.kinetics.KineticAngleHelper;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.rieno.gadgetsandgizmos.registry.CTItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.lang.reflect.Method;
import java.util.List;

// Exercise the registered creative controller and bearing speed paths in an isolated server
@EventBusSubscriber(modid = "createthrusters")
public final class CreativeControllerBearingServerChecks{
    private static int checks;

    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(!Boolean.getBoolean("createthrusters.creativeControllerBearingChecks")) return;
        try{
            controllers(event.getServer().overworld());
            bearings(event.getServer().overworld());
            com.mojang.logging.LogUtils.getLogger().info("CREATIVE CONTROLLER BEARING CHECKS PASSED: {} assertions", checks);
        }catch(Throwable error){
            com.mojang.logging.LogUtils.getLogger().error("CREATIVE CONTROLLER BEARING CHECKS FAILED", error);
        }finally{
            event.getServer().halt(false);
        }
    }

    private static void controllers(ServerLevel level) throws Exception{
        var server = level.getServer();
        BlockPos normalPos = new BlockPos(0, 80, 0), creativePos = new BlockPos(3, 80, 0);
        level.setBlock(normalPos, CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(creativePos, CTBlocks.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState(), 3);
        var normal = (AdvancedContraptionControllerBlockEntity)level.getBlockEntity(normalPos);
        var creative = (AdvancedContraptionControllerBlockEntity)level.getBlockEntity(creativePos);
        check(creative.getType() == normal.getType() && creative.getType().isValid(creative.getBlockState()), "Both blocks use a valid ACC entity type");
        check(creative.getBlockState().getBlock().asItem() == CTItems.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER.get(), "The creative block has its own registered item");
        check(AccComputeBudget.requirements().equals(new ComputeBudget.Requirements(true, true, true)), "Server requirements remain enabled");
        check(AccComputeBudget.requirements(normal).any() && !AccComputeBudget.requirements(creative).any(), "Only the creative block overrides requirements");
        check(ComputeBudget.requirements(new Object(), AccComputeBudget.requirements()).equals(AccComputeBudget.requirements()), "Ordinary API consumers retain server requirements");
        normal.getComputeBudget().refresh(server); creative.getComputeBudget().refresh(server);
        check(!normal.getComputeBudget().cpuAllows(Long.MAX_VALUE) && creative.getComputeBudget().cpuAllows(Long.MAX_VALUE), "Creative execution bypasses CPU capacity");
        var graph = new AdvancedGraphDocument();
        for(int idx = 0; idx < 100; idx++) graph.nodes().add(new AdvancedGraphDocument.Node("node_" + idx, "variable_get", "Value", idx, 0,
                AdvancedGraphNodeFactory.createDefaultData("variable_get", null)));
        var empty = new AdvancedGraphDocument();
        check(!normal.getComputeBudget().ramAllows(empty, graph) && creative.getComputeBudget().ramAllows(empty, graph), "Creative graphs bypass RAM capacity");
        check(!normal.getComputeBudget().storageAllows(empty, graph) && creative.getComputeBudget().storageAllows(empty, graph), "Creative graphs bypass SSD capacity");
        check(creative.missingComputeUpgrades().isEmpty(), "Creative ACC reports no missing hardware");
        check(creative.saveDraft(graph, creative.getDraftGraph().revision()), "The normal graph editor saves a creative graph beyond built-in hardware capacity");
        var report = creative.getComputeBudget().liveReport().toTag();
        check(!report.getBoolean("RequiresCpu") && !report.getBoolean("RequiresRam") && !report.getBoolean("RequiresSsd"), "Editor synchronization carries the exemption");
        var module = new ComputeModuleBlockEntity(creativePos.above(), CTBlocks.COMPUTE_MODULE.get().defaultBlockState());
        com.rieno.gadgetsandgizmos.lib.control.ComputeResourcePool.publish(server, creative, List.of(module),
                new ComputeBudget.Resources(100_000_000L, 1_000_000_000L, 1_000_000L), ComputeBudget.Resources.ZERO);
        creative.getComputeBudget().refresh(server);
        check(com.rieno.gadgetsandgizmos.lib.control.ComputeResourcePool.usage(server, List.of(module)).consumers() == 0,
                "Creative compute demand cannot consume shared hardware capacity");
        module.thermalState().synchronize(103, true);
        check(ComputeOverclocking.cpuAllows(List.of(module), creative.getComputeBudget().report(), Long.MAX_VALUE), "Shutdown hardware cannot block an exempt device");
        check(!ComputeOverclocking.cpuAllows(List.of(module), normal.getComputeBudget().report(), 1), "Ordinary devices retain hardware shutdown behavior");
        var saved = creative.saveWithFullMetadata(level.registryAccess());
        creative.loadWithComponents(saved, level.registryAccess()); creative.getComputeBudget().refresh(server);
        check(!creative.getComputeBudget().report().required().any(), "Reloading preserves creative requirements from the block type");
        ItemStack drop = creative.prepareControllerDrop();
        check(drop.is(CTItems.CREATIVE_ADVANCED_CONTRAPTION_CONTROLLER.get()), "A programmed creative ACC drops the creative item");
        BlockPos mount = creativePos.offset(3, 0, 0);
        level.setBlock(mount, CTBlocks.SHIP_CONTROL_MODULE.get().defaultBlockState(), 3);
        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(6.5, 82, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, drop);
        var hit = new BlockHitResult(mount.getCenter().add(0, .5, 0), Direction.UP, mount, false);
        check(drop.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "The creative ACC item mounts on an SCM");
        var mounted = (AdvancedContraptionControllerBlockEntity)level.getBlockEntity(mount);
        mounted.initialize(); mounted.getComputeBudget().refresh(server);
        check(mounted.isMountedOnShipControlModule() && !mounted.getComputeBudget().report().required().any(), "Embedded SCM controllers retain the creative exemption");
        check(mounted.getDraftGraph().nodes().size() == 100, "The creative item preserves the normal programmed graph");
        check(AccComputeBudget.requirements(normal).equals(new ComputeBudget.Requirements(true, true, true)), "Creative placement never disables ordinary requirements");
        for(BlockPos pos : List.of(normalPos, creativePos, mount)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    private static void bearings(ServerLevel level) throws Exception{
        BlockPos thrusterPos = new BlockPos(0, 84, 0), aileronPos = new BlockPos(3, 84, 0);
        level.setBlock(thrusterPos, CTBlocks.THRUSTER_BEARING.get().defaultBlockState(), 3);
        level.setBlock(aileronPos, CTBlocks.AILERON_BEARING.get().defaultBlockState(), 3);
        var thruster = (ThrusterBearingBlockEntity)level.getBlockEntity(thrusterPos);
        var aileron = (AileronBearingBlockEntity)level.getBlockEntity(aileronPos);
        Method thrusterStep = method(ThrusterBearingBlockEntity.class, "getAvailableAngularStep");
        Method aileronStep = method(AileronBearingBlockEntity.class, "getSignedAngularStep");
        Method toward = method(ThrusterBearingBlockEntity.class, "moveTowardTarget", double.class, double.class);
        for(float rpm : new float[]{0, 8, 64, 256, 512, 1024, -1024}){
            thruster.getExtraKinetics().setSpeed(rpm); aileron.setSpeed(rpm);
            close(((Number)thrusterStep.invoke(thruster)).doubleValue(), Math.abs(rpm * .3D), "Thruster cog speed " + rpm);
            close(((Number)aileronStep.invoke(aileron)).doubleValue(), rpm * .3D, "Aileron shaft speed " + rpm);
            close(KineticAngleHelper.rotationStepDegrees(rpm), rpm * .3D, "Library RPM conversion " + rpm);
        }
        thruster.getExtraKinetics().setSpeed(10);
        close(((Number)toward.invoke(thruster, 0D, 30D)).doubleValue(), 3D, "Target motion uses all input speed without smoothing attenuation");
        thruster.getExtraKinetics().setSpeed(1024);
        close(((Number)toward.invoke(thruster, 0D, 30D)).doubleValue(), 30D, "Fast target motion stops exactly at its destination");
        thruster.getExtraKinetics().setSpeed(0);
        close(((Number)toward.invoke(thruster, 0D, 30D)).doubleValue(), 0D, "Stopped shafts do not move targeted heads");
        for(var mode : ThrusterBearingBlockEntity.ControlMode.values()){
            thruster.setControlMode(mode); thruster.getExtraKinetics().setSpeed(1024);
            close(((Number)thrusterStep.invoke(thruster)).doubleValue(), 307.2D, "Thruster mode " + mode + " retains uncapped speed");
        }
        for(var mode : AileronBearingBlockEntity.ControlMode.values()){
            aileron.setControlMode(mode); aileron.setSpeed(1024);
            close(((Number)aileronStep.invoke(aileron)).doubleValue(), 307.2D, "Aileron mode " + mode + " retains uncapped speed");
        }
        aileron.initialize();
        aileron.setControlMode(AileronBearingBlockEntity.ControlMode.SERVO);
        aileron.setHeadMode(AileronBearingBlockEntity.HeadMode.OPPOSED);
        aileron.setSpeed(0);
        check(aileron.acceptSmartGearboxServoAngleDegrees(30D, null), "Aileron accepts a held physical servo angle");
        method(AileronBearingBlockEntity.class, "updateTargetsAndAngles").invoke(aileron);
        close(aileron.getHeadAngle(com.rieno.gadgetsandgizmos.lib.kinetics.BearingHead.PRIMARY), 30D, "Aileron servo follows the physical shaft angle without a second speed limit");
        close(aileron.getHeadAngle(com.rieno.gadgetsandgizmos.lib.kinetics.BearingHead.SECONDARY), -30D, "The opposed head follows the same physical servo step");
        for(BlockPos pos : List.of(thrusterPos, aileronPos)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    private static Method method(Class<?> type, String name, Class<?>... args) throws Exception{
        Method method = type.getDeclaredMethod(name, args); method.setAccessible(true); return method;
    }
    private static void close(double actual, double expected, String message){ check(Math.abs(actual - expected) < .0001D, message + ": " + actual); }
    private static void check(boolean value, String message){ if(!value) throw new AssertionError(message); checks++; }
}

package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.acc.AccComputeBudget;
import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument;
import com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphNodeFactory;
import com.rieno.gadgetsandgizmos.lib.scm.ScmBuiltinControlModes;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.rieno.gadgetsandgizmos.registry.CTFeatureToggles;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// Verify fresh placement independently of retained item programs on a real Sable hull
@EventBusSubscriber(modid = "createthrusters")
public final class ConfigPlacementServerChecks{
    private static int checks;
    private static final List<ServerSubLevel> bodies = new ArrayList<>();

    @SubscribeEvent public static void started(ServerStartedEvent event){
        if(!Boolean.getBoolean("createthrusters.configPlacementChecks")) return;
        try{
            defaults();
            placement(event.getServer().overworld());
            com.mojang.logging.LogUtils.getLogger().info("CONFIG PLACEMENT SERVER CHECKS PASSED: {} assertions", checks);
        }catch(Throwable error){
            com.mojang.logging.LogUtils.getLogger().error("CONFIG PLACEMENT SERVER CHECKS FAILED", error);
        }finally{
            var container = SubLevelContainer.getContainer(event.getServer().overworld());
            for(var body : bodies) container.removeSubLevel(body, SubLevelRemovalReason.REMOVED);
            container.processSubLevelRemovals();
            bodies.clear();
            event.getServer().halt(false);
        }
    }

    private static void defaults(){
        check(CTConfigs.COMMON.computeModuleTopBlockDisplay.get(), "Compute Module top display is enabled in a fresh config");
        check(CTConfigs.SERVER.moduleOverclocking.get(), "Module overclocking is enabled in a fresh config");
        var required = AccComputeBudget.requirements();
        check(required.cpu() && required.ram() && required.ssd(), "The live ACC budget requires CPU, RAM and SSD hardware by default");
        check(CTFeatureToggles.itemDefaults().get("cpu_upgrades") && CTFeatureToggles.itemDefaults().get("ram_upgrades"),
                "CPU and RAM upgrade items are available by default");
        check(!CTConfigs.COMMON_SPEC.getValues().contains("common.advanced_controller.enableIk"), "The IK config option is absent");
        check(!ScmBuiltinControlModes.isIkEnabled(), "Removing the IK option preserves its disabled default");
        check(!CTConfigs.CLIENT_SPEC.getValues().contains("client.showDetailedGoggleTooltips"), "The legacy goggles config option is absent");
        check(!CTConfigs.CLIENT_SPEC.getValues().contains("client.clawMarkerRenderMode"), "The claw marker mode config option is absent");
    }

    private static void placement(ServerLevel level){
        var pose = new Pose3d();
        pose.position().set(0, 140, 0);
        var body = (ServerSubLevel)SubLevelContainer.getContainer(level).allocateNewSubLevel(pose);
        bodies.add(body);
        BlockPos pos = body.getPlot().getCenterBlock();
        body.getPlot().newEmptyChunk(new net.minecraft.world.level.ChunkPos(pos));
        body.logicalPose().rotationPoint().set(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        var graph = new AdvancedGraphDocument();
        graph.nodes().add(new AdvancedGraphDocument.Node("retained_node", "variable_get", "Retained graph", 0, 0,
                AdvancedGraphNodeFactory.createDefaultData("variable_get", null)));
        CompoundTag data = new CompoundTag();
        UUID legacyScmId = UUID.randomUUID();
        data.putUUID("ScmPersistenceUuid", legacyScmId);
        data.put("AdvancedDraftGraph", graph.toTag());
        data.put("AdvancedActiveGraph", graph.toTag());
        var manifest = ControllerManifestStore.saveController("", "advanced_controller", level, pos,
                body.getUniqueId(), data, graph.toTag(), graph.toTag(), 0);
        check(manifest != null, "The hull has a retained controller manifest");
        check(ControllerManifestStore.loadController(manifest.id(), level) != null, "The retained manifest has a complete loadable controller payload");
        check(ControllerSqliteStore.saveScmPersistence(level, body.getUniqueId(), legacyScmId, manifest.id()),
                "A legacy ship-UUID recovery binding exists before placement");
        level.setBlock(pos, CTBlocks.SHIP_CONTROL_MODULE.get().defaultBlockState(), 3);
        body.getPlot().updateBoundingBox(); body.forceUpdateGlobalBounds();
        var fresh = place(level, pos, new ItemStack(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get()));
        check(fresh.isMountedOnShipControlModule(), "The fresh ACC is mounted on an SCM");
        check(fresh.controllerManifestId().isBlank(), "A new item has no inherited controller manifest identity");
        var legacy = ControllerSqliteStore.findScmPersistence(level, body.getUniqueId(), null);
        check(legacy != null && legacy.manifestId().equals(manifest.id()), "The old ship lookup would still find the retained graph");
        fresh.initialize();
        for(int tick = 0; tick < 3; tick++) fresh.tick();
        check(fresh.getDraftGraph().nodes().isEmpty() && fresh.getActiveGraph().nodes().isEmpty(),
                "Initialization and ticking cannot assign the old hull graph to a fresh ACC");
        check(fresh.restoreControllerManifest(manifest.id(), level.registryAccess()), "Explicit controller manifest restoration still works");
        check(hasRetainedNode(fresh), "The programmed controller contains its retained graph");
        ItemStack retained = fresh.prepareControllerDrop();
        check(!retained.isEmpty(), "The existing drop path produces a programmed ACC item");
        check(AdvancedGraphDocument.fromTag(ControllerItemData.readControllerData(retained, level)
                .getCompound("AdvancedDraftGraph")).nodes().stream().anyMatch(node -> node.id().equals("retained_node")),
                "The dropped item still resolves its original graph");
        check(fresh.restoreEmbeddedBlock(), "Removing the programmed ACC restores its SCM mount");
        var blank = place(level, pos, new ItemStack(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get()));
        blank.initialize(); blank.tick();
        check(blank.getDraftGraph().nodes().isEmpty(), "A second fresh ACC on the same UUID remains blank");
        check(blank.restoreEmbeddedBlock(), "The second ACC can be removed normally");
        var restored = place(level, pos, retained);
        restored.initialize(); restored.tick();
        check(hasRetainedNode(restored), "Placing the programmed dropped item still restores its graph");
        CompoundTag saved = restored.saveWithFullMetadata(level.registryAccess());
        restored.loadWithComponents(saved, level.registryAccess());
        check(hasRetainedNode(restored), "A placed controller reloads its own saved manifest normally");
    }

    private static AdvancedContraptionControllerBlockEntity place(ServerLevel level, BlockPos pos, ItemStack stack){
        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(0.5D, 142, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(pos.getCenter().add(0, 0.5D, 0), Direction.UP, pos, false);
        check(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "Registered ACC item placement succeeds");
        var entity = level.getBlockEntity(pos);
        check(entity instanceof AdvancedContraptionControllerBlockEntity, "Placement installs an ACC block entity");
        return (AdvancedContraptionControllerBlockEntity)entity;
    }

    private static boolean hasRetainedNode(AdvancedContraptionControllerBlockEntity controller){
        return controller.getDraftGraph().nodes().stream().anyMatch(node -> node.id().equals("retained_node"));
    }

    private static void check(boolean passed, String message){ if(!passed) throw new AssertionError(message); checks++; }
}

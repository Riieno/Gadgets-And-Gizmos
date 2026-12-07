package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.device.WirelessDevices;
import com.rieno.gadgetsandgizmos.lib.media.*;
import com.rieno.gadgetsandgizmos.lib.sound.WirelessSpeakerBlockEntity;
import com.rieno.gadgetsandgizmos.registry.*;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.*;

@EventBusSubscriber(modid = "createthrusters")
public final class WirelessFeatureServerChecks{
    private static int checks, tick;
    private static ServerLevel level;
    private static final BlockPos GEARBOX = new BlockPos(8, 80, 8);
    private static float forward, splitForward;
    @SubscribeEvent public static void started(ServerStartedEvent evt){
        if(!Boolean.getBoolean("gadgetsngizmos.wirelessFeatureChecks")) return;
        try{
            level = evt.getServer().overworld(); level.setChunkForced(0, 0, true);
            speakerChecks();
            portableDisplayChecks();
            level.setBlockAndUpdate(GEARBOX, CTBlocks.BIDIRECTIONAL_GEARBOX.get().defaultBlockState().setValue(BiDirectionalGearboxBlock.AXIS, Direction.Axis.Y));
            ((BiDirectionalGearboxBlockEntity)level.getBlockEntity(GEARBOX)).setOperationMode("passthrough");
            for(int offset = 1; offset <= 2; offset++) level.setBlockAndUpdate(GEARBOX.south(offset), AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.Z));
            level.setBlockAndUpdate(GEARBOX.east(), AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.X));
            level.setBlockAndUpdate(GEARBOX.north(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(DirectionalKineticBlock.FACING, Direction.SOUTH));
        }catch(Throwable failure){ fail(failure); }
    }
    private static void speakerChecks(){
        var player = FakePlayerFactory.getMinecraft(level);
        BlockPos tabletPos = new BlockPos(3, 80, 3), speakerPos = tabletPos.east(2);
        level.setBlockAndUpdate(tabletPos, CTBlocks.DIAGNOSTIC_TABLET.get().defaultBlockState());
        var tablet = (DiagnosticTabletBlockEntity)level.getBlockEntity(tabletPos);
        var stack = new ItemStack(CTItems.SPEAKER.get()); player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        CTBlocks.DIAGNOSTIC_TABLET.get().useItemOn(stack, tablet.getBlockState(), level, tabletPos, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(tabletPos.getCenter(), Direction.UP, tabletPos, false));
        UUID tabletId = tablet.state().tabletId(), speakerId = WirelessSpeakerBlockEntity.itemId(stack);
        var devices = WirelessDevices.get(level.getServer());
        check(tabletId != null && speakerId != null && devices.device(speakerId).tabletId().equals(tabletId), "Using a speaker on a placed tablet stores their stable identities");
        level.setBlockAndUpdate(speakerPos, CTBlocks.SPEAKER.get().defaultBlockState());
        CTBlocks.SPEAKER.get().setPlacedBy(level, speakerPos, level.getBlockState(speakerPos), player, stack);
        var speaker = (SpeakerBlockEntity)level.getBlockEntity(speakerPos); speaker.tick();
        var tabletModel = CTBlocks.DIAGNOSTIC_TABLET.get();
        for(Direction facing : Direction.values()){
            var speakerState = CTBlocks.SPEAKER.get().defaultBlockState().setValue(SpeakerBlock.FACING, facing);
            var tabletState = tabletModel.defaultBlockState().setValue(DiagnosticTabletBlock.FACING, facing);
            for(int rotation = 0; rotation < DiagnosticTabletView.values().length; rotation++){
                check(speakerState.getValue(DiagnosticTabletBlock.VIEW) == tabletState.getValue(DiagnosticTabletBlock.VIEW), "Speaker wrenching follows the tablet model cycle");
                check(!net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(speakerState.getShape(level, speakerPos), tabletState.getShape(level, tabletPos), net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME),
                        "Speaker selection and collision match the tablet's current pose");
                speakerState = CTBlocks.SPEAKER.get().getRotatedBlockState(speakerState, Direction.UP);
                tabletState = tabletModel.getRotatedBlockState(tabletState, Direction.UP);
            }
            check(speakerState.getValue(SpeakerBlock.FACING) == facing && speakerState.getValue(DiagnosticTabletBlock.VIEW) == DiagnosticTabletView.FLAT,
                    "A complete speaker wrench cycle restores the flat pose without changing its mounting face");
        }
        check(speaker.deviceId().equals(speakerId) && devices.loaded(speakerId) == speaker, "Placing a bound speaker retains its ID and publishes a loaded endpoint");
        var state = new MediaPlaybackState(ResourceLocation.withDefaultNamespace("music_disc_13"), true, 10, level.getGameTime(), 200, 17);
        WirelessMedia.observe(level.getServer(), tabletId, state); speaker.tick();
        check(speaker.getUpdateTag(level.registryAccess()).getCompound("Media").getBoolean("Playing"), "Tablet playback reaches its bound speaker timeline");
        var update = speaker.getUpdateTag(level.registryAccess());
        check(update.hasUUID("MediaSourceId") && update.getUUID("MediaSourceId").equals(tabletId), "A speaker publishes the tablet's playback identity instead of a separate stream");
        check(MediaPlaybackState.fromTag(update.getCompound("Media")).equals(state), "A speaker preserves its source's revision, start tick and seek position");
        var paused = state.paused(level.getGameTime() + 2);
        WirelessMedia.observe(level.getServer(), tabletId, paused); speaker.tick();
        check(MediaPlaybackState.fromTag(speaker.getUpdateTag(level.registryAccess()).getCompound("Media")).equals(paused), "Pausing keeps the same source timeline on bound speakers");
        var drops = Block.getDrops(speaker.getBlockState(), level, speakerPos, speaker, player, ItemStack.EMPTY);
        check(drops.size() == 1 && speakerId.equals(WirelessSpeakerBlockEntity.itemId(drops.getFirst())), "Breaking a speaker preserves its ID in the dropped item");
        level.removeBlock(speakerPos, false); BlockPos moved = speakerPos.south(2);
        level.setBlockAndUpdate(moved, CTBlocks.SPEAKER.get().defaultBlockState());
        CTBlocks.SPEAKER.get().setPlacedBy(level, moved, level.getBlockState(moved), player, drops.getFirst());
        speaker = (SpeakerBlockEntity)level.getBlockEntity(moved); speaker.tick();
        check(speaker.deviceId().equals(speakerId) && devices.device(speakerId).tabletId().equals(tabletId), "Moving the speaker preserves its tablet binding");
        boolean cc = net.neoforged.fml.ModList.get().isLoaded("computercraft");
        check((speaker.peripheral() != null) == cc, "Speaker peripheral is available exactly when CC:Tweaked is installed");
        if(cc){
            try{
                var capability = (net.neoforged.neoforge.capabilities.BlockCapability<Object, Direction>)Class.forName("dan200.computercraft.api.peripheral.PeripheralCapability").getMethod("get").invoke(null);
                check(level.getCapability(capability, moved, Direction.UP) == speaker.peripheral(), "The placed speaker exposes its native peripheral through CC's capability");
                var terminalType = Class.forName("dan200.computercraft.core.terminal.Terminal");
                var nativeTerminal = terminalType.getConstructor(int.class, int.class, boolean.class).newInstance(0, 0, true);
                terminalType.getMethod("clearLine").invoke(nativeTerminal); terminalType.getMethod("resize", int.class, int.class).invoke(nativeTerminal, 0, 0);
                check(((Number)terminalType.getMethod("getWidth").invoke(nativeTerminal)).intValue() == 0, "Native zero-sized CC terminals can clear and resize without custom colour mixins");
            }catch(ReflectiveOperationException failure){ throw new AssertionError("Native CC speaker/terminal checks failed", failure); }
        }
        player.setShiftKeyDown(true); player.setItemInHand(InteractionHand.MAIN_HAND, drops.getFirst());
        ((SpeakerItem)CTItems.SPEAKER.get()).use(level, player, InteractionHand.MAIN_HAND); player.setShiftKeyDown(false);
        check(devices.device(speakerId) == null, "Sneak-use in air removes the speaker's binding");
        speaker.tick();
        check(!speaker.getUpdateTag(level.registryAccess()).hasUUID("MediaSourceId"), "Unbinding clears the speaker's playback identity");
        var offhand = new ItemStack(CTItems.DIAGNOSTIC_TABLET.get()); UUID nextTablet = DiagnosticTabletData.ensureTabletId(offhand);
        player.setItemInHand(InteractionHand.OFF_HAND, offhand);
        CTBlocks.SPEAKER.get().setPlacedBy(level, moved, level.getBlockState(moved), player, drops.getFirst());
        check(devices.device(speakerId).tabletId().equals(nextTablet), "Offhand tablet placement automatically rebinds the speaker");
        var nextState = new MediaPlaybackState(state.discId(), true, 0, level.getGameTime(), 200, 1);
        WirelessMedia.observe(level.getServer(), nextTablet, nextState); speaker.tick();
        update = speaker.getUpdateTag(level.registryAccess());
        check(update.getUUID("MediaSourceId").equals(nextTablet) && MediaPlaybackState.fromTag(update.getCompound("Media")).equals(nextState),
                "Rebinding switches playback identity even when the new tablet has an older revision");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    }
    private static void portableDisplayChecks() throws Exception{
        var graph = new com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument();
        for(String type : List.of("acc_display_widget", "acc_display_graph", "acc_display_plotter", "acc_display_external", "acc_display_compute_module_stats")){
            var data = com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphNodeFactory.createDefaultData(type, null);
            graph.nodes().add(new com.rieno.gadgetsandgizmos.content.advanced.AdvancedGraphDocument.Node(type, type, "", 0, 0, data));
        }
        var widget = graph.nodes().getFirst();
        widget.data().putInt("WidgetWidth", 320); widget.data().putInt("WidgetHeight", 180);
        var elements = new net.minecraft.nbt.ListTag();
        var label = new net.minecraft.nbt.CompoundTag(); label.putString("Type", "text"); label.putString("Text", "Portable widget test");
        label.putInt("X", 20); label.putInt("Y", 20); label.putInt("W", 200); label.putInt("H", 30); elements.add(label);
        var button = new net.minecraft.nbt.CompoundTag(); button.putString("Type", "button"); button.putString("InteractionId", "test_button");
        button.putInt("X", 20); button.putInt("Y", 70); button.putInt("W", 100); button.putInt("H", 30); elements.add(button);
        widget.data().put("WidgetElements", elements);
        var graphTag = graph.toTag();
        int[] interactions = {0};
        var block = new AdvancedContraptionControllerBlockEntity(BlockPos.ZERO, CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().defaultBlockState()); block.setLevel(level);
        var source = (com.rieno.gadgetsandgizmos.lib.control.ControlComputer)java.lang.reflect.Proxy.newProxyInstance(
                WirelessFeatureServerChecks.class.getClassLoader(), new Class<?>[]{com.rieno.gadgetsandgizmos.lib.control.ControlComputer.class}, (proxy, method, args) -> switch(method.getName()){
                    case "getLevel" -> level;
                    case "getBlockPos" -> BlockPos.ZERO;
                    case "controlBlockEntity" -> block;
                    case "controlGraph" -> graphTag;
                    case "controlPresentationNodes" -> graphTag.getList("Nodes", net.minecraft.nbt.Tag.TAG_COMPOUND);
                    case "controlInputs", "controlOutputs", "getAccDisplayExecutionPulsesSnapshot", "computeClusterStatistics" -> Map.of();
                    case "getActiveGraphRevision" -> 1;
                    case "handleHudButtonInteraction" -> { interactions[0]++; yield true; }
                    default -> method.getReturnType() == boolean.class ? false : method.getReturnType() == long.class ? 0L
                            : method.getReturnType() == int.class ? 0 : null;
                });
        for(var node : graph.nodes()){
            var frame = AccDisplayBlockEntity.portableFrame(source, node.id(), 320, 180);
            var content = frame.getCompound("Content");
            check(!content.isEmpty() && content.getString(com.rieno.gadgetsandgizmos.lib.display.DisplayFrameEnvelope.PREVIEW_NODE_KEY).equals(node.id()),
                    "Portable display frames retain the selected output identity: " + node.type());
            var display = new AccDisplayBlockEntity(BlockPos.ZERO, CTBlocks.ACC_DISPLAY.get().defaultBlockState());
            var field = AccDisplayBlockEntity.class.getDeclaredField("displayFrame"); field.setAccessible(true); field.set(display, content);
            check(display.targetsThisDisplay(node), "A detached client preview accepts its selected node's saved physical target");
            if(node == widget){
                check(!content.contains("ContentNode") && content.getString("Mode").equals("widgets"), "Widget previews avoid an extra content transform");
                check(display.widgetNodes().size() == 1 && display.widgetNodes().getFirst().data().getList("WidgetElements", net.minecraft.nbt.Tag.TAG_COMPOUND).size() == 2,
                        "Widget layouts reach the detached preview intact");
                check(display.contentLayout().width() == display.surfacePixelWidth() && display.contentLayout().scale() == 1,
                        "Widget previews keep a full-sized canvas");
                check(!display.targetsThisDisplay(graph.nodes().get(1)), "An output preview excludes other graph outputs");
                check(AccDisplayBlockEntity.portableInput(source, FakePlayerFactory.getMinecraft(level), node.id(), "click", 70 / 320.0, 85 / 180.0, 0)
                        && interactions[0] == 1, "Portable widget clicks reach the controller without a physical ACC Display");
            }else if(node.type().equals("acc_display_graph") || node.type().equals("acc_display_plotter")){
                check(content.contains("Graph") && content.getString("ContentNode").equals(node.id()), "Graph and plot previews retain their graph and authored content layout");
            }
        }
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post evt){
        if(level == null) return;
        try{
            var gearbox = (BiDirectionalGearboxBlockEntity)level.getBlockEntity(GEARBOX);
            tick++;
            if(tick == 2){ var motor = (CreativeMotorBlockEntity)level.getBlockEntity(GEARBOX.north()); motor.generatedSpeed.setValue(64); motor.updateGeneratedRotation(); }
            if(tick == 12){
                forward = ((KineticBlockEntity)level.getBlockEntity(GEARBOX.south(2))).getSpeed();
                check(Math.abs(forward) > 0, "The passthrough gearbox initially drives the connected output chain");
                gearbox.toggleFaceOutputInverted(Direction.SOUTH);
            }
            if(tick == 24){
                float speed = ((KineticBlockEntity)level.getBlockEntity(GEARBOX.south(2))).getSpeed();
                check(Math.abs(speed + forward) < .001, "Changing a passthrough face reverses downstream connected blocks");
                gearbox.toggleFaceOutputInverted(Direction.SOUTH);
            }
            if(tick == 36){
                check(Math.abs(((KineticBlockEntity)level.getBlockEntity(GEARBOX.south(2))).getSpeed() - forward) < .001, "Toggling the face back restores the downstream direction");
                gearbox.setOperationMode("passthrough_split");
            }
            if(tick == 48){
                splitForward = ((KineticBlockEntity)level.getBlockEntity(GEARBOX.east())).getSpeed();
                check(Math.abs(splitForward) > 0, "Split passthrough drives its perpendicular output");
                gearbox.toggleFaceOutputInverted(Direction.EAST);
            }
            if(tick == 60){
                check(Math.abs(((KineticBlockEntity)level.getBlockEntity(GEARBOX.east())).getSpeed() + splitForward) < .001, "Changing a split passthrough face reverses its connected output");
                com.mojang.logging.LogUtils.getLogger().info("WIRELESS FEATURE SERVER CHECKS PASSED: {} assertions", checks);
                level = null; evt.getServer().halt(false);
            }
        }catch(Throwable failure){ fail(failure); }
    }
    private static void fail(Throwable failure){
        com.mojang.logging.LogUtils.getLogger().error("WIRELESS FEATURE SERVER CHECKS FAILED", failure);
        var server = level == null ? null : level.getServer(); level = null; if(server != null) server.halt(false);
    }
    private static void check(boolean passed, String message){ if(!passed) throw new AssertionError(message); checks++; }
}

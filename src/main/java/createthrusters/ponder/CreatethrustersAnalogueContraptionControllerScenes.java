package createthrusters.ponder;

import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.resources.ResourceLocation;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.registration.StoryBoardEntry;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.api.registration.SharedTextRegistrationHelper;
import net.createmod.ponder.api.registration.IndexExclusionHelper;
import net.minecraft.core.registries.BuiltInRegistries;

public final class CreatethrustersAnalogueContraptionControllerScenes {
    private CreatethrustersAnalogueContraptionControllerScenes() {
    }

    public static void analogue_contraption_controller_channels(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        Selection layer_0 = util.select().layer(0);
        Selection group1 = util.select().position(2, 1, 3).copy().add(util.select().position(1, 1, 5)).add(util.select().position(2, 1, 5));
        Selection pos_2_1_5 = util.select().position(2, 1, 5);
        Selection pos_1_1_2 = util.select().position(1, 1, 2);
        Selection group2 = util.select().position(3, 1, 0).copy().add(util.select().position(3, 1, 1)).add(util.select().position(4, 1, 3)).add(util.select().position(3, 2, 1));
        Selection pos_1_1_5 = util.select().position(1, 1, 5);
        Selection pos_4_1_5 = util.select().position(4, 1, 5);
        scene.configureBasePlate(0, 0, 5);
        scene.title("i_createthrusters_analogue_contraption_controller_9e07b789", "Controller Channels");
        scene.world().showSection(layer_0, Direction.UP);
        scene.idle(5);
        scene.world().showSection(group1, Direction.DOWN);
        scene.idle(8);
        scene.world().modifyBlock(new BlockPos(2, 1, 5), s -> modifyBlockState(s, "facing", "west"), false);
        scene.overlay().showText(120)
                .text("The Sable Contraption Controller provides 13 key-bound channels with wireless redstone output.")
                .pointAt(new Vec3(2.5, 2, 3.5))
                .placeNearTarget()
                .colored(PonderPalette.WHITE)
                .attachKeyFrame()
                ;
        scene.idle(180);
        scene.overlay().showText(120)
                .text("Assign a Redstone Link frequency to broadcast one channel to its wireless receiver.")
                .pointAt(new Vec3(1.5, 2, 5.5))
                .placeNearTarget()
                .colored(PonderPalette.BLUE)
                ;
        scene.idle(180);
        scene.overlay().showText(120)
                .text("A Nixie Tube on the receiving side makes the channel's live signal easy to check.")
                .pointAt(new Vec3(2.5, 2, 5.5))
                .placeNearTarget()
                .colored(PonderPalette.OUTPUT)
                ;
        scene.idle(180);
        scene.addKeyframe();
        scene.overlay().showControls(new Vec3(2.5, 1.5, 3), Pointing.RIGHT, 40)
                .rightClick()
                ;
        scene.overlay().showText(120)
                .text("Use the controller to bind keys for Pitch, Roll, Yaw, Throttle, and the other channels.")
                .pointAt(new Vec3(2.5, 1.5, 3))
                .placeNearTarget()
                .colored(PonderPalette.MEDIUM)
                ;
        scene.idle(180);
        scene.overlay().showText(120)
                .text("Ramp Mode raises the signal gradually while its key remains held.")
                .pointAt(new Vec3(2.5, 2, 5.5))
                .placeNearTarget()
                .colored(PonderPalette.GREEN)
                ;
        scene.effects().indicateRedstone(new BlockPos(2, 1, 5));
        // imported from createthrusters:analogue_contraption_controller|createthrusters|createthrusters:analogue_contraption_controller/contraption_controller_1|0: world.modifyBlockEntityNBT - replays the original mod's code in game and has no exported form
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:1}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:2}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:3}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:4}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:5}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:6}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:7}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:8}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:9}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:10}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:11}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:12}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:13}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:14}");
            }, false);
        scene.idle(2);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:15}");
            }, false);
        scene.idle(2);
        scene.idle(180);
        scene.addKeyframe();
        scene.overlay().showText(120)
                .text("Step Mode changes the signal by a fixed amount on every key press for precise adjustments.")
                .pointAt(new Vec3(2.5, 2, 5.5))
                .placeNearTarget()
                .colored(PonderPalette.BLUE)
                ;
        scene.effects().indicateRedstone(new BlockPos(2, 1, 5));
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:0}");
            }, false);
        scene.idle(6);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:5}");
            }, false);
        scene.idle(6);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:10}");
            }, false);
        scene.idle(6);
        scene.world().modifyBlockEntityNBT(pos_2_1_5, net.minecraft.world.level.block.entity.BlockEntity.class, tag -> {
                applySnbt(tag, "{RedstoneStrength:15}");
            }, false);
        scene.idle(6);
        scene.idle(180);
        scene.addKeyframe();
        scene.overlay().showText(120)
                .text("Latch Mode uses one press to enable the channel and the next to disable it.")
                .pointAt(new Vec3(2.5, 2, 5.5))
                .placeNearTarget()
                .colored(PonderPalette.MEDIUM)
                ;
        // imported from createthrusters:analogue_contraption_controller|createthrusters|createthrusters:analogue_contraption_controller/contraption_controller_1|0: world.modifyBlockEntityNBT - replays the original mod's code in game and has no exported form
        scene.idle(20);
        scene.idle(180);
        scene.addKeyframe();
        scene.world().showSection(pos_1_1_2, Direction.DOWN);
        scene.idle(8);
        scene.overlay().showText(120)
                .text("An input frequency can feed Joystick movement straight into a channel.")
                .pointAt(new Vec3(1.5, 2, 2.5))
                .placeNearTarget()
                .colored(PonderPalette.MEDIUM)
                ;
        scene.idle(180);
        scene.overlay().showText(120)
                .text("Input and output frequencies stay independent, preventing a signal from feeding back into itself.")
                .pointAt(new Vec3(2.5, 2, 3.5))
                .placeNearTarget()
                .colored(PonderPalette.WHITE)
                ;
        scene.idle(180);
        scene.addKeyframe();
        scene.world().showSection(group2, Direction.DOWN);
        scene.idle(10);
        scene.rotateCameraY(-90.0f);
        scene.overlay().showText(120)
                .text("Send a channel to a Servo Bearing frequency to steer it from the controller.")
                .pointAt(new Vec3(3.5, 2, 1.5))
                .placeNearTarget()
                .colored(PonderPalette.GREEN)
                ;
        scene.idle(180);
        scene.world().setKineticSpeed(group2, 64.0f);
        scene.effects().rotationSpeedIndicator(new BlockPos(3, 1, 0));
        scene.idle(20);
        scene.overlay().showText(120)
                .text("The bearing follows the Joystick signal and turns the mounted Thruster with it.")
                .pointAt(new Vec3(4.5, 2, 3.5))
                .placeNearTarget()
                .colored(PonderPalette.OUTPUT)
                ;
        scene.idle(15);
        scene.world().setKineticSpeed(group2, 0.0f);
        scene.idle(180);
        scene.addKeyframe();
        scene.rotateCameraY(90.0f);
        scene.world().setKineticSpeed(group2, 0.0f);
        scene.world().hideSection(group2, Direction.UP);
        scene.world().hideSection(pos_1_1_2, Direction.UP);
        scene.world().hideSection(pos_1_1_5, Direction.UP);
        scene.world().hideSection(pos_2_1_5, Direction.UP);
        scene.idle(10);
        scene.world().showSection(pos_4_1_5, Direction.DOWN);
        scene.idle(8);
        scene.overlay().showText(120)
                .text("Insert a Contraption Network Linker to bind blocks without wireless frequencies.")
                .pointAt(new Vec3(2.5, 2, 3.5))
                .placeNearTarget()
                .colored(PonderPalette.MEDIUM)
                .attachKeyFrame()
                ;
        scene.idle(180);
        scene.overlay().showText(120)
                .text("Use a redstone-controlled block with the Linker to add that block as a target.")
                .pointAt(new Vec3(4.5, 2, 5.5))
                .placeNearTarget()
                .colored(PonderPalette.BLUE)
                ;
        scene.idle(180);
        scene.effects().indicateRedstone(new BlockPos(4, 1, 5));
        scene.idle(10);
        scene.world().modifyBlock(new BlockPos(4, 1, 5), s -> modifyBlockState(s, "lit", "true"), false);
        scene.overlay().showText(120)
                .text("Any controller channel can then operate the bound block directly.")
                .pointAt(new Vec3(4.5, 2, 5.5))
                .placeNearTarget()
                .colored(PonderPalette.OUTPUT)
                ;
        scene.idle(180);
        scene.markAsFinished();
    }

    public static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(ResourceLocation.parse("createthrusters:analogue_contraption_controller")).addStoryBoard("analogue_contraption_controller_analogue_contraption_controller_channels", CreatethrustersAnalogueContraptionControllerScenes::analogue_contraption_controller_channels, entry -> entry
                .highlightTag(ResourceLocation.parse("create:redstone")));
    }

    public static void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
    }

    public static void registerSharedText(SharedTextRegistrationHelper helper) {
    }

    public static void indexExclusions(IndexExclusionHelper helper) {
    }

    private static net.minecraft.world.level.block.state.BlockState blockState(SceneBuilder scene, String spec) {
        try {
            return net.minecraft.commands.arguments.blocks.BlockStateParser
                    .parseForBlock(scene.world().getHolderLookupProvider()
                            .lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), spec, false)
                    .blockState();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        }
    }

    private static net.minecraft.world.level.block.state.BlockState modifyBlockState(net.minecraft.world.level.block.state.BlockState state, String property, String value) {
        net.minecraft.world.level.block.state.properties.Property<?> p =
                state.getBlock().getStateDefinition().getProperty(property);
        if (p == null) {
            return state;
        }
        return value == null || value.isEmpty() ? state.cycle(p) : setBlockProperty(state, p, value);
    }

    private static <T extends Comparable<T>> net.minecraft.world.level.block.state.BlockState setBlockProperty(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.state.properties.Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }

    private static net.minecraft.world.level.block.state.BlockState changeBlockKeepingProperties(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.state.BlockState target) {
        net.minecraft.world.level.block.state.BlockState out = target;
        for (net.minecraft.world.level.block.state.properties.Property<?> p : state.getProperties()) {
            if (out.hasProperty(p)) {
                out = copyBlockProperty(out, p, state);
            }
        }
        return out;
    }

    private static <T extends Comparable<T>> net.minecraft.world.level.block.state.BlockState copyBlockProperty(net.minecraft.world.level.block.state.BlockState out,
            net.minecraft.world.level.block.state.properties.Property<T> property, net.minecraft.world.level.block.state.BlockState from) {
        return out.setValue(property, from.getValue(property));
    }

    private static void applySnbt(net.minecraft.nbt.CompoundTag tag, String snbt) {
        if (snbt == null || snbt.isEmpty()) {
            return;
        }
        try {
            tag.merge(net.minecraft.nbt.TagParser.parseTag(snbt));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            // ignore an unparsable snbt blob
        }
    }
}

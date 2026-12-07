package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.client.sound.FollowingSoundInstance;
import com.rieno.gadgetsandgizmos.neoforge.client.GraphSoundClient;
import com.rieno.gadgetsandgizmos.neoforge.network.GraphSoundPayload;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

// Exercise packet-driven rendering and audio against an actual integrated client and server
@EventBusSubscriber(modid = "createthrusters", value = Dist.CLIENT)
public final class AccMountClientChecks{
    private static final BlockPos POS = new BlockPos(0, 80, 0);
    private static int ticks, phase;
    private static volatile Throwable failure;
    private static volatile boolean placed, changed, restored;
    private static CompletableFuture<Void> mesh;
    private static FollowingSoundInstance sound;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("gadgetsngizmos.accMountClientChecks")) return;
        var mc = Minecraft.getInstance();
        org.lwjgl.glfw.GLFW.glfwHideWindow(mc.getWindow().getWindow());
        try{
            if(failure != null) throw new AssertionError("Server action failed", failure);
            if(mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
            if(++ticks > 600) throw new AssertionError("Client mount checks timed out at phase " + phase);
            var server = mc.getSingleplayerServer();
            if(phase == 0){
                phase = 1;
                server.execute(() -> {
                    try{
                        var level = server.overworld();
                        var player = server.getPlayerList().getPlayers().getFirst();
                        player.teleportTo(.5, 81, 3);
                        level.setBlock(POS, CTBlocks.ACC_DISPLAY_SLAB.get().defaultBlockState()
                                .setValue(AccDisplayBlock.Y_ALIGNMENT, AccDisplayBlock.Alignment.NEGATIVE), 3);
                        var fake = FakePlayerFactory.getMinecraft(level);
                        fake.setPos(.5, 81, 3);
                        var stack = new ItemStack(CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get());
                        fake.setItemInHand(InteractionHand.MAIN_HAND, stack);
                        var hit = new BlockHitResult(new Vec3(.5, 80.5, .5), Direction.UP, POS, false);
                        check(stack.useOn(new UseOnContext(fake, InteractionHand.MAIN_HAND, hit)).consumesAction(), "Client-world item placement succeeds");
                        placed = true;
                    }catch(Throwable error){ failure = error; }
                });
            }else if(phase == 1 && placed && ticks > 40
                    && mc.level.getBlockEntity(POS) instanceof AdvancedContraptionControllerBlockEntity controller){
                check(controller.getEmbeddedBlockEntityPreview() instanceof AccDisplaySlabBlockEntity, "Client receives the embedded display");
                var chunk = mc.level.getChunkAt(POS);
                var state = chunk.getBlockState(POS);
                mesh = CompletableFuture.runAsync(() -> {
                    for(int idx = 0; idx < 100; idx++){
                        check(!state.getShape(chunk, POS).isEmpty(), "Mesh queries retain the mounted geometry");
                        state.getLightBlock(chunk, POS);
                        state.getCollisionShape(chunk, POS);
                    }
                });
                GraphSoundClient.handle(payload(false, false, true, .001F, 1));
                sound = playingSound();
                check(sound != null, "Client creates a playback handle");
                phase = 2;
            }else if(phase == 2 && mesh.isDone() && ticks > 80){
                mesh.join();
                GraphSoundClient.handle(payload(true, false, false, .002F, 1.5F));
                check(playingSound() == sound && !sound.isLooping() && Math.abs(sound.getPitch() - 1.5F) < .001,
                        "Live client updates retain the playing instance and change its controls");
                server.execute(() -> {
                    try{ changed = server.overworld().setBlock(POS.east(), Blocks.GOLD_BLOCK.defaultBlockState(), 3); }
                    catch(Throwable error){ failure = error; }
                });
                phase = 3;
            }else if(phase == 3 && changed && mc.level.getBlockState(POS.east()).is(Blocks.GOLD_BLOCK)){
                GraphSoundClient.handle(payload(false, true, false, 0, 1));
                GraphSoundClient.handle(payload(true, false, true, 1, 1));
                check(playingSound() == null, "A late control packet cannot restart a stopped sound");
                server.execute(() -> {
                    try{
                        var level = server.overworld();
                        check(level.destroyBlock(POS.east(), false), "Mounted chunk remains breakable");
                        restored = ((AdvancedContraptionControllerBlockEntity)level.getBlockEntity(POS)).restoreEmbeddedBlock();
                    }catch(Throwable error){ failure = error; }
                });
                phase = 4;
            }else if(phase == 4 && restored && mc.level.getBlockEntity(POS) instanceof AccDisplaySlabBlockEntity){
                check(mc.level.getBlockState(POS.east()).isAir(), "Client receives subsequent chunk changes");
                com.mojang.logging.LogUtils.getLogger().info("ACC MOUNT CLIENT CHECKS PASSED");
                mc.stop();
            }
        }catch(Throwable error){
            error.printStackTrace();
            com.mojang.logging.LogUtils.getLogger().info("ACC MOUNT CLIENT CHECKS FAILED");
            mc.stop();
        }
    }

    private static GraphSoundPayload payload(boolean update, boolean stop, boolean loop, float volume, float pitch){
        return new GraphSoundPayload("mount-check", "minecraft:music.menu", .5, 81, 3, volume, pitch, loop, stop,
                null, .5, 81, 3, update);
    }

    private static FollowingSoundInstance playingSound() throws ReflectiveOperationException{
        var active = GraphSoundClient.class.getDeclaredField("ACTIVE"); active.setAccessible(true);
        var playback = ((Map<?, ?>)active.get(null)).get("mount-check");
        if(playback == null) return null;
        var accessor = playback.getClass().getDeclaredMethod("sound"); accessor.setAccessible(true);
        return (FollowingSoundInstance)accessor.invoke(playback);
    }

    private static void check(boolean valid, String message){ if(!valid) throw new AssertionError(message); }
}

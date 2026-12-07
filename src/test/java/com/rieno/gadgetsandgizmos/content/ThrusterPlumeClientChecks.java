package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.rieno.gadgetsandgizmos.registry.CTItems;
import com.rieno.gadgetsandgizmos.lib.client.render.PlumeVolumeMerger;
import com.simibubi.create.AllItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Check actual BER submission, animated histories, merge output and nozzle gating in an integrated client.
@EventBusSubscriber(modid = "createthrusters", value = Dist.CLIENT)
public final class ThrusterPlumeClientChecks{
    private static final BlockPos ORIGIN = new BlockPos(0,80,0);
    private static final BlockPos CENTRE = ORIGIN.offset(1,0,1);
    private static int phase, ticks, changedAt, frames;
    private static volatile boolean ready, wallChanged;
    private static volatile Throwable failure;
    private static boolean atlasFilled;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("gadgetsngizmos.thrusterPlumeClientChecks")) return;
        var mc = Minecraft.getInstance();
        org.lwjgl.glfw.GLFW.glfwHideWindow(mc.getWindow().getWindow());
        try{
            if(failure != null) throw new AssertionError("Integrated server action failed",failure);
            if(mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
            if(phase == 1 && ready){ mc.player.setYRot(143); mc.player.setXRot(0); }
            if(phase == 3 && wallChanged && ticks-changedAt > 20){
                mc.player.setYRot(90); mc.player.setXRot(0); mc.player.setPos(8,83,1.5);
            }
            if((phase == 7 || phase == 8) && wallChanged){
                mc.player.setYRot(90); mc.player.setXRot(0); mc.player.setPos(7,83,1.5);
            }
            if(++ticks > 1400) throw new AssertionError("Plume checks timed out at phase " + phase + ": " + sources(mc));
            if(phase != 0) return;
            phase = 1;
            CTConfigs.CLIENT.useThrusterPlumeV2Renderer.set(true);
            CTConfigs.CLIENT.usePlumeMetaballRendering.set(true);
            CTConfigs.CLIENT.thrusterParticleScale.set(1D);
            CTConfigs.CLIENT.thrusterMaxVolume.set(0D);
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                try{
                    CTConfigs.SERVER.thrusterMultiblocksEnabled.set(true);
                    var level = server.overworld();
                    level.setDayTime(18000);
                    for(int x=-2;x<5;x++) for(int y=80;y<110;y++) for(int z=-2;z<5;z++) level.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),3);
                    for(int x=0;x<3;x++) for(int z=0;z<3;z++){
                        var pos = ORIGIN.offset(x,0,z);
                        level.setBlock(pos,CTBlocks.THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING,Direction.UP),3);
                        var thruster = (ThrusterBlockEntity)level.getBlockEntity(pos);
                        thruster.getItemInventory().insertItem(ThrusterBlockEntity.SLOT_LENS,new ItemStack(CTItems.THRUSTER_LENSE.get()),false);
                    }
                    var root = ((ThrusterBlockEntity)level.getBlockEntity(ORIGIN)).getClusterController();
                    root.getItemInventory().insertItem(ThrusterBlockEntity.SLOT_SOLID_FUEL,new ItemStack(AllItems.CREATIVE_BLAZE_CAKE.get()),false);
                    root.setPlumeRainbow(PlumeRainbow.Mode.UNICORN,PlumeRainbow.Palette.NORMAL);
                    root.setThrottle(1);
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.CREATIVE);
                    player.getAbilities().flying = true; player.onUpdateAbilities();
                    player.teleportTo(8,85,10); player.setYRot(143); player.setXRot(0);
                    ready = true;
                }catch(Throwable error){ failure = error; }
            });
        }catch(Throwable error){ fail(mc,error); }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void fillAtlas(RenderLevelStageEvent event){
        if(!Boolean.getBoolean("gadgetsngizmos.thrusterPlumeClientChecks") || !ready || phase != 1 || ticks < 100
                || atlasFilled || event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        try{
            var renderer = Class.forName("com.rieno.gadgetsandgizmos.lib.client.render.MetaballPlumeRenderer");
            var rows = renderer.getDeclaredField("colorRows"); rows.setAccessible(true); rows.setInt(null,2048);
            var cache = renderer.getDeclaredField("COLOR_CACHE"); cache.setAccessible(true); ((Map<?,?>)cache.get(null)).clear();
            atlasFilled = true;
        }catch(Throwable error){ fail(Minecraft.getInstance(),error); }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) public static void render(RenderLevelStageEvent event){
        if(!Boolean.getBoolean("gadgetsngizmos.thrusterPlumeClientChecks") || !ready
                || event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || ticks < 100) return;
        var mc = Minecraft.getInstance();
        try{
            if(phase == 1){
                check(sources(mc).stream().allMatch(ThrusterBlockEntity::isActive),"Every member is active");
                check(sources(mc).stream().allMatch(ThrusterBlockEntity::isClientPlumeVisible),"Every unobstructed nozzle stays visible");
                var volumes = volumes();
                check(volumes.size() == 1 && volumes.getFirst().sources() == 9 && volumes.getFirst().fields().size() == 1,
                        "The real nine-nozzle rainbow scene must draw one field, got " + describe(volumes));
                var rows = Class.forName("com.rieno.gadgetsandgizmos.lib.client.render.MetaballPlumeRenderer").getDeclaredField("colorRows");
                rows.setAccessible(true);
                check(rows.getInt(null) < 2048,"A full shader atlas must flush and render the bank instead of dropping it");
                if(++frames < 1200 || ticks < 600) return;
                com.mojang.logging.LogUtils.getLogger().info("Focused bank remained merged for {} consecutive frames",frames);
                capture(mc,"rainbow-bank-fused.png"); phase = 2; changedAt = ticks;
                mc.getSingleplayerServer().execute(() -> {
                    mc.getSingleplayerServer().overworld().setBlock(CENTRE.above(2),Blocks.STONE.defaultBlockState(),3);
                    wallChanged = true;
                });
            }else if(phase == 2 && wallChanged && ticks-changedAt > 20){
                var middle = (ThrusterBlockEntity)mc.level.getBlockEntity(CENTRE);
                check(middle.isClientPlumeVisible(),"A wall farther along the exhaust must clip the plume, not hide its nozzle");
                check(activeEmitters() == 9,"All nine open nozzles still submit after adding a downstream obstacle");
                long longFields = volumes().stream().flatMap(volume -> volume.fields().stream())
                        .filter(field -> field.from().distanceTo(field.to()) > 10).count();
                check(longFields == 1,"A downstream obstacle must not split the unobstructed neighbours into separate long beams; got " + describe(volumes()));
                capture(mc,"rainbow-bank-downstream-wall.png"); phase = 3; changedAt = ticks; wallChanged = false;
                mc.getSingleplayerServer().execute(() -> {
                    var level = mc.getSingleplayerServer().overworld();
                    level.setBlock(CENTRE.above(2),Blocks.AIR.defaultBlockState(),3);
                    wallChanged = true;
                });
            }else if(phase == 3 && wallChanged && ticks-changedAt > 40){
                check(sources(mc).stream().allMatch(ThrusterBlockEntity::isClientPlumeVisible),"Viewing from the east keeps every nozzle visible");
                var volumes = volumes();
                check(volumes.size() == 1 && volumes.getFirst().fields().size() == 1,"Viewing from the east retains the fused bank");
                capture(mc,"rainbow-bank-from-east.png"); phase = 4; changedAt = ticks; wallChanged = false;
                mc.getSingleplayerServer().execute(() -> {
                    mc.getSingleplayerServer().overworld().setBlock(CENTRE.above(),Blocks.STONE.defaultBlockState(),3);
                    wallChanged = true;
                });
            }else if(phase == 4 && wallChanged && ticks-changedAt > 50){
                check(!((ThrusterBlockEntity)mc.level.getBlockEntity(CENTRE)).isClientPlumeVisible(),"A solid block directly on the mouth blocks that nozzle");
                check(activeEmitters() == 8,"Blocking one mouth leaves the other eight nozzles rendering");
                phase = 5; changedAt = ticks; wallChanged = false;
                mc.getSingleplayerServer().execute(() -> {
                    CTConfigs.SERVER.thrusterMultiblocksEnabled.set(false);
                    mc.getSingleplayerServer().overworld().setBlock(CENTRE.above(),Blocks.AIR.defaultBlockState(),3);
                    wallChanged = true;
                });
            }else if(phase == 5 && wallChanged && ticks-changedAt > 30){
                phase = 6; changedAt = ticks; wallChanged = false;
                mc.getSingleplayerServer().execute(() -> {
                    try{
                        var level = mc.getSingleplayerServer().overworld();
                        for(int x=0;x<3;x++) for(int z=0;z<3;z++){
                            var member = (ThrusterBlockEntity)level.getBlockEntity(ORIGIN.offset(x,0,z));
                            check(member.getClusterSize() == 1,"Disabled multiblocks must split on the server");
                            member.getItemInventory().insertItem(ThrusterBlockEntity.SLOT_SOLID_FUEL,new ItemStack(AllItems.CREATIVE_BLAZE_CAKE.get()),false);
                            member.setThrottle(1);
                        }
                        wallChanged = true;
                    }catch(Throwable error){ failure = error; }
                });
            }else if(phase == 6 && wallChanged && ticks-changedAt > 100){
                check(sources(mc).stream().allMatch(member -> member.getClusterSize() == 1 && member.isActive()),"Nine independent thrusters remain active with multiblocks disabled");
                var volumes = volumes();
                check(volumes.size() == 1 && volumes.getFirst().sources() == 9 && volumes.getFirst().fields().size() == 1,"Plumes keep merging with server multiblocks disabled; got " + describe(volumes));
                capture(mc,"rainbow-bank-multiblocks-disabled.png");
                phase = 7; changedAt = ticks; wallChanged = false;
                mc.getSingleplayerServer().execute(() -> {
                    try{
                        var level = mc.getSingleplayerServer().overworld();
                        for(int x=0;x<3;x++) for(int z=0;z<3;z++) level.setBlock(ORIGIN.offset(x,0,z),Blocks.AIR.defaultBlockState(),3);
                        level.setBlock(CENTRE,CTBlocks.THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING,Direction.UP),3);
                        var fuel = (ThrusterBlockEntity)level.getBlockEntity(CENTRE);
                        fuel.getItemInventory().insertItem(ThrusterBlockEntity.SLOT_SOLID_FUEL,new ItemStack(AllItems.CREATIVE_BLAZE_CAKE.get()),false);
                        fuel.setPlumeRainbow(PlumeRainbow.Mode.OFF,PlumeRainbow.Palette.NORMAL);
                        fuel.setThrottle(1);
                        wallChanged = true;
                    }catch(Throwable error){ failure = error; }
                });
            }else if(phase == 7 && wallChanged && ticks-changedAt > 80){
                var fuel = (ThrusterBlockEntity)mc.level.getBlockEntity(CENTRE);
                check(fuel != null && fuel.isActive() && !fuel.isFocusedMode(),"A stationary fuel thruster stays active in the main world");
                check(activeEmitters() == 1 && volumes().size() == 1,"The stationary afterburner uses one retained plume volume");
                capture(mc,"stationary-afterburner-0.png"); phase = 8; changedAt = ticks;
            }else if(phase == 8 && ticks-changedAt > 8){
                capture(mc,"stationary-afterburner-8.png");
                com.mojang.logging.LogUtils.getLogger().info("THRUSTER PLUME CLIENT CHECKS PASSED");
                phase = 9; mc.stop();
            }
        }catch(Throwable error){ fail(mc,error); }
    }

    private static List<ThrusterBlockEntity> sources(Minecraft mc){
        var result = new ArrayList<ThrusterBlockEntity>();
        for(int x=0;x<3;x++) for(int z=0;z<3;z++) if(mc.level.getBlockEntity(ORIGIN.offset(x,0,z)) instanceof ThrusterBlockEntity thruster) result.add(thruster);
        return result;
    }
    private static java.lang.reflect.Field queueField(String name) throws Exception{
        var field = Class.forName("com.rieno.gadgetsandgizmos.lib.client.render.PlumeRenderQueue").getDeclaredField(name);
        field.setAccessible(true); return field;
    }
    @SuppressWarnings("unchecked") private static List<PlumeVolumeMerger.Volume<?>> volumes() throws Exception{
        return (List<PlumeVolumeMerger.Volume<?>>)queueField("volumes").get(null);
    }
    private static long activeEmitters() throws Exception{
        long count = 0;
        for(var emitter : ((Map<?,?>)queueField("EMITTERS").get(null)).values()){
            var field = emitter.getClass().getDeclaredField("targetPower"); field.setAccessible(true);
            if(field.getFloat(emitter) > .5F) count++;
        }
        return count;
    }
    private static String describe(List<PlumeVolumeMerger.Volume<?>> volumes){
        return volumes.stream().map(volume -> volume.sources()+" sources/"+volume.fields().size()+" fields").toList().toString();
    }
    private static void capture(Minecraft mc, String name) throws Exception{
        try(var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            var directory = mc.gameDirectory.toPath().resolve("screenshots"); java.nio.file.Files.createDirectories(directory);
            image.writeToFile(directory.resolve(name));
        }
    }
    private static void check(boolean condition, String message){ if(!condition) throw new AssertionError(message); }
    private static void fail(Minecraft mc, Throwable error){
        error.printStackTrace(); com.mojang.logging.LogUtils.getLogger().error("THRUSTER PLUME CLIENT CHECKS FAILED"); phase = 5; mc.stop();
    }
}

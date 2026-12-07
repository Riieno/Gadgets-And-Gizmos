package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.client.tablet.*;
import com.rieno.gadgetsandgizmos.lib.display.*;
import com.rieno.gadgetsandgizmos.lib.media.*;
import com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.*;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import java.util.*;

// Render portable widgets, linked text and the media player in an isolated hidden client.
@EventBusSubscriber(modid = "createthrusters", value = Dist.CLIENT)
public final class TabletMediaClientChecks{
    private static int ticks, phase;
    private static final List<String> NAMES = List.of("widgets", "text", "terminal", "media");
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("gadgetsngizmos.tabletMediaClientChecks")) return;
        var mc = Minecraft.getInstance(); org.lwjgl.glfw.GLFW.glfwHideWindow(mc.getWindow().getWindow());
        if(++ticks > 2400){ com.mojang.logging.LogUtils.getLogger().error("TABLET MEDIA CLIENT CHECKS FAILED: timeout"); mc.stop(); }
    }
    @SubscribeEvent public static void render(RenderGuiEvent.Post event){
        if(!Boolean.getBoolean("gadgetsngizmos.tabletMediaClientChecks")) return;
        var mc = Minecraft.getInstance();
        if(mc.level == null || mc.player == null || mc.screen != null || phase >= NAMES.size()) return;
        try{
            var graphics = event.getGuiGraphics();
            int width = Math.min(640, mc.getWindow().getGuiScaledWidth() - 20), height = width * 180 / 320;
            var snapshot = snapshot(phase);
            TabletAppClientRenderer renderer = phase < 3 ? new RemoteDesktop() : new Media();
            renderer.render(new TabletAppClientContext(null, null, snapshot, graphics, mc.font, 10, 10, width, height,
                    new TabletAppClientSurface(10, 10, width, height), 0, 0, (action, value) -> {}, () -> {}), renderer.createScreenState());
            MediaTitlebar.draw(graphics, mc.font, MediaTitlebar.layout(100, 18, Math.max(100, width - 200), 14), Component.literal("C418 - 13"), true);
            graphics.flush();
            try(var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())){
                var directory = mc.gameDirectory.toPath().resolve("screenshots"); java.nio.file.Files.createDirectories(directory);
                image.writeToFile(directory.resolve("tablet-" + NAMES.get(phase) + ".png"));
            }
            phase++;
            if(phase == NAMES.size()){
                com.mojang.logging.LogUtils.getLogger().info("TABLET MEDIA CLIENT CHECKS PASSED"); mc.stop();
            }
        }catch(Throwable failure){
            com.mojang.logging.LogUtils.getLogger().error("TABLET MEDIA CLIENT CHECKS FAILED", failure); mc.stop();
        }
    }
    private static CompoundTag snapshot(int phase){
        if(phase == 3){
            var session = new MediaSession();
            var track = MusicDiscCatalog.tracks(Minecraft.getInstance().level.registryAccess()).getFirst();
            session.play(track.itemId(), Minecraft.getInstance().level.getGameTime(), id -> track.durationTicks()); session.setVolume(.35F);
            return session.toTag();
        }
        var data = new CompoundTag(); data.putBoolean("PortableMode", true); data.putString("SelectedOutput", "widget");
        var outputs = new ListTag(); var row = new CompoundTag(); row.putString("Id", "widget"); row.putString("Name", "ACC Display Mirror Test"); outputs.add(row); data.put("DisplayOutputs", outputs);
        var frame = new CompoundTag(); frame.putString("Format", "createthrusters:acc_display"); frame.putInt("Width", 320); frame.putInt("Height", 180);
        frame.putInt("BlocksWide", 1); frame.putInt("BlocksHigh", 1); frame.put("BlockState", NbtUtils.writeBlockState(CTBlocks.ACC_DISPLAY.get().defaultBlockState()));
        var content = new CompoundTag();
        if(phase == 0){
            content.putString("State", "graph"); content.putString("Mode", "widgets"); content.putString(DisplayFrameEnvelope.PREVIEW_NODE_KEY, "widget");
            var widget = AdvancedGraphNodeFactory.createDefaultData("acc_display_widget", null);
            widget.putInt("WidgetWidth", 320); widget.putInt("WidgetHeight", 180);
            var elements = new ListTag(); var label = new CompoundTag();
            label.putString("Type", "text"); label.putString("Text", "WIRELESS WIDGET WORKS"); label.putInt("X", 20); label.putInt("Y", 25); label.putInt("W", 280); label.putInt("H", 35);
            label.putInt("TextColor", 0xFFFFFFFF); label.putDouble("FontSize", 1); elements.add(label); widget.put("WidgetElements", elements);
            content.put("Widgets", PresentationLayout.write(List.of(new PresentationLayout.Element("widget", "acc_display_widget", "", widget))));
        }else if(phase == 1){
            content.putString("State", "external"); var external = new CompoundTag(); external.putString("Format", "text");
            var lines = new ListTag(); lines.add(StringTag.valueOf("Wireless text output works")); external.put("Lines", lines); content.put("External", external);
        }else{
            var rows = new ArrayList<String>();
            for(int idx = 0; idx < 8; idx++) rows.add(String.format("%-32s", idx == 1 ? "Lua terminal mirror works" : ""));
            var terminal = new com.rieno.gadgetsandgizmos.lib.script.ScriptTerminal(32, 8, rows,
                    Collections.nCopies(8, "0".repeat(32)), Collections.nCopies(8, "f".repeat(32)),
                    java.util.stream.IntStream.range(0, 16).mapToObj(idx -> idx == 0 ? 0xFFFFFF : 0).toList(), 0, 0, false, 0);
            content.putString("State", "external"); content.put("External", terminal.displayFrame("LuaJ"));
        }
        frame.put("Content", content); data.put("DisplayFrame", frame); return data;
    }
}

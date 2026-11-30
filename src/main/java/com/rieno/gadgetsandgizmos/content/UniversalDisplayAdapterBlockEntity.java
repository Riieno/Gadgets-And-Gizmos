package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.lib.display.DisplayFrameEnvelope;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

// Convert supported display sources into one cached payload understood by ACC displays
public final class UniversalDisplayAdapterBlockEntity extends SmartBlockEntity {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final int DEFAULT_DISPLAY_WIDTH = 320;
    private static final int DEFAULT_DISPLAY_HEIGHT = 180;
    private static final int MAX_DISPLAY_DIMENSION = 4096;
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Current external frame
    private CompoundTag externalFrame = new CompoundTag();
    // Current direct frame
    private CompoundTag directFrame = new CompoundTag();
    // Current direct input
    private String directInput = "";
    // Current ACC display presentation
    private CompoundTag accDisplayPresentation = new CompoundTag();
    // Current ACC display presentation input
    private String accDisplayPresentationInput = "";
    // Tracked linked text
    private final List<String> linkedText = new ArrayList<>();
    // Current display width
    private int displayWidth = DEFAULT_DISPLAY_WIDTH;
    // Current display height
    private int displayHeight = DEFAULT_DISPLAY_HEIGHT;
    // Current frame revision
    private long frameRevision;
    // ComputerCraft frame action
    private final AtomicReference<ComputerCraftFrameAction> computerCraftFrameAction =
            new AtomicReference<>(ComputerCraftFrameAction.NONE);

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the universal display adapter
    public UniversalDisplayAdapterBlockEntity(BlockPos pos, BlockState state) {
        super(CTBlockEntities.UNIVERSAL_DISPLAY_ADAPTER.get(), pos, state);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Add the behaviours
    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    // Update the server
    public static void tickServer(Level level, BlockPos pos, BlockState state,
                                  UniversalDisplayAdapterBlockEntity adapter) {
        if (AccDisplayControllerRegistry.isStopping(level)) {
            adapter.computerCraftFrameAction.set(ComputerCraftFrameAction.NONE);
            return;
        }
        adapter.flushComputerCraftFrameAction();
    }

    // Get the external frame
    public CompoundTag externalFrame() {
        return externalFrame.copy();
    }

    // Get the ACC display frame
    public CompoundTag accDisplayFrame() {
        return DisplayFrameEnvelope.create(
                externalFrame, accDisplayPresentation, displayWidth, displayHeight);
    }

    // Get the requested ACC display mode
    public String requestedAccDisplayMode() {
        return DisplayFrameEnvelope.requestedMode(accDisplayPresentation);
    }

    // Get the frame revision
    public long frameRevision() {
        return frameRevision;
    }

    // Get the display link source frame
    public CompoundTag displayLinkSourceFrame() {
        return linkedText.isEmpty() ? new CompoundTag() : linkedTextFrame();
    }

    // Get the display width
    public int displayWidth() {
        return displayWidth;
    }

    // Get the display height
    public int displayHeight() {
        return displayHeight;
    }

    // Configure the display size
    public void configureDisplaySize(int width, int height) {
        int nextWidth = Mth.clamp(width, 1, MAX_DISPLAY_DIMENSION);
        int nextHeight = Mth.clamp(height, 1, MAX_DISPLAY_DIMENSION);
        if (displayWidth == nextWidth && displayHeight == nextHeight) {
            return;
        }
        displayWidth = nextWidth;
        displayHeight = nextHeight;
        notifyComputerCraftResize();
        flushComputerCraftFrameAction();
        setChanged();
        sendData();
    }

    // Accept the input frame
    public void acceptInputFrame(String input, CompoundTag frame) {
        if (level == null || level.isClientSide || input == null || input.isBlank()
                || frame == null || frame.isEmpty()) {
            return;
        }
        CompoundTag next = frame.copy();
        if (next.getString("Source").isBlank()) {
            next.putString("Source", input);
        }
        if (input.equals(directInput) && next.equals(directFrame)) {
            return;
        }
        directInput = input;
        directFrame = next;
        publishFrame(directFrame);
    }

    // Clear the input frame
    public void clearInputFrame(String input) {
        if (input == null || !input.equals(directInput)) {
            return;
        }
        directInput = "";
        directFrame = new CompoundTag();
        refreshSource();
    }

    // Accept the controller frame
    public void acceptControllerFrame(BlockEntity controller, CompoundTag frame) {
        acceptAccDisplayPresentation(controller, frame);
    }

    // Clear the controller frame
    public void clearControllerFrame(BlockEntity controller) {
        clearAccDisplayPresentation(controller);
    }

    // Accept the ACC display presentation
    public void acceptAccDisplayPresentation(BlockEntity controller, CompoundTag presentation) {
        if (controller == null || presentation == null || presentation.isEmpty()) {
            return;
        }
        String input = controllerInput(controller);
        CompoundTag next = presentation.copy();
        next.putString(DisplayFrameEnvelope.TARGET_MODE_KEY, "ship_information");
        if (input.equals(accDisplayPresentationInput)
                && next.equals(accDisplayPresentation)) {
            return;
        }
        accDisplayPresentationInput = input;
        accDisplayPresentation = next;
        publishPresentationChange();
    }

    // Clear the ACC display presentation
    public void clearAccDisplayPresentation(BlockEntity controller) {
        if (controller == null
                || !controllerInput(controller).equals(accDisplayPresentationInput)) {
            return;
        }
        accDisplayPresentationInput = "";
        accDisplayPresentation = new CompoundTag();
        publishPresentationChange();
    }

    // Queue the ComputerCraft frame
    public void queueComputerCraftFrame() {
        computerCraftFrameAction.set(ComputerCraftFrameAction.PUBLISH);
    }

    // Queue the ComputerCraft clear
    public void queueComputerCraftClear() {
        computerCraftFrameAction.set(ComputerCraftFrameAction.CLEAR);
    }

    // Handle the universal display adapter
    public boolean interact(double horizontal, double vertical, int mouseButton) {
        if ("computercraft".equals(directInput)
                && invokeDirectInteraction(
                "com.rieno.gadgetsandgizmos.compat.computercraft.UniversalDisplayAdapterPeripheral",
                horizontal, vertical, mouseButton)) {
            return true;
        }
        if ("computed".equals(directInput)
                && invokeDirectInteraction(
                "com.rieno.gadgetsandgizmos.compat.computed.ComputedDisplayCompat",
                horizontal, vertical, mouseButton)) {
            return true;
        }
        BlockEntity src = sourceBlockEntity();
        return interactSource(src, horizontal, vertical,
                "universal_display_adapter", mouseButton);
    }

    // Submit display input
    public boolean input(String action, double horizontal, double vertical, int val) {
        if("ACC Lua".equals(directInput)) return com.rieno.gadgetsandgizmos.content.advanced.AccLuaHost.terminalInput(this, action, horizontal, vertical, val);
        if ("computercraft".equals(directInput)
                && invokeDirectInput(
                "com.rieno.gadgetsandgizmos.compat.computercraft.UniversalDisplayAdapterPeripheral",
                action, horizontal, vertical, val)) {
            return true;
        }
        return inputSource(sourceBlockEntity(), action, horizontal, vertical,
                "universal_display_adapter", val);
    }

    // Accept the display link text
    public void acceptDisplayLinkText(int line, List<MutableComponent> text) {
        int firstLine = Math.max(0, line);
        int required = firstLine + (text == null ? 0 : text.size());
        while (linkedText.size() < required) {
            linkedText.add("");
        }
        if (text != null) {
            for (int idx = 0; idx < text.size(); idx++) {
                linkedText.set(firstLine + idx, text.get(idx).getString());
            }
        }
        refreshSource();
        AccDisplayControllerRegistry.markDisplayFramesDirty(level);
    }

    // Refresh the source
    private void refreshSource() {
        if (level == null || level.isClientSide) {
            return;
        }
        if (!directFrame.isEmpty()) {
            if (directFrameIsAvailable()) {
                publishFrame(directFrame);
                return;
            }
            directInput = "";
            directFrame = new CompoundTag();
        }
        BlockEntity src = sourceBlockEntity();
        CompoundTag next = terminalFrame(src);
        if (next.isEmpty() && !linkedText.isEmpty()) {
            next = linkedTextFrame();
        }
        publishFrame(next);
    }

    // Check if the direct frame is available
    private boolean directFrameIsAvailable() {
        if (directInput.startsWith("ship_information:")) {
            return false;
        }
        if (!"computed".equals(directInput) || !directFrame.contains("Owner")) {
            return true;
        }
        return level != null && level.getBlockEntity(BlockPos.of(directFrame.getLong("Owner"))) != null;
    }

    // Publish the frame
    private void publishFrame(CompoundTag frame) {
        CompoundTag next = frame == null ? new CompoundTag() : frame.copy();
        if (next.equals(externalFrame)) {
            return;
        }
        externalFrame = next;
        frameRevision++;
        setChanged();
        sendData();
        notifyAdjacentDisplays(false);
        AccDisplayControllerRegistry.markDisplayFramesDirty(level);
    }

    // Publish the presentation change
    private void publishPresentationChange() {
        frameRevision++;
        setChanged();
        sendData();
        notifyAdjacentDisplays(true);
    }

    // Get the linked text frame
    private CompoundTag linkedTextFrame() {
        CompoundTag frame = new CompoundTag();
        frame.putString("Format", "text");
        frame.putString("Source", "Display Link");
        ListTag lines = new ListTag();
        linkedText.forEach(line -> lines.add(StringTag.valueOf(line)));
        frame.put("Lines", lines);
        frame.putInt("Width", linkedText.stream().mapToInt(String::length).max().orElse(1));
        frame.putInt("Height", Math.max(1, linkedText.size()));
        return frame;
    }

    // Get the controller input
    private static String controllerInput(BlockEntity controller) {
        java.util.UUID subLevelId = SimulatedHelper.getContainingSubLevelId(controller);
        return "ship_information:" + (subLevelId == null ? "world" : subLevelId)
                + ":" + controller.getBlockPos().asLong();
    }

    // Notify the adjacent displays
    private void notifyAdjacentDisplays(boolean applyRequestedMode) {
        if (level == null || level.isClientSide) {
            return;
        }
        for (Direction dir : Direction.values()) {
            BlockEntity candidate = level.getBlockEntity(worldPosition.relative(dir));
            var display = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.find(candidate, AccDisplayBlockEntity.class);
            if (display != null) {
                String mode = requestedAccDisplayMode();
                if (applyRequestedMode && !mode.isBlank()) {
                    display.requestDisplayPresentation(mode);
                }
                display.requestDisplayRefresh();
            }
        }
    }

    // Initialize the universal display adapter
    @Override
    public void initialize() {
        super.initialize();
        if (level != null && !level.isClientSide) {
            refreshSource();
            AccDisplayControllerRegistry.markDisplayTargetsDirty(level);
        }
    }

    // Remove the universal display adapter
    @Override
    public void remove() {
        Level currentLevel = level;
        List<AccDisplayBlockEntity> adjacentDisplays = new ArrayList<>();
        if (currentLevel != null && !currentLevel.isClientSide) {
            for (Direction dir : Direction.values()) {
                BlockEntity candidate = currentLevel.getBlockEntity(
                        worldPosition.relative(dir));
                var display = com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.find(candidate, AccDisplayBlockEntity.class);
                if (display != null) {
                    adjacentDisplays.add(display);
                }
            }
        }
        super.remove();
        if (currentLevel != null && currentLevel.getServer() != null) {
            currentLevel.getServer().execute(() -> {
                AccDisplayControllerRegistry.markDisplayTargetsDirty(currentLevel);
                adjacentDisplays.forEach(AccDisplayBlockEntity::requestDisplayRefresh);
            });
        }
    }

    // Run the direct interaction
    private boolean invokeDirectInteraction(String className, double horizontal,
                                            double vertical, int mouseButton) {
        try {
            Object handled = Class.forName(className)
                    .getMethod("touch", UniversalDisplayAdapterBlockEntity.class,
                            double.class, double.class, int.class)
                    .invoke(null, this, horizontal, vertical, mouseButton);
            return handled instanceof Boolean res && res;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    // Run the direct input
    private boolean invokeDirectInput(String className, String action, double horizontal,
                                      double vertical, int val) {
        try {
            Object handled = Class.forName(className)
                    .getMethod("input", UniversalDisplayAdapterBlockEntity.class,
                            String.class, double.class, double.class, int.class)
                    .invoke(null, this, action, horizontal, vertical, val);
            return handled instanceof Boolean res && res;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    // Notify the ComputerCraft resize
    private void notifyComputerCraftResize() {
        try {
            Class.forName("com.rieno.gadgetsandgizmos.compat.computercraft.UniversalDisplayAdapterPeripheral")
                    .getMethod("resize", UniversalDisplayAdapterBlockEntity.class)
                    .invoke(null, this);
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }

    // Flush the ComputerCraft frame action
    private void flushComputerCraftFrameAction() {
        ComputerCraftFrameAction action = computerCraftFrameAction.getAndSet(
                ComputerCraftFrameAction.NONE);
        if (action == ComputerCraftFrameAction.NONE) {
            return;
        }
        if (action == ComputerCraftFrameAction.CLEAR) {
            clearInputFrame("computercraft");
            return;
        }
        try {
            Class.forName("com.rieno.gadgetsandgizmos.compat.computercraft.UniversalDisplayAdapterPeripheral")
                    .getMethod("publish", UniversalDisplayAdapterBlockEntity.class)
                    .invoke(null, this);
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }

    // Get the source block entity
    BlockEntity sourceBlockEntity() {
        if (level == null) {
            return null;
        }
        Direction facing = getBlockState().getValue(UniversalDisplayAdapterBlock.FACING);
        return level.getBlockEntity(worldPosition.relative(facing.getOpposite()));
    }

    // Get the terminal frame
    static CompoundTag terminalFrame(BlockEntity src) {
        return com.rieno.gadgetsandgizmos.lib.display.TerminalSources.terminalFrame(src);
    }

    // Check if the block provides a terminal source
    public static boolean supportsTerminalSource(BlockEntity src) {
        return com.rieno.gadgetsandgizmos.lib.display.TerminalSources.supportsTerminalSource(src);
    }

    // Handle source interaction
    static boolean interactSource(BlockEntity src, double horizontal, double vertical,
                                  String attachmentName, int mouseButton) {
        return com.rieno.gadgetsandgizmos.lib.display.TerminalSources.interactSource(src, horizontal, vertical, attachmentName, mouseButton);
    }

    // Submit input through the display source
    static boolean inputSource(BlockEntity src, String action, double horizontal,
                               double vertical, String attachmentName, int val) {
        return com.rieno.gadgetsandgizmos.lib.display.TerminalSources.inputSource(src, action, horizontal, vertical, attachmentName, val);
    }

    // Define the ComputerCraft frame action values
    private enum ComputerCraftFrameAction {
        NONE,
        PUBLISH,
        CLEAR
    }

    // Write the universal display adapter
    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider provider, boolean clientPacket) {
        super.write(tag, provider, clientPacket);
        tag.putInt("DisplayWidth", displayWidth);
        tag.putInt("DisplayHeight", displayHeight);
        if (!clientPacket) {
            tag.put("ExternalFrame", externalFrame.copy());
            tag.put("DirectFrame", directFrame.copy());
            tag.putString("DirectInput", directInput);
            ListTag text = new ListTag();
            linkedText.forEach(line -> text.add(StringTag.valueOf(line)));
            tag.put("LinkedText", text);
        }
    }

    // Read the universal display adapter
    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider provider, boolean clientPacket) {
        super.read(tag, provider, clientPacket);
        if (tag.contains("ExternalFrame", Tag.TAG_COMPOUND)) {
            externalFrame = tag.getCompound("ExternalFrame").copy();
            directFrame = tag.getCompound("DirectFrame").copy();
            directInput = tag.getString("DirectInput");
        }
        displayWidth = Mth.clamp(tag.contains("DisplayWidth")
                ? tag.getInt("DisplayWidth") : DEFAULT_DISPLAY_WIDTH, 1, MAX_DISPLAY_DIMENSION);
        displayHeight = Mth.clamp(tag.contains("DisplayHeight")
                ? tag.getInt("DisplayHeight") : DEFAULT_DISPLAY_HEIGHT, 1, MAX_DISPLAY_DIMENSION);
        if (tag.contains("LinkedText", Tag.TAG_LIST)) {
            linkedText.clear();
            ListTag text = tag.getList("LinkedText", Tag.TAG_STRING);
            for (int idx = 0; idx < text.size(); idx++) {
                linkedText.add(text.getString(idx));
            }
        }
    }
}

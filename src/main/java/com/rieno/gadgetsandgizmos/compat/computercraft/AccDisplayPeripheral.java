package com.rieno.gadgetsandgizmos.compat.computercraft;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.compat.computercraft.api.DocumentedPeripheral;
import com.rieno.gadgetsandgizmos.compat.computercraft.api.PeripheralDoc;
import com.rieno.gadgetsandgizmos.compat.computercraft.api.PeripheralTypeDoc;
import com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity;
import com.rieno.gadgetsandgizmos.lib.script.ScriptTerminalFrames;
import com.rieno.gadgetsandgizmos.lib.compat.computercraft.ComputerCraftMonitorTerminal;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.AttachedComputerSet;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.core.apis.TermMethods;
import dan200.computercraft.core.terminal.Terminal;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

// Expose ACC Display controls and telemetry to ComputerCraft
@PeripheralTypeDoc("monitor")
public final class AccDisplayPeripheral extends TermMethods implements DocumentedPeripheral {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final Map<AccDisplayBlockEntity, State> STATES =
            Collections.synchronizedMap(new WeakHashMap<>());

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Root
    private final AccDisplayBlockEntity root;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the ACC display peripheral
    public AccDisplayPeripheral(AccDisplayBlockEntity display) {
        AccDisplayBlockEntity networkRoot = display.networkRoot();
        root = networkRoot == null ? display : networkRoot;
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the type
    @Override
    public String getType() {
        return "monitor";
    }

    // Set the text scale
    @LuaFunction(mainThread = true)
    @PeripheralDoc(name = "setTextScale", signature = "setTextScale(requested: number)",
            description = "Sets the text scale.")
    public final void setTextScale(double requested) throws LuaException {
        if (!Double.isFinite(requested) || requested < 0.5D || requested > 5.0D) {
            throw new LuaException("Expected number in range 0.5-5");
        }
        State state = state();
        int scale = (int) (requested * 2.0D);
        if (state.textScale != scale) {
            state.textScale = scale;
            state.resizeForScale(root);
            state.computers.forEach(computer -> computer.queueEvent(
                    "monitor_resize", computer.getAttachmentName()));
        }
    }

    // Get the text scale
    @LuaFunction(mainThread = true)
    @PeripheralDoc(name = "getTextScale", signature = "getTextScale(): number",
            description = "Returns the text scale.")
    public final double getTextScale() {
        return state().textScale * 0.5D;
    }

    // Get the terminal
    @Override
    public Terminal getTerminal() {
        return state().terminal;
    }

    // Attach the ACC display peripheral
    @Override
    public void attach(IComputerAccess computer) {
        state().computers.add(computer);
        root.queueDisplayRefresh();
    }

    // Detach the ACC display peripheral
    @Override
    public void detach(IComputerAccess computer) {
        State state = state(); state.computers.remove(computer);
        if(!state.computers.hasComputers()) state.terminal.releaseOutput();
        root.queueDisplayRefresh();
    }

    // Compare this ACC display peripheral with another object
    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other instanceof AccDisplayPeripheral peripheral
                && peripheral.root == root;
    }

    // Get the target
    @Override
    public Object getTarget() {
        return root;
    }

    // Get the frame
    public static CompoundTag frame(AccDisplayBlockEntity display) {
        AccDisplayBlockEntity root = display.networkRoot();
        if (root == null) root = display;
        var extended = com.rieno.gadgetsandgizmos.lib.script.ScriptTerminalFrames.frame(root.getLevel().getServer(), root);
        if(extended != null && extended.hasHexColors()){
            var frame = extended.displayFrame(); frame.putBoolean("PreserveAspect", false); return frame;
        }
        State state = STATES.get(root);
        if (state == null || !state.computers.hasComputers()) {
            return new CompoundTag();
        }
        state.resize(root.surfacePixelWidth(), root.surfacePixelHeight(), root);
        if(!state.terminal.hasOutput()) return new CompoundTag();
        Terminal terminal = state.terminal;
        var snapshot = com.rieno.gadgetsandgizmos.lib.compat.computercraft.TerminalPreview.snapshot(terminal);
        var frame = snapshot.displayFrame("CC:Tweaked");
        frame.putBoolean("PreserveAspect", false);
        return frame;
    }

    // Handle an ACC display touch
    public static boolean touch(AccDisplayBlockEntity display, double x, double y) {
        AccDisplayBlockEntity root = display.networkRoot();
        if (root == null) root = display;
        State state = STATES.get(root);
        if (state == null || !state.computers.hasComputers() || !state.terminal.hasOutput()) return false;
        state.resize(root.surfacePixelWidth(), root.surfacePixelHeight(), root);
        var frame = ScriptTerminalFrames.frame(root.getLevel().getServer(), root);
        int width = frame != null && frame.hasHexColors() ? frame.width() : state.terminal.getWidth();
        int height = frame != null && frame.hasHexColors() ? frame.height() : state.terminal.getHeight();
        int column = Mth.clamp((int) Math.floor(x * width) + 1, 1, width);
        int row = Mth.clamp((int) Math.floor(y * height) + 1, 1, height);
        state.computers.forEach(computer -> computer.queueEvent(
                "monitor_touch", computer.getAttachmentName(), column, row));
        return true;
    }

    // Submit display input
    public static boolean input(AccDisplayBlockEntity display, String action,
                                double x, double y, int val) {
        AccDisplayBlockEntity root = display.networkRoot();
        if (root == null) root = display;
        State state = STATES.get(root);
        if (state == null || !state.computers.hasComputers() || !state.terminal.hasOutput()) return false;
        state.resize(root.surfacePixelWidth(), root.surfacePixelHeight(), root);
        var frame = ScriptTerminalFrames.frame(root.getLevel().getServer(), root);
        int width = frame != null && frame.hasHexColors() ? frame.width() : state.terminal.getWidth();
        int height = frame != null && frame.hasHexColors() ? frame.height() : state.terminal.getHeight();
        int column = Mth.clamp((int) Math.floor(x * width) + 1, 1, width);
        int row = Mth.clamp((int) Math.floor(y * height) + 1, 1, height);
        int computerButton = Mth.clamp(val + 1, 1, 3);
        switch (action) {
            case "click" -> state.computers.forEach(computer -> {
                computer.queueEvent("monitor_touch", computer.getAttachmentName(), column, row);
                computer.queueEvent("monitor_click", computer.getAttachmentName(), computerButton, column, row);
                computer.queueEvent("mouse_click", computerButton, column, row);
            });
            case "drag" -> state.computers.forEach(computer -> {
                computer.queueEvent("monitor_drag", computer.getAttachmentName(), computerButton, column, row);
                computer.queueEvent("mouse_drag", computerButton, column, row);
            });
            case "release" -> state.computers.forEach(computer -> {
                computer.queueEvent("monitor_up", computer.getAttachmentName(), computerButton, column, row);
                computer.queueEvent("mouse_up", computerButton, column, row);
            });
            case "char" -> state.computers.forEach(computer -> computer.queueEvent(
                    "char", String.valueOf((char) val)));
            case "key" -> state.computers.forEach(computer -> computer.queueEvent("key", val, false));
            case "key_up" -> state.computers.forEach(computer -> computer.queueEvent("key_up", val));
            default -> {
                return false;
            }
        }
        return true;
    }

    // Get the state
    private State state() {
        synchronized (STATES) {
            State state = STATES.computeIfAbsent(root, ignored -> new State(root));
            return state;
        }
    }

    // Store the current state
    private static final class State {
        // Computers
        private final AttachedComputerSet computers = new AttachedComputerSet();
        // Current terminal
        private final ComputerCraftMonitorTerminal terminal;
        // Text scale
        private int textScale = 2;
        // Current viewport width
        private int pixelWidth = 1;
        // Current viewport height
        private int pixelHeight = 1;

        // Initialize the state
        private State(AccDisplayBlockEntity root) {
            terminal = new ComputerCraftMonitorTerminal(1, 1, true, root::queueDisplayRefresh);
            resize(root.surfacePixelWidth(), root.surfacePixelHeight(), root);
        }

        // Resize the state
        private void resize(int pixelWidth, int pixelHeight, AccDisplayBlockEntity root) {
            this.pixelWidth = Math.max(1, pixelWidth);
            this.pixelHeight = Math.max(1, pixelHeight);
            resizeForScale(root);
        }

        // Resize the scale
        private void resizeForScale(AccDisplayBlockEntity root) {
            double scale = textScale * 0.5D;
            var size = com.rieno.gadgetsandgizmos.lib.script.ScriptTerminalSize.fromPixels(
                    pixelWidth, pixelHeight, scale * com.rieno.gadgetsandgizmos.lib.display.DisplaySurfaceLayout.PIXELS_PER_BLOCK / 64.0D);
            int width = size.width(), height = size.height();
            if (terminal.getWidth() != width || terminal.getHeight() != height) {
                terminal.resizeAndClear(width, height);
                computers.forEach(computer -> computer.queueEvent(
                        "monitor_resize", computer.getAttachmentName()));
                root.queueDisplayRefresh();
            }
        }
    }
}

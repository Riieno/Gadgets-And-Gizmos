package com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps;

import com.rieno.gadgetsandgizmos.lib.client.tablet.PaintedDeviceCardsRenderer;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientContext;
import com.rieno.gadgetsandgizmos.lib.client.ui.ColorPickerModal;
import net.minecraft.resources.ResourceLocation;

// Map painted device cards to the existing pairing and remote-controller sessions
public final class RemoteDesktop extends PaintedDeviceCardsRenderer{
    private static final ResourceLocation ARTWORK = ResourceLocation.fromNamespaceAndPath("createthrusters", "textures/gui/apps/screens/redstone.png");
    private final com.rieno.gadgetsandgizmos.lib.client.tablet.PortableDisplayRenderer portable = new com.rieno.gadgetsandgizmos.lib.client.tablet.PortableDisplayRenderer(ARTWORK);
    private static final class State implements com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState{
        com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState cards, display;
        @Override public net.minecraft.nbt.CompoundTag saveDraft(){ return cards.saveDraft(); }
        @Override public void loadDraft(net.minecraft.nbt.CompoundTag tag){ cards.loadDraft(tag); }
    }
    @Override protected java.util.List<View> views(){ return java.util.List.of(View.CONTROL, View.GRAPH, View.PLOT, View.DISPLAY); }
    @Override public com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState createScreenState(){ var state = new State(); state.cards = super.createScreenState(); state.display = portable.createScreenState(); return state; }
    @Override public void render(TabletAppClientContext ctx, com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState raw){ var state = (State)raw; if(ctx.data().getBoolean("PortableMode")) portable.render(ctx, state.display); else super.render(ctx, state.cards); }
    @Override public boolean mouseClicked(TabletAppClientContext ctx, com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState raw, double x, double y, int button){ var state = (State)raw; return ctx.data().getBoolean("PortableMode") ? portable.mouseClicked(ctx, state.display, x, y, button) : super.mouseClicked(ctx, state.cards, x, y, button); }
    @Override public boolean mouseScrolled(TabletAppClientContext ctx, com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState raw, double x, double y, double dx, double dy){ var state = (State)raw; return ctx.data().getBoolean("PortableMode") ? portable.mouseScrolled(ctx, state.display, x, y, dx, dy) : super.mouseScrolled(ctx, state.cards, x, y, dx, dy); }
    @Override public boolean mouseDragged(TabletAppClientContext ctx, com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState raw, double x, double y, int button, double dx, double dy){ var state = (State)raw; return ctx.data().getBoolean("PortableMode") ? portable.mouseDragged(ctx, state.display, x, y, button, dx, dy) : super.mouseDragged(ctx, state.cards, x, y, button, dx, dy); }
    @Override public boolean mouseReleased(TabletAppClientContext ctx, com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState raw, double x, double y, int button){ var state = (State)raw; return ctx.data().getBoolean("PortableMode") ? portable.mouseReleased(ctx, state.display, x, y, button) : super.mouseReleased(ctx, state.cards, x, y, button); }
    @Override public boolean keyPressed(TabletAppClientContext ctx, com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState raw, int key, int scan, int mods){ var state = (State)raw; return ctx.data().getBoolean("PortableMode") ? portable.keyPressed(ctx, state.display, key, scan, mods) : super.keyPressed(ctx, state.cards, key, scan, mods); }
    @Override public boolean chatTyped(TabletAppClientContext ctx, com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState raw, char ch, int mods){ var state = (State)raw; return ctx.data().getBoolean("PortableMode") ? portable.chatTyped(ctx, state.display, ch, mods) : super.chatTyped(ctx, state.cards, ch, mods); }
    @Override public boolean keyReleased(TabletAppClientContext ctx, com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientState raw, int key, int scan, int mods){ var state = (State)raw; return ctx.data().getBoolean("PortableMode") ? portable.keyReleased(ctx, state.display, key, scan, mods) : super.keyReleased(ctx, state.cards, key, scan, mods); }
    public RemoteDesktop(){ this(null); }
    public RemoteDesktop(ColorPickerModal.TextureAppearance colors){ super(ARTWORK, colors); }

    @Override protected void addDevice(TabletAppClientContext ctx){ ctx.actions().send("begin_reader", ""); }
    @Override protected void renameDevice(TabletAppClientContext ctx, String key, String name){ ctx.actions().send("rename_controller", key + "|" + name); }
    @Override protected void removeDevice(TabletAppClientContext ctx, String key){ ctx.actions().send("remove_controller", key); }
    @Override protected void colorDevice(TabletAppClientContext ctx, String key, int color){
        ctx.actions().send("controller_color", key + "|" + String.format(java.util.Locale.ROOT, "%06X", color & 0xFFFFFF));
    }
    @Override protected void openDevice(TabletAppClientContext ctx, String key, View view){
        ctx.actions().send(switch(view){ case CONTROL -> "remote_control"; case GRAPH -> "open_graph"; case PLOT -> "open_plotter"; case DISPLAY -> "display_open"; }, key);
    }
}

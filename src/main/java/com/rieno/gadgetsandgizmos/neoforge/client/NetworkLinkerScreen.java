package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.content.NetworkLinkerItem;
import com.rieno.gadgetsandgizmos.content.NetworkLinkerMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

// Keep cassette insertion on a normal inventory menu and reuse the established target editor.
public final class NetworkLinkerScreen extends AbstractContainerScreen<NetworkLinkerMenu>{
    private static final net.minecraft.resources.ResourceLocation BACKGROUND = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
            "createthrusters", "textures/gui/generic_with_inventory_small.png");
    private Button edit;
    private Button networks;
    private com.rieno.gadgetsandgizmos.lib.client.ui.StorageNetworkEditor networkEditor;
    public NetworkLinkerScreen(NetworkLinkerMenu menu, Inventory inventory, Component title){
        super(menu, inventory, title);
        imageWidth = NetworkLinkerMenu.WIDTH;
        imageHeight = NetworkLinkerMenu.HEIGHT;
        inventoryLabelX = NetworkLinkerMenu.LAYOUT.inventoryX(); inventoryLabelY = 130;
    }

    @Override protected void init(){
        super.init();
        edit = addRenderableWidget(new com.rieno.gadgetsandgizmos.lib.client.ui.PaintedButton(leftPos + 9, topPos + 103, 94, 18,
                Component.translatable("item.createthrusters.network_linker.edit"), button -> {
            if(!canEdit()) return;
            ItemStack snapshot = menu.carrier().copy();
            var hand = menu.hand();
            minecraft.player.closeContainer();
            minecraft.setScreen(new ContraptionNetworkLinkerScreen(hand, snapshot));
        }, this::paintButton));
        networks = addRenderableWidget(new com.rieno.gadgetsandgizmos.lib.client.ui.PaintedButton(leftPos + 109, topPos + 103, 91, 18,
                Component.literal("Networks"), button -> openNetworks(), this::paintButton));
        addRenderableWidget(new com.rieno.gadgetsandgizmos.lib.client.ui.PaintedButton(leftPos + 210, topPos + 100, 25, 24,
                Component.literal("Close"), button -> onClose(), (graphics, button, hovered, partial) -> {
                    if(hovered) graphics.fill(button.getX() + 2, button.getY() + 2, button.getX() + button.getWidth() - 2,
                            button.getY() + button.getHeight() - 2, 0x22FFFFFF);
                }));
    }

    private void openNetworks(){
        if(!canEdit()) return;
        var carrier = menu.carrier().copy();
        var targets = com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerData.readClientTargets(carrier);
        var entries = new java.util.ArrayList<com.rieno.gadgetsandgizmos.lib.client.ui.StorageNetworkEditor.Member>();
        for(var target : targets){
            if(target.mode() != com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerData.LinkMode.SCM) continue;
            String dimension = target.dimension().isBlank() ? minecraft.level.dimension().location().toString() : target.dimension();
            String detail = dimension;
            if(dimension.equals(minecraft.level.dimension().location().toString())){
                var position = com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.toWorldPosition(minecraft.level, target.blockPos(), target.blockPos().getCenter());
                detail += " " + net.minecraft.core.BlockPos.containing(position).toShortString();
            }
            entries.add(new com.rieno.gadgetsandgizmos.lib.client.ui.StorageNetworkEditor.Member(
                    com.rieno.gadgetsandgizmos.content.SmartStorageNetworks.identity(dimension, target.subLevelId(), target.blockPos()),
                    target.label().isBlank() ? target.blockId() : target.label(), detail));
        }
        var initial = com.rieno.gadgetsandgizmos.content.SmartStorageNetworks.groups(carrier, true).toTag();
        networkEditor = CTStorageNetworkAppearance.editor(font, initial, entries, groups -> {
            var root = com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerData.writeClientEditRoot(carrier, targets,
                    com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerData.readClientAreas(carrier),
                    com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerData.getClientEditMode(carrier),
                    com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerData.getClientTargetMode(carrier));
            root.put("StorageNetworks", groups);
            com.rieno.gadgetsandgizmos.lib.client.PayloadTransferClient.send(com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL,
                    new com.rieno.gadgetsandgizmos.neoforge.network.ContraptionNetworkLinkerSyncPayload(menu.hand(), root));
        }, () -> networkEditor = null);
    }

    @Override protected void containerTick(){
        super.containerTick();
        edit.active = canEdit();
        networks.active = canEdit();
    }

    private boolean canEdit(){
        return menu.hasStorage() && NetworkLinkerItem.canEdit(menu.carrier())
                && com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerData.getLinkerId(menu.carrier()) != null
                && com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerData.hasClientData(menu.carrier());
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial){
        super.render(graphics, networkEditor == null ? mouseX : Integer.MIN_VALUE, networkEditor == null ? mouseY : Integer.MIN_VALUE, partial);
        if(networkEditor != null){
            try(var layer = com.rieno.gadgetsandgizmos.lib.client.ui.GuiRenderLayer.push(graphics, 900)){
                networkEditor.render(graphics, width, height, mouseX, mouseY, partial);
            }
        }else renderTooltip(graphics, mouseX, mouseY);
    }

    @Override public boolean mouseClicked(double x, double y, int button){ return networkEditor == null ? super.mouseClicked(x, y, button) : networkEditor.mouseClicked(x, y, button); }
    @Override public boolean mouseReleased(double x, double y, int button){ return networkEditor == null ? super.mouseReleased(x, y, button) : networkEditor.mouseReleased(x, y, button); }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy){ return networkEditor == null ? super.mouseDragged(x, y, button, dx, dy) : networkEditor.mouseDragged(x, y, button); }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy){ return networkEditor == null ? super.mouseScrolled(x, y, dx, dy) : networkEditor.mouseScrolled(x, y, dy); }
    @Override public boolean keyPressed(int key, int scan, int modifiers){ return networkEditor == null ? super.keyPressed(key, scan, modifiers) : networkEditor.keyPressed(key, scan, modifiers); }
    @Override public boolean charTyped(char ch, int modifiers){ return networkEditor == null ? super.charTyped(ch, modifiers) : networkEditor.charTyped(ch, modifiers); }
    @Override public boolean keyReleased(int key, int scan, int modifiers){ return networkEditor != null || super.keyReleased(key, scan, modifiers); }
    @Override public void onClose(){ if(networkEditor != null){ networkEditor = null; return; } super.onClose(); }

    private void paintButton(GuiGraphics graphics, Button button, boolean hovered, float partial){
        CTAnalogueControllerAppearance.STYLE.renderTextButton(graphics, font, button.getX(), button.getY(), button.getWidth(), button.getHeight(),
                button.getMessage(), hovered, button.active, false);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY){
        graphics.drawString(font, title, 5, 3, 0xFFFFFFFF, true);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF303030, false);
        graphics.drawCenteredString(font, Component.translatable("item.createthrusters.cassette"), NetworkLinkerMenu.LAYOUT.storageX() + 8, 30, 0xFFF3EEE4);
    }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY){
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight, imageWidth, imageHeight);
        // The cassette uses the same painted slot pixels as the inventory beneath it.
        graphics.blit(BACKGROUND, leftPos + NetworkLinkerMenu.LAYOUT.storageX() - 1, topPos + NetworkLinkerMenu.LAYOUT.storageY() - 1,
                34, 141, 18, 18, imageWidth, imageHeight);
        graphics.pose().pushPose();
        try{
            graphics.pose().translate(leftPos + 154, topPos + 41, 0);
            graphics.pose().scale(2.25F, 2.25F, 2.25F);
            graphics.renderItem(menu.carrier(), 0, 0);
        }finally{ graphics.pose().popPose(); }
    }
}

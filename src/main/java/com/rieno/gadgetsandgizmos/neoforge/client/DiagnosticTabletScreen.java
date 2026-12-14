package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.text.LocalizedText;
import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletApps;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletBlockEntity;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletData;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletItem;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletSettingsApp;
import com.rieno.gadgetsandgizmos.content.SmartContainerMenu;
import com.rieno.gadgetsandgizmos.content.SmartContainerManifest;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletMenuInventory;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletLayout;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletLauncherLayout;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletLauncherResources;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAppDefinition;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAppUsage;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAppRegistry;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletTabDefinition;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletInteractionMode;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientContext;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientRegistry;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientRenderer;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientSession;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientSurface;
import com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientUi;
import com.rieno.gadgetsandgizmos.lib.client.ui.ItemPickerScreen;
import com.rieno.gadgetsandgizmos.lib.client.ui.PaintedSelectionModal;
import com.rieno.gadgetsandgizmos.lib.client.ui.GuiRenderLayer;
import com.rieno.gadgetsandgizmos.neoforge.network.DiagnosticTabletActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.fml.ModList;

import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

// Run the tablet desktop and keep every app inside its own saved workspace
public final class DiagnosticTabletScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static final int PANEL_WIDTH = 492;
    private static final int PANEL_HEIGHT = 286;
    private static final int STATUS_BAR_HEIGHT = 31;
    private static final int CONTENT_MARGIN = 18;
    private static final int REDSTONE_MODAL_FIRST_SLOT_X = 42;
    private static final int REDSTONE_MODAL_SECOND_SLOT_X = 42;
    private static final int REDSTONE_MODAL_FIRST_SLOT_Y = 116;
    private static final int REDSTONE_MODAL_SECOND_SLOT_Y = 150;
    private static final int REDSTONE_MODAL_INVENTORY_X = 246;
    private static final int REDSTONE_MODAL_INVENTORY_Y = 116;
    private static final int REDSTONE_MODAL_INVENTORY_SLOT_SIZE = 18;
    private static final int[] REDSTONE_CONTROL_COLORS = {
            0xF44336, 0xFF9800, 0xFFEB3B, 0x4CAF50,
            0x03A9F4, 0x3F51B5, 0x9C27B0, 0xE91E63
    };
    private static final Set<String> READER_ACTIONS = Set.of(
            "landing_zone", "map_target", "test_target", "add_waypoint", "bind_channel", "nfc_scan");
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            DEFAULTS
                                                       #################
                                                           Variables
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Tracks whether placed is set
    private final boolean placed;
    private boolean smartContainer;
    // Tracks whether projected is set
    private final boolean projected;
    // Hand
    private final InteractionHand hand;
    // Tablet pos
    private final BlockPos tabletPos;
    // Tablet sub-level id
    private final UUID tabletSubLevelId;
    // Source tablet id
    private UUID sourceTabletId;
    // Current diagnostic tablet state
    private DiagnosticTabletData.State state;
    // Current action input
    private EditBox actionInput;
    // Current secondary input
    private EditBox secondaryInput;
    // Current editing action
    private String editingAction = "";
    // Current editing prompt
    private String editingPrompt = "";
    // Current editing value prefix
    private String editingValuePrefix = "";
    // Snapshot refresh tick count
    private int snapshotRefreshTicks;
    // Current home page
    private int homePage;
    // Current redstone page
    private int redstonePage;
    // Tablet app client session
    private final TabletAppClientSession appClientSession = new TabletAppClientSession();
    private boolean appDialogOpen;
    private PaintedSelectionModal frequencyItemPicker;
    // Current redstone editing id
    private String redstoneEditingId = "";
    // Redstone first index
    private int redstoneFirstIndex;
    // Redstone second index
    private int redstoneSecondIndex;
    // Current redstone first ghost
    private ItemStack redstoneFirstGhost = ItemStack.EMPTY;
    // Current redstone second ghost
    private ItemStack redstoneSecondGhost = ItemStack.EMPTY;
    // Tracks whether redstone frequency modal is set
    private boolean redstoneFrequencyModal;
    // Current redstone frequency target
    private int redstoneFrequencyTarget;
    // Current redstone mode
    private String redstoneMode = "button";
    // Redstone strength
    private int redstoneStrength = 15;
    // Journey start
    private String journeyFrom = "";
    // Journey destination
    private String journeyTo = "";
    // Current journey picker
    private String journeyPicker = "";
    // Current journey picker scroll
    private int journeyPickerScroll;
    private UUID scmPermissionsSelected;
    private int scmPermissionsScroll;
    // Current nfc property scroll
    private int nfcPropertyScroll;
    // Current observed registry revision
    private long observedRegistryRevision = -1L;
    // Current observed selected definition
    private TabletAppDefinition observedSelectedDefinition;
    // Current left
    private int left;
    // Current top
    private int top;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the diagnostic tablet
    @SuppressWarnings("unchecked")
    private DiagnosticTabletScreen(boolean placed, boolean projected, InteractionHand hand,
                                   BlockPos tabletPos, UUID tabletSubLevelId,
                                   DiagnosticTabletData.State state) {
        this((M)new TabletOverlayMenu(), clientInventory(), placed, projected, hand, tabletPos, tabletSubLevelId, state);
    }

    private DiagnosticTabletScreen(M menu, Inventory inventory, boolean placed, boolean projected, InteractionHand hand,
                                   BlockPos tabletPos, UUID tabletSubLevelId, DiagnosticTabletData.State state){
        super(menu, inventory, Component.translatable("screen.createthrusters.diagnostic_tablet"));
        imageWidth = PANEL_WIDTH;
        imageHeight = PANEL_HEIGHT;
        this.placed = placed;
        this.projected = projected;
        this.hand = hand;
        this.tabletPos = tabletPos;
        this.tabletSubLevelId = tabletSubLevelId;
        DiagnosticTabletData.State resolved = state == null ? DiagnosticTabletData.State.DEFAULT : state;
        this.sourceTabletId = resolved.tabletId() == null ? UUID.randomUUID() : resolved.tabletId();
        this.state = resolved.tabletId() == null ? resolved.withTabletId(sourceTabletId) : resolved;
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the client inventory
    private static Inventory clientInventory() {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            throw new IllegalStateException(LocalizedText.get("createthrusters.text.a_player_is_required_to_open_the_smart_tablet"));
        }
        return player.getInventory();
    }

    // Open the item
    public static void openItem(InteractionHand hand, ItemStack stack) {
        DiagnosticTabletApps.register();
        DiagnosticTabletData.ensureTabletId(stack);
        Minecraft.getInstance().setScreen(new DiagnosticTabletScreen(false, false, hand,
                BlockPos.ZERO, null, DiagnosticTabletData.read(stack)));
    }

    // Resolve Reader completion before inventory synchronization reaches the held item
    public static void openReaderResult(InteractionHand hand, ItemStack stack, UUID tabletId){
        if(!(stack.getItem() instanceof DiagnosticTabletItem)) return;
        var state = DiagnosticTabletData.read(stack);
        if(tabletId == null || !tabletId.equals(state.tabletId())) return;
        DiagnosticTabletData.write(stack, state.withMode(TabletInteractionMode.STANDARD, ""));
        openItem(hand, stack);
    }

    // Ask for a schematic name after Reader mode selects the source ship
    public static void openSchematicSave(InteractionHand hand, ItemStack stack, UUID tabletId, UUID sourceId){
        if(!(stack.getItem() instanceof DiagnosticTabletItem) || sourceId == null) return;
        DiagnosticTabletData.State state = DiagnosticTabletData.read(stack);
        if(tabletId != null && !tabletId.equals(state.tabletId())) return;
        DiagnosticTabletApps.register();
        state = state.withApp(com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.DIGISABLE.id(), "schematics")
                .withMode(TabletInteractionMode.STANDARD, "");
        DiagnosticTabletData.write(stack, state);
        DiagnosticTabletScreen screen = new DiagnosticTabletScreen(false, false, hand, BlockPos.ZERO, null, state);
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(screen);
        screen.appDialogOpen = true;
        minecraft.setScreen(new ControllerTextInputScreen(screen, Component.translatable("block.createthrusters.diagnostic_tablet"),
                Component.translatable("createthrusters.text.schematic_filename"), "assembly",
                name -> screen.sendClientAppAction("export", sourceId + "|" + name), 64));
    }

    // Open the block
    public static void openBlock(DiagnosticTabletBlockEntity tablet) {
        DiagnosticTabletApps.register();
        Minecraft.getInstance().setScreen(new DiagnosticTabletScreen(true, false,
                InteractionHand.MAIN_HAND, tablet.getBlockPos(),
                SimulatedHelper.getContainingSubLevelId(tablet), tablet.state()));
    }

    // Host the dedicated container app without adding it to the tablet catalogue
    static DiagnosticTabletScreen containerScreen(net.minecraft.world.level.block.entity.BlockEntity target, boolean projected){
        com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppClientRegistry.registerIfAbsent(
                com.rieno.gadgetsandgizmos.content.SmartContainerManifest.ID, new SmartContainerManifestRenderer());
        DiagnosticTabletScreen screen = new DiagnosticTabletScreen(true, projected, InteractionHand.MAIN_HAND,
                target.getBlockPos(), SimulatedHelper.getContainingSubLevelId(target),
                com.rieno.gadgetsandgizmos.content.SmartContainerTablets.state(target));
        screen.smartContainer = true;
        return screen;
    }

    // Open the mounted app in the same desktop used by its projected screen
    static DiagnosticTabletScreen<SmartContainerMenu> containerScreen(SmartContainerMenu menu, Inventory inventory, Component title){
        TabletAppClientRegistry.registerIfAbsent(SmartContainerManifest.ID, new SmartContainerManifestRenderer());
        var state = DiagnosticTabletData.State.DEFAULT.withTabletId(menu.tabletId).withApp(SmartContainerManifest.ID, menu.tab());
        var screen = new DiagnosticTabletScreen<SmartContainerMenu>(menu, inventory, true, false, InteractionHand.MAIN_HAND,
                menu.targetPos, menu.subLevelId, state);
        screen.smartContainer = true;
        return screen;
    }

    // Get the projection width
    static int projectionWidth() {
        return PANEL_WIDTH;
    }

    // Get the projection height
    static int projectionHeight() {
        return PANEL_HEIGHT;
    }

    // Get the projection item
    static DiagnosticTabletScreen projectionItem(InteractionHand hand, ItemStack stack) {
        DiagnosticTabletApps.register();
        DiagnosticTabletData.ensureTabletId(stack);
        return new DiagnosticTabletScreen(false, true, hand, BlockPos.ZERO, null,
                DiagnosticTabletData.read(stack));
    }

    // Get the projection block
    static DiagnosticTabletScreen projectionBlock(DiagnosticTabletBlockEntity tablet) {
        DiagnosticTabletApps.register();
        return new DiagnosticTabletScreen(true, true, InteractionHand.MAIN_HAND,
                tablet.getBlockPos(), SimulatedHelper.getContainingSubLevelId(tablet), tablet.state());
    }

    // Initialize the diagnostic tablet
    @Override
    protected void init() {
        appDialogOpen = false;
        super.init();
        DiagnosticTabletApps.register();
        if(com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.MANIFEST.id().equals(state.app())){
            state = state.withMode(TabletInteractionMode.STANDARD, "");
        }
        left = leftPos;
        top = topPos;
        if (!isHome() && selectedApp() == null) {
            state = state.withApp(DiagnosticTabletData.appId("home"), "");
        }
        actionInput = new EditBox(font, left + CONTENT_MARGIN + 10,
                top + PANEL_HEIGHT - 66, PANEL_WIDTH - CONTENT_MARGIN * 2 - 104, 18,
                Component.translatable("createthrusters.text.tablet_action_value"));
        actionInput.setMaxLength(192);
        actionInput.setVisible(!editingAction.isBlank());
        if (!editingAction.isBlank()) {
            actionInput.setHint(Component.literal(placeholder(editingAction)));
        }
        addRenderableWidget(actionInput);
        secondaryInput = new EditBox(font, left + CONTENT_MARGIN + 10,
                top + PANEL_HEIGHT - 43, PANEL_WIDTH - CONTENT_MARGIN * 2 - 104, 18,
                Component.translatable("createthrusters.text.secondary_tablet_value"));
        secondaryInput.setMaxLength(192);
        secondaryInput.setVisible(false);
        addRenderableWidget(secondaryInput);
        if (!editingAction.isBlank()) setInitialFocus(actionInput);
        reqActiveAppSnapshot();
    }

    // Update the container
    @Override
    protected void containerTick() {
        super.containerTick();
        reconcileSourceTablet();
        if(menu instanceof SmartContainerMenu storage && !state.tab().equals(storage.tab())){
            state = state.withApp(SmartContainerManifest.ID, storage.tab());
            reqActiveAppSnapshot();
        }
        if (!isHome() && ++snapshotRefreshTicks >= 20) {
            snapshotRefreshTicks = 0;
            reqActiveAppSnapshot();
        }
    }

    // Draw the background
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    // Draw the bg
    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
    }

    // Draw the labels
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                              MAIN
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Draw the diagnostic tablet
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if(frequencyItemPicker != null && frequencyItemPicker.isOpen()){
            try(var layer = GuiRenderLayer.push(graphics, 700)){
                frequencyItemPicker.render(graphics, font, width, height, mouseX, mouseY);
            }
            return;
        }
        reconcileRuntimeApps();
        graphics.fillGradient(0, 0, width, height, 0xE0050910, 0xE00D1420);
        boolean paintedFrame = ownsTabletSurface(selectedApp());
        if(!paintedFrame){
            TabletLauncherResources.render(graphics, launcherTexture(), left, top, PANEL_WIDTH, PANEL_HEIGHT);
            if(!isHome()){
                graphics.fill(left + 3, top + STATUS_BAR_HEIGHT, left + PANEL_WIDTH - 3,
                        top + PANEL_HEIGHT - 3, 0xFF101B2B);
            }
            renderStatusBar(graphics);
        }
        if (isHome()) renderHome(graphics, mouseX, mouseY);
        else renderApp(graphics, mouseX, mouseY);
        if(paintedFrame) renderStatusBar(graphics);
        renderNavigationBar(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderRedstoneInventoryTooltip(graphics, mouseX, mouseY);
        if(menu instanceof SmartContainerMenu storage && storage.storageTab()) renderTooltip(graphics, mouseX, mouseY);
    }

    // Draw the status bar
    private void renderStatusBar(GuiGraphics graphics) {
        TabletLayout.Rect bar = TabletLauncherLayout.statusBar(launcherBounds());
        int y = bar.top() + (bar.height() - font.lineHeight) / 2;
        String clock = minecraftTime();
        String mode = smartContainer ? "CONTAINER" : placed ? "PLACED" : state.mode().name();
        int notifications = notificationCount();
        if(notifications > 0) mode += " · ! " + notifications;
        int modeLeft = bar.left() + bar.width() - font.width(mode);
        graphics.drawString(font, clock, bar.left(), y, 0xFFF3F7FC, true);
        graphics.drawString(font, mode, modeLeft, y, 0xFFF3F7FC, true);
        int infoLeft = bar.left() + font.width(clock) + 14;
        var playback = titlebarPlayback();
        if(playback.discId() != null && (!playback.finished(minecraft.level.getGameTime()))){
            var track = com.rieno.gadgetsandgizmos.lib.media.MusicDiscCatalog.resolve(minecraft.level.registryAccess(), playback.discId());
            var layout = com.rieno.gadgetsandgizmos.lib.client.tablet.MediaTitlebar.layout(infoLeft, bar.top(), Math.max(1, modeLeft - infoLeft - 12), bar.height());
            com.rieno.gadgetsandgizmos.lib.client.tablet.MediaTitlebar.draw(graphics, font, layout,
                    track == null ? Component.literal(playback.discId().getPath()) : track.title(), playback.playing());
            return;
        }
        String info = worldStatus();
        if(!placed){
            String prompt = com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.DIGISABLE.id().equals(state.app())
                    ? LocalizedText.get("createthrusters.text.browse_nearby_sublevels") : com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.MANIFEST.id().equals(state.app())
                    ? LocalizedText.get("createthrusters.text.use_on_a_container_to_inspect_it") : CTActionKeys.TABLET_MODE.hint("createthrusters.controls.tablet.mode").getString();
            info += " · " + prompt;
        }
        graphics.drawString(font, font.plainSubstrByWidth(info, Math.max(0, modeLeft - infoLeft - 12)),
                infoLeft, y, 0xFFF3F7FC, true);
    }

    private com.rieno.gadgetsandgizmos.lib.media.MediaPlaybackState titlebarPlayback(){
        if(smartContainer || minecraft == null || minecraft.level == null || minecraft.player == null)
            return com.rieno.gadgetsandgizmos.lib.media.MediaPlaybackState.EMPTY;
        if(placed){
            if(SimulatedHelper.findLoadedBlockEntityExact(minecraft.level, tabletSubLevelId, tabletPos) instanceof DiagnosticTabletBlockEntity tablet
                    && java.util.Objects.equals(sourceTabletId, tablet.state().tabletId())) return tablet.playback();
        }else{
            var stack = minecraft.player.getItemInHand(hand);
            if(stack.getItem() instanceof DiagnosticTabletItem && java.util.Objects.equals(sourceTabletId, DiagnosticTabletData.read(stack).tabletId()))
                return com.rieno.gadgetsandgizmos.content.DiagnosticTabletMediaApp.readPlayback(stack);
        }
        return com.rieno.gadgetsandgizmos.lib.media.MediaPlaybackState.EMPTY;
    }

    private boolean titlebarClick(double x, double y){
        var playback = titlebarPlayback();
        if(playback.discId() == null || playback.finished(minecraft.level.getGameTime())) return false;
        var bar = TabletLauncherLayout.statusBar(launcherBounds());
        String mode = placed ? "PLACED" : state.mode().name();
        int notifications = notificationCount();
        if(notifications > 0) mode += " \u00b7 ! " + notifications;
        int start = bar.left() + font.width(minecraftTime()) + 14;
        int end = bar.left() + bar.width() - font.width(mode) - 12;
        String action = com.rieno.gadgetsandgizmos.lib.client.tablet.MediaTitlebar.layout(start, bar.top(), Math.max(1, end - start), bar.height()).action(x, y);
        if(action.isBlank()) return false;
        var app = DiagnosticTabletData.appId("media");
        if(action.equals("open")) select(app, "player");
        else PacketDistributor.sendToServer(new DiagnosticTabletActionPayload(placed, hand, tabletPos, tabletSubLevelId,
                sourceTabletId, app, "player", "background_" + action, ""));
        return true;
    }

    // Draw the home
    private void renderHome(GuiGraphics graphics, int mouseX, int mouseY) {
        TabletLayout.Bounds bounds = launcherBounds();
        List<TabletAppDefinition> apps = installedApps();
        int pageCount = TabletLauncherLayout.pageCount(apps.size());
        homePage = Math.max(0, Math.min(homePage, pageCount - 1));
        if(pageCount > 1){
            TabletLayout.Rect prev = TabletLauncherLayout.pageButton(bounds, false);
            TabletLayout.Rect next = TabletLauncherLayout.pageButton(bounds, true);
            graphics.drawCenteredString(font, "‹", prev.left() + prev.width() / 2, prev.top(), 0xFFF3F7FC);
            graphics.drawCenteredString(font, (homePage + 1) + " / " + pageCount,
                    left + PANEL_WIDTH / 2, prev.top(), 0xFFF3F7FC);
            graphics.drawCenteredString(font, "›", next.left() + next.width() / 2, next.top(), 0xFFF3F7FC);
        }
        if(apps.isEmpty()){
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.no_tablet_apps_are_registered"),
                    contentLeft(), top + 96, contentWidth(), AdvancedControllerV2Theme.DANGER);
        }
        int firstApp = homePage * TabletLauncherLayout.APPS_PER_PAGE;
        for(int visible = 0; visible < TabletLauncherLayout.APPS_PER_PAGE && firstApp + visible < apps.size(); visible++){
            renderLauncherIcon(graphics, mouseX, mouseY, apps.get(firstApp + visible),
                    TabletLauncherLayout.app(bounds, visible));
        }
        List<TabletAppDefinition> quickLaunch = quickLaunchApps(apps);
        for(int idx = 0; idx < quickLaunch.size(); idx++){
            renderLauncherIcon(graphics, mouseX, mouseY, quickLaunch.get(idx),
                    TabletLauncherLayout.quickLaunch(bounds, idx));
        }
    }

    // Draw app controls without repainting the launcher artwork
    private void renderLauncherIcon(GuiGraphics graphics, int mouseX, int mouseY,
                                    TabletAppDefinition app, TabletLayout.Rect rect){
        int size = rect.width();
        if(rect.contains(mouseX, mouseY)) graphics.fill(rect.left() - 3, rect.top() - 3,
                rect.left() + rect.width() + 3, rect.top() + rect.height() + 1, 0x443D5A78);
        drawAppIcon(graphics, app, rect.left(), rect.top(), size);
        int notifications = notificationCount(app.id());
        if(notifications > 0){
            String count = Integer.toString(Math.min(99, notifications));
            int badgeWidth = Math.max(13, font.width(count) + 6);
            AdvancedControllerV2Theme.drawRoundedRect(graphics, rect.left() + size - badgeWidth + 3,
                    rect.top() - 4, badgeWidth, 12, 6, 0xFFE3A64B);
            graphics.drawCenteredString(font, count, rect.left() + size - badgeWidth / 2 + 3,
                    rect.top() - 2, 0xFF071017);
        }
        graphics.drawCenteredString(font, font.plainSubstrByWidth(app.title().getString(), size + 28),
                rect.left() + size / 2, rect.top() + size + 3, 0xFFF5F8FC);
    }

    // Draw the app
    private void renderApp(GuiGraphics graphics, int mouseX, int mouseY) {
        // -----------------------------------------------------APP HEADER-----------------------------------------------------
        TabletAppDefinition app = selectedApp();
        if (app == null) return;
        int contentLeft = contentLeft();
        int contentWidth = contentWidth();
        TabletAppClientRenderer renderer = TabletAppClientRegistry.renderer(app.id());
        if (renderer == null || !renderer.ownsAppSurface()) {
            drawAppIcon(graphics, app, contentLeft, top + 34, 20);
            graphics.drawString(font, app.title(), contentLeft + 27, top + 40,
                    AdvancedControllerV2Theme.PRIMARY, false);
            int notifications = notificationCount(app.id());
            if (notifications > 0) {
                String label = notifications + " notification" + (notifications == 1 ? "" : "s");
                graphics.drawString(font, label, contentLeft + 27, top + 52,
                        0xFFE3A64B, false);
            }
            if (!placed && usesReaderMode(app)) {
                drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 92,
                        top + 34, 92, 18, state.mode() == TabletInteractionMode.READER
                                ? LocalizedText.get("createthrusters.text.reader_active") : LocalizedText.get("createthrusters.text.reader_mode"), app.accentColor());
            }
            renderTabs(graphics, mouseX, mouseY, app, contentLeft, contentWidth);
        }
        // -----------------------------------------------------BUILT IN APPS-----------------------------------------------------
        if (isBuiltInApp(app, "rdp") && renderer == null) {
            renderRdpNativeApp(graphics, mouseX, mouseY, app, contentLeft, contentWidth);
            if (!editingAction.isBlank()) renderInlineEditor(graphics, mouseX, mouseY, contentLeft, contentWidth);
            return;
        }
        if (isBuiltInApp(app, "journey")) {
            renderJourneyNativeApp(graphics, mouseX, mouseY, app, contentLeft, contentWidth);
            if (!editingAction.isBlank()) renderInlineEditor(graphics, mouseX, mouseY, contentLeft, contentWidth);
            return;
        }
        if (isBuiltInApp(app, "block360") && (renderer == null || !"circle".equals(activeTab(app).id()))) {
            renderBlock360NativeApp(graphics, mouseX, mouseY, app, contentLeft, contentWidth);
            if (!editingAction.isBlank()) {
                renderInlineEditor(graphics, mouseX, mouseY, contentLeft, contentWidth);
            }
            return;
        }
        if (isBuiltInApp(app, "redstone_link") && renderer == null) {
            renderRedstoneNativeApp(graphics, mouseX, mouseY, app, contentLeft, contentWidth);
            if (!editingAction.isBlank() && !"redstone_editor".equals(editingAction)) {
                renderInlineEditor(graphics, mouseX, mouseY, contentLeft, contentWidth);
            }
            return;
        }
        if (isBuiltInApp(app, "scm")) {
            renderScmApp(graphics, mouseX, mouseY, app, contentLeft, contentWidth);
            if (!editingAction.isBlank()) renderInlineEditor(graphics, mouseX, mouseY, contentLeft, contentWidth);
            return;
        }
        if (isBuiltInApp(app, "gg_auto") && renderer == null) {
            renderAutoApp(graphics, mouseX, mouseY, app, contentLeft, contentWidth);
            if (!editingAction.isBlank()) renderInlineEditor(graphics, mouseX, mouseY, contentLeft, contentWidth);
            return;
        }
        if (isBuiltInApp(app, "nfc") && renderer == null) {
            renderNfcApp(graphics, mouseX, mouseY, app, contentLeft, contentWidth);
            return;
        }
        if (renderer != null) {
            renderer.render(clientAppContext(app, graphics, mouseX, mouseY),
                    appClientSession.stateFor(app.id(), renderer));
            return;
        }
        TabletTabDefinition tab = activeTab(app);
        List<String> visibleActions = visibleActions(tab);
        int actionTop = top + 88;
        int actionColumns = visibleActions.size() > 8 ? 3 : 2;
        int actionGap = 5;
        int actionWidth = (contentWidth - actionGap * (actionColumns - 1)) / actionColumns;
        int actionIndex = 0;
        for (String action : visibleActions) {
            int x = contentLeft + actionIndex % actionColumns * (actionWidth + actionGap);
            int y = actionTop + actionIndex / actionColumns * 29;
            if (y > top + PANEL_HEIGHT - 91) break;
            drawActionButton(graphics, mouseX, mouseY, x, y, actionWidth,
                    label(action), app.accentColor());
            actionIndex++;
        }

        int footerY = top + PANEL_HEIGHT - 88;
        if (surfaceProjection() && visibleActions.size() != tab.actions().size()) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.sneak_use_the_tablet_to_edit_text_actions"),
                    contentLeft, footerY, AdvancedControllerV2Theme.MUTED, false);
        } else if (!placed && tab.actions().stream().anyMatch(this::readerAction)) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.reader_actions_close_the_tablet_use_it_on_the_target_block"),
                    contentLeft, footerY, AdvancedControllerV2Theme.MUTED, false);
        } else {
            graphics.drawString(font, app.description(), contentLeft, footerY,
                    AdvancedControllerV2Theme.MUTED, false);
        }
        if (!placed && (isBuiltInApp(app, "scm") || isBuiltInApp(app, "rdp"))
                && !state.selections().isEmpty()) {
            drawSmallButton(graphics, mouseX, mouseY, contentLeft, footerY + 15,
                    144, 20, LocalizedText.get("createthrusters.text.push_configured_blocks"), 0xFFFFB74D);
        }
        if (!editingAction.isBlank()) renderInlineEditor(graphics, mouseX, mouseY, contentLeft, contentWidth);
    }

    // Draw the rdp native app
    private void renderRdpNativeApp(GuiGraphics graphics, int mouseX, int mouseY,
                                    TabletAppDefinition app, int contentLeft, int contentWidth) {
        CompoundTag data = appData(app.id());
        ListTag devices = data.getList("Devices", Tag.TAG_COMPOUND);
        String tab = activeTab(app).id();
        if ("settings".equals(tab)) {
            renderPerAppSettings(graphics, mouseX, mouseY, app, contentLeft, contentWidth,
                    LocalizedText.get("createthrusters.text.session_quality"), LocalizedText.get("createthrusters.text.confirm_remote_input"));
            return;
        }
        AdvancedControllerV2Theme.drawRoundedRect(graphics, contentLeft, top + 69,
                contentWidth, 32, 15, 0xCC082B3A);
        graphics.drawString(font, LocalizedText.get("createthrusters.text.your_remote_computers"), contentLeft + 13, top + 78,
                0xFFF5FBFF, false);
        graphics.drawString(font, devices.size() + " paired", contentLeft + 13, top + 89,
                0xFF83DDF0, false);
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 78,
                top + 76, 66, 19, LocalizedText.get("createthrusters.text.refresh"), app.accentColor());
        if (devices.isEmpty()) {
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.no_controllers_paired_switch_this_app_to_reader_mode_then_interact_with_an_advanced_controller"),
                    contentLeft + 16, top + 120, contentWidth - 32, 0xFFB6C8D8);
            return;
        }
        for (int idx = 0; idx < Math.min(3, devices.size()); idx++) {
            CompoundTag device = devices.getCompound(idx);
            int y = top + 108 + idx * 42;
            drawNativeCard(graphics, contentLeft, y, contentWidth, 37,
                    0xFF35505E,
                    inside(mouseX, mouseY, contentLeft, y, contentWidth, 37));
            AdvancedControllerV2Theme.drawRoundedRect(graphics, contentLeft + 9, y + 7,
                    23, 23, 6, device.getBoolean("Online") ? 0xFF154C58 : 0xFF343A43);
            boolean computer = "computer".equals(device.getString("Type"));
            graphics.drawCenteredString(font, computer ? "CC" : "AC", contentLeft + 20, y + 15,
                    device.getBoolean("Online") ? 0xFF6DE1F0 : 0xFF8995A2);
            graphics.drawString(font, font.plainSubstrByWidth(device.getString("Name"), 122),
                    contentLeft + 39, y + 7, 0xFFF2F7FB, false);
            graphics.drawString(font, device.getBoolean("Online") ? LocalizedText.get("createthrusters.text.ready_to_connect") : LocalizedText.get("createthrusters.text.offline"),
                    contentLeft + 39, y + 20,
                    device.getBoolean("Online") ? 0xFF67D7B2 : 0xFF8998A8, false);
            int right = contentLeft + contentWidth;
            if (device.getBoolean("Online")) {
                int controlX = computer ? right - 132 : right - 230;
                drawSmallButton(graphics, mouseX, mouseY, controlX, y + 8,
                        56, 21, LocalizedText.get("createthrusters.text.control"), app.accentColor());
                if (!computer) {
                    drawSmallButton(graphics, mouseX, mouseY, right - 170, y + 8,
                            48, 21, LocalizedText.get("createthrusters.text.graph"), 0xFF536DFE);
                    drawSmallButton(graphics, mouseX, mouseY, right - 118, y + 8,
                            42, 21, LocalizedText.get("createthrusters.text.plot"), 0xFF7E57C2);
                }
            }
            drawSmallButton(graphics, mouseX, mouseY, right - 72, y + 8,
                    34, 21, LocalizedText.get("createthrusters.text.edit"), 0xFF536DFE);
            drawSmallButton(graphics, mouseX, mouseY, right - 34, y + 8,
                    24, 21, "X", 0xFFE57373);
        }
    }

    // Draw the SCM ships
    private void renderScmShips(GuiGraphics graphics, int mouseX, int mouseY,
                                TabletAppDefinition app, int contentLeft, int contentWidth,
                                ListTag targets, CompoundTag selected) {
        graphics.drawString(font, LocalizedText.get("createthrusters.text.bound_ships_and_controllers"), contentLeft, top + 70,
                0xFFF2F5F8, false);
        int listWidth = 176;
        for (int idx = 0; idx < Math.min(5, targets.size()); idx++) {
            CompoundTag row = targets.getCompound(idx);
            int y = top + 86 + idx * 29;
            drawNativeCard(graphics, contentLeft, y, listWidth, 25,
                    row.getBoolean("Selected") ? app.accentColor() : 0xFF455465,
                    inside(mouseX, mouseY, contentLeft, y, listWidth, 25));
            graphics.drawString(font, font.plainSubstrByWidth(row.getString("Name"), 130),
                    contentLeft + 9, y + 8, 0xFFF3F6F9, false);
        }
        int panelX = contentLeft + 187;
        if (selected == null) {
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.select_a_bound_ship_or_use_reader_mode_on_its_controller"),
                    panelX, top + 91, contentWidth - 187, 0xFFAFBBC8);
            return;
        }
        graphics.drawString(font, selected.getString("Name"), panelX, top + 86,
                0xFFFFFFFF, false);
        String[] controls = {LocalizedText.get("createthrusters.text.manual_control"), LocalizedText.get("createthrusters.text.navigate"), LocalizedText.get("createthrusters.text.follow"), LocalizedText.get("createthrusters.text.climb_to_y"),
                LocalizedText.get("createthrusters.text.hover"), LocalizedText.get("createthrusters.text.initialize"), LocalizedText.get("createthrusters.text.dock")};
        for (int idx = 0; idx < controls.length; idx++) {
            int width = 124;
            int x = panelX + idx % 2 * (width + 6);
            int y = top + 105 + idx / 2 * 29;
            drawSmallButton(graphics, mouseX, mouseY, x, y, width, 23,
                    controls[idx], idx == 0 ? 0xFF1565C0 : app.accentColor());
        }
    }

    // Draw the journey native app
    private void renderJourneyNativeApp(GuiGraphics graphics, int mouseX, int mouseY,
                                        TabletAppDefinition app, int contentLeft, int contentWidth) {
        CompoundTag data = appData(app.id());
        String tab = activeTab(app).id();
        if ("settings".equals(tab)) {
            renderPerAppSettings(graphics, mouseX, mouseY, app, contentLeft, contentWidth,
                    LocalizedText.get("createthrusters.text.live_notifications"), LocalizedText.get("createthrusters.text.show_ship_journeys"));
            return;
        }
        if ("saved".equals(tab)) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.saved_journeys"), contentLeft, top + 73, 0xFFFFFFFF, false);
            ListTag saved = data.getList("Saved", Tag.TAG_COMPOUND);
            if (saved.isEmpty()) {
                graphics.drawWordWrap(font, Component.translatable("createthrusters.text.saved_routes_appear_here_for_one_tap_live_updates"),
                        contentLeft, top + 96, contentWidth, 0xFFB7C3CE);
            }
            for (int idx = 0; idx < Math.min(5, saved.size()); idx++) {
                CompoundTag row = saved.getCompound(idx);
                int y = top + 91 + idx * 29;
                drawNativeCard(graphics, contentLeft, y, contentWidth, 25,
                        app.accentColor(), inside(mouseX, mouseY, contentLeft, y, contentWidth, 25));
                graphics.drawString(font, font.plainSubstrByWidth(row.getString("Route"), contentWidth - 55),
                        contentLeft + 10, y + 8, 0xFFF2F7F7, false);
                graphics.drawString(font, "×", contentLeft + contentWidth - 18, y + 8,
                        0xFFFF8A80, false);
            }
            return;
        }
        if ("search".equals(tab)) {
            AdvancedControllerV2Theme.drawRoundedRect(graphics, contentLeft, top + 68,
                    contentWidth, 66, 13, 0xFF241078);
            String from = data.getString("From");
            String to = data.getString("To");
            if (journeyFrom.isBlank()) journeyFrom = from;
            if (journeyTo.isBlank()) journeyTo = to;
            drawJourneyField(graphics, contentLeft + 10, top + 76, 180, "FROM",
                    journeyFrom.isBlank() ? LocalizedText.get("createthrusters.text.choose_origin") : journeyFrom);
            drawJourneyField(graphics, contentLeft + 200, top + 76, 180, "TO",
                    journeyTo.isBlank() ? LocalizedText.get("createthrusters.text.choose_destination") : journeyTo);
            drawSmallButton(graphics, mouseX, mouseY, contentLeft + 390, top + 84,
                    56, 34, LocalizedText.get("createthrusters.text.search"), 0xFF00C7A5);
            if (!journeyFrom.isBlank() && !journeyTo.isBlank()) {
                drawSmallButton(graphics, mouseX, mouseY, contentLeft + 390, top + 119,
                        56, 18, LocalizedText.get("createthrusters.text.save"), 0xFF6650A4);
            }
            if (!journeyPicker.isBlank()) {
                renderJourneyPicker(graphics, mouseX, mouseY, data, contentLeft);
                return;
            }
        }
        ListTag itinerary = data.getList("Itinerary", Tag.TAG_COMPOUND);
        ListTag departures = "search".equals(tab) && !itinerary.isEmpty()
                ? itinerary : data.getList("Departures", Tag.TAG_COMPOUND);
        int listY = "search".equals(tab) ? top + 141 : top + 72;
        graphics.drawString(font, LocalizedText.get("createthrusters.text.live_times"), contentLeft, listY,
                0xFFF2F6FA, false);
        listY += 13;
        if (departures.isEmpty()) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.no_matching_journeys_are_reporting_right_now"),
                    contentLeft, listY + 8, 0xFFABB9C7, false);
            return;
        }
        int rows = "search".equals(tab) ? 3 : 5;
        for (int idx = 0; idx < Math.min(rows, departures.size()); idx++) {
            CompoundTag row = departures.getCompound(idx);
            int y = listY + idx * 27;
            graphics.fill(contentLeft, y, contentLeft + contentWidth, y + 24, 0xEDF7F8FA);
            graphics.drawString(font, formatEta(row.getLong("Eta")), contentLeft + 9, y + 5,
                    0xFF151A21, false);
            String route = row.getString("CurrentStop") + "  →  " + row.getString("Destination");
            graphics.drawString(font, font.plainSubstrByWidth(route, 235), contentLeft + 76, y + 5,
                    0xFF20252C, false);
            graphics.drawString(font, row.getString("Status"), contentLeft + 76, y + 15,
                    0xFF5F6973, false);
            graphics.drawString(font, "›", contentLeft + contentWidth - 15, y + 8,
                    0xFF00A88F, false);
        }
    }

    // Draw the journey picker
    private void renderJourneyPicker(GuiGraphics graphics, int mouseX, int mouseY,
                                     CompoundTag data, int contentLeft) {
        int x = "from".equals(journeyPicker) ? contentLeft + 10 : contentLeft + 200;
        AdvancedControllerV2Theme.drawRoundedRect(graphics, x, top + 121, 180, 106,
                8, 0xFFFAFAFC);
        String filter = actionInput == null ? "" : actionInput.getValue().strip().toLowerCase(Locale.ROOT);
        List<String> choices = new ArrayList<>();
        appendJourneyChoices(choices, data.getList("Docks", Tag.TAG_COMPOUND), filter);
        appendJourneyChoices(choices, data.getList("TrainStations", Tag.TAG_COMPOUND), filter);
        journeyPickerScroll = Mth.clamp(journeyPickerScroll, 0, Math.max(0, choices.size() - 4));
        for (int visible = 0; visible < Math.min(4, choices.size()); visible++) {
            int idx = journeyPickerScroll + visible;
            int y = top + 151 + visible * 18;
            boolean hovered = inside(mouseX, mouseY, x + 4, y - 3, 172, 17);
            if (hovered) graphics.fill(x + 4, y - 3, x + 176, y + 14, 0xFFE4F2EF);
            graphics.drawString(font, font.plainSubstrByWidth(choices.get(idx), 162),
                    x + 9, y, 0xFF182027, false);
        }
        if (choices.size() > 4) {
            int trackY = top + 149;
            int thumbHeight = Math.max(12, 68 * 4 / choices.size());
            int thumbY = trackY + (68 - thumbHeight) * journeyPickerScroll
                    / Math.max(1, choices.size() - 4);
            graphics.fill(x + 174, trackY, x + 177, trackY + 68, 0xFFD7DEE2);
            graphics.fill(x + 174, thumbY, x + 177, thumbY + thumbHeight, 0xFF6D7D86);
        }
    }

    // Add the journey choices
    private static void appendJourneyChoices(List<String> choices, ListTag rows, String filter) {
        for (int idx = 0; idx < rows.size(); idx++) {
            String name = rows.getCompound(idx).getString("Name");
            if (!name.isBlank() && (filter.isBlank()
                    || name.toLowerCase(Locale.ROOT).contains(filter))) choices.add(name);
        }
    }

    // Draw the journey field
    private void drawJourneyField(GuiGraphics graphics, int x, int y, int width,
                                  String caption, String val) {
        AdvancedControllerV2Theme.drawRoundedRect(graphics, x, y, width, 42, 8, 0xFF3D218C);
        graphics.drawString(font, caption, x + 9, y + 7, 0xFFB9A9E6, false);
        graphics.drawString(font, font.plainSubstrByWidth(val, width - 18), x + 9, y + 22,
                0xFFFFFFFF, false);
    }

    // Draw the block360 native app
    private void renderBlock360NativeApp(GuiGraphics graphics, int mouseX, int mouseY,
                                         TabletAppDefinition app, int contentLeft, int contentWidth) {
        CompoundTag data = appData(app.id());
        String tab = activeTab(app).id();
        if ("settings".equals(tab) || "places".equals(tab)) {
            renderPerAppSettings(graphics, mouseX, mouseY, app, contentLeft, contentWidth,
                    LocalizedText.get("createthrusters.text.location_sharing"), LocalizedText.get("createthrusters.text.arrival_alerts"));
            return;
        }
        ListTag friends = data.getList("Friends", Tag.TAG_COMPOUND);
        ListTag pending = data.getList("Pending", Tag.TAG_COMPOUND);
        AdvancedControllerV2Theme.drawRoundedRect(graphics, contentLeft, top + 68,
                286, 166, 14, 0xFF172B2C);
        graphics.fillGradient(contentLeft + 5, top + 73, contentLeft + 281, top + 229,
                0xFF254A42, 0xFF182E3D);
        for (int line = 0; line < 5; line++) {
            int y = top + 84 + line * 27;
            graphics.fill(contentLeft + 9, y, contentLeft + 277, y + 1, 0x334ED4A8);
        }
        for (int idx = 0; idx < Math.min(6, friends.size()); idx++) {
            CompoundTag friend = friends.getCompound(idx);
            int x = contentLeft + 30 + idx % 3 * 86;
            int y = top + 92 + idx / 3 * 70;
            int col = friend.getBoolean("Online") ? app.accentColor() : 0xFF697780;
            AdvancedControllerV2Theme.drawRoundedRect(graphics, x, y, 34, 34, 17, col);
            String initial = friend.getString("Name").isBlank() ? "?"
                    : friend.getString("Name").substring(0, 1).toUpperCase(Locale.ROOT);
            graphics.drawCenteredString(font, initial, x + 17, y + 13, 0xFF10201B);
            graphics.drawCenteredString(font, font.plainSubstrByWidth(friend.getString("Name"), 66),
                    x + 17, y + 39, 0xFFF4FAF7);
            if (friend.getBoolean("Online")) {
                drawSmallButton(graphics, mouseX, mouseY, x - 10, y + 50,
                        54, 16, LocalizedText.get("createthrusters.text.navigate"), 0xFF2E7D32);
            }
        }
        int panelX = contentLeft + 296;
        graphics.drawString(font, LocalizedText.get("createthrusters.text.your_circle"), panelX, top + 72, 0xFFF4F8F6, false);
        graphics.drawString(font, friends.size() + " members", panelX, top + 84,
                0xFF9FB6AE, false);
        if (!surfaceProjection()) {
            drawSmallButton(graphics, mouseX, mouseY, panelX, top + 99,
                    150, 22, LocalizedText.get("createthrusters.text.add_a_person"), app.accentColor());
        }
        if (!pending.isEmpty()) {
            CompoundTag req = pending.getCompound(0);
            drawNativeCard(graphics, panelX, top + 128, 150, 44,
                    app.accentColor(), inside(mouseX, mouseY, panelX, top + 128, 150, 44));
            graphics.drawString(font, font.plainSubstrByWidth(req.getString("Name"), 88),
                    panelX + 8, top + 136, 0xFFF5FAF8, false);
            graphics.drawString(font, LocalizedText.get("createthrusters.text.wants_to_join"), panelX + 8, top + 148, 0xFFAFC0BA, false);
            drawSmallButton(graphics, mouseX, mouseY, panelX + 94, top + 139,
                    49, 20, LocalizedText.get("createthrusters.text.accept"), app.accentColor());
        }
        drawSmallButton(graphics, mouseX, mouseY, panelX, top + 181,
                72, 20, LocalizedText.get("createthrusters.text.refresh"), 0xFF45635A);
    }

    // Draw the redstone native app
    private void renderRedstoneNativeApp(GuiGraphics graphics, int mouseX, int mouseY,
                                         TabletAppDefinition app, int contentLeft, int contentWidth) {
        CompoundTag data = appData(app.id());
        String tab = activeTab(app).id();
        if ("settings".equals(tab)) {
            renderPerAppSettings(graphics, mouseX, mouseY, app, contentLeft, contentWidth,
                    LocalizedText.get("createthrusters.text.haptic_feedback"), LocalizedText.get("createthrusters.text.confirm_destructive_actions"));
            return;
        }
        if (!editingAction.isBlank() && "redstone_editor".equals(editingAction)) {
            renderRedstoneEditor(graphics, mouseX, mouseY, app, contentLeft, contentWidth, data);
            return;
        }
        ListTag channels = data.getList("Channels", Tag.TAG_COMPOUND);
        graphics.drawString(font, LocalizedText.get("createthrusters.text.my_home"), contentLeft, top + 72, 0xFFF7F4FF, false);
        graphics.drawString(font, channels.size() + LocalizedText.get("createthrusters.text.wireless_devices"), contentLeft, top + 84,
                0xFFB6AACD, false);
        if ("devices".equals(tab) && !surfaceProjection()) {
            drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 145,
                    top + 70, 92, 23, LocalizedText.get("createthrusters.text.new_control"), app.accentColor());
            drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 48,
                    top + 70, 48, 23, LocalizedText.get("createthrusters.analogue_controller.config.scan"), 0xFF546E7A);
        }
        int first = redstonePage * 4;
        int pageCount = Math.max(1, (channels.size() + 3) / 4);
        redstonePage = Math.max(0, Math.min(redstonePage, pageCount - 1));
        for (int visible = 0; visible < 4 && first + visible < channels.size(); visible++) {
            CompoundTag channel = channels.getCompound(first + visible);
            int cardWidth = (contentWidth - 8) / 2;
            int x = contentLeft + visible % 2 * (cardWidth + 8);
            int y = top + 101 + visible / 2 * 64;
            String mode = channel.getString("Mode");
            boolean active = channel.getInt("Output") > 0;
            int accent = active ? app.accentColor() : 0xFF405064;
            drawNativeCard(graphics, x, y, cardWidth, 57, accent,
                    inside(mouseX, mouseY, x, y, cardWidth, 57));
            AdvancedControllerV2Theme.drawRoundedRect(graphics, x + 9, y + 8,
                    25, 25, 12, active ? app.accentColor() : 0xFF2B3646);
            graphics.drawCenteredString(font, "R", x + 21, y + 17,
                    active ? 0xFFFFFFFF : 0xFFAAB5C2);
            graphics.drawString(font, font.plainSubstrByWidth(channel.getString("Label"), cardWidth - 86),
                    x + 42, y + 8, 0xFFF4F7FC, false);
            graphics.drawString(font, label(mode), x + 42, y + 20,
                    0xFF9EACC0, false);
            String actionLabel = "button".equals(mode) ? "PRESS"
                    : "toggle".equals(mode) ? (channel.getBoolean("Active") ? "ON" : "OFF")
                    : Integer.toString(channel.getInt("Strength"));
            drawSmallButton(graphics, mouseX, mouseY, x + cardWidth - 58, y + 8,
                    49, 21, actionLabel, accent);
            int strength = channel.getInt("Strength");
            AdvancedControllerV2Theme.drawSlider(graphics, x + 12, y + 45,
                    cardWidth - 24, strength / 15.0D, app.accentColor(), true);
            if ("devices".equals(tab) && !surfaceProjection()) {
                graphics.drawString(font, LocalizedText.get("createthrusters.text.edit"), x + cardWidth - 32, y + 37,
                        0xFFCABFFF, false);
            }
        }
        if (channels.isEmpty()) {
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.create_a_control_by_choosing_two_frequency_items_its_behavior_and_output_strength"),
                    contentLeft + 16, top + 116, contentWidth - 32, 0xFFB7AEC9);
        }
        if (pageCount > 1) {
            graphics.drawCenteredString(font, (redstonePage + 1) + " / " + pageCount,
                    contentLeft + contentWidth / 2, top + 231, 0xFFC6BDD6);
        }
    }

    // Draw the redstone editor
    private void renderRedstoneEditor(GuiGraphics graphics, int mouseX, int mouseY,
                                      TabletAppDefinition app, int contentLeft, int contentWidth,
                                      CompoundTag data) {
        if (redstoneFrequencyModal) {
            renderRedstoneFreqModal(graphics, mouseX, mouseY, app, contentLeft, contentWidth);
            return;
        }
        graphics.drawString(font, redstoneEditingId.isBlank() ? LocalizedText.get("createthrusters.text.create_smart_control") : LocalizedText.get("createthrusters.text.edit_smart_control"),
                contentLeft, top + 70, 0xFFF8F5FF, false);
        graphics.drawString(font, LocalizedText.get("createthrusters.text.frequency_pair"), contentLeft, top + 88, 0xFFB9AECF, false);
        drawGhostFrequency(graphics, contentLeft, top + 99, redstoneFirstGhost, 0xFFE05252);
        drawGhostFrequency(graphics, contentLeft + 24, top + 99, redstoneSecondGhost, 0xFF4C8DFF);
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + 54, top + 98,
                132, 23, LocalizedText.get("createthrusters.text.set_frequency"), app.accentColor());
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + 194, top + 98,
                120, 23, LocalizedText.get("createthrusters.text.first_colour"), redstoneButtonColor(redstoneFirstGhost, 0xFFE05252));
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + 322, top + 98,
                124, 23, LocalizedText.get("createthrusters.text.second_colour"), redstoneButtonColor(redstoneSecondGhost, 0xFF4C8DFF));
        graphics.drawString(font, LocalizedText.get("createthrusters.text.behavior"), contentLeft, top + 139, 0xFFB9AECF, false);
        String[] modes = {"button", "toggle", "slider"};
        for (int idx = 0; idx < modes.length; idx++) {
            int x = contentLeft + idx * 100;
            drawSmallButton(graphics, mouseX, mouseY, x, top + 151, 92, 22,
                    label(modes[idx]), modes[idx].equals(redstoneMode)
                            ? app.accentColor() : 0xFF455064);
        }
        graphics.drawString(font, LocalizedText.get("createthrusters.text.output_strength") + redstoneStrength, contentLeft, top + 184,
                0xFFF4F0FB, false);
        AdvancedControllerV2Theme.drawSlider(graphics, contentLeft, top + 204,
                300, redstoneStrength / 15.0D, app.accentColor(), true);
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + 320, top + 190,
                126, 25, LocalizedText.get("createthrusters.text.save_control"), app.accentColor());
        graphics.drawString(font, LocalizedText.get("createthrusters.pose_screen.option.name"), contentLeft, top + 220, 0xFFB9AECF, false);
    }

    // Draw the redstone freq modal
    private void renderRedstoneFreqModal(GuiGraphics graphics, int mouseX, int mouseY,
                                              TabletAppDefinition app, int contentLeft, int contentWidth) {
        AdvancedControllerV2Theme.drawRoundedRect(graphics, contentLeft + 18, top + 68,
                contentWidth - 36, 166, 12, 0xFF141C27);
        graphics.drawString(font, LocalizedText.get("createthrusters.text.set_redstone_link_frequency"), contentLeft + 32, top + 79,
                0xFFF7F9FC, false);
        graphics.drawString(font, LocalizedText.get("createthrusters.text.click_inventory_items_or_drag_from_jei_or_emi"),
                contentLeft + 32, top + 92, 0xFF9EACBA, false);
        drawGhostFrequency(graphics, contentLeft + REDSTONE_MODAL_FIRST_SLOT_X,
                top + REDSTONE_MODAL_FIRST_SLOT_Y,
                redstoneFirstGhost, 0xFFE05252, redstoneFrequencyTarget == 0);
        drawGhostFrequency(graphics, contentLeft + REDSTONE_MODAL_SECOND_SLOT_X,
                top + REDSTONE_MODAL_SECOND_SLOT_Y,
                redstoneSecondGhost, 0xFF4C8DFF, redstoneFrequencyTarget == 1);
        graphics.drawString(font, "RED", contentLeft + 70, top + 118, 0xFFE97979, false);
        graphics.drawString(font, LocalizedText.get("createthrusters.text.first_frequency_item"), contentLeft + 70, top + 131,
                0xFFD6DEE8, false);
        graphics.drawString(font, "BLUE", contentLeft + 70, top + 152, 0xFF78A8FF, false);
        graphics.drawString(font, LocalizedText.get("createthrusters.text.second_frequency_item"), contentLeft + 70, top + 165,
                0xFFD6DEE8, false);
        graphics.drawString(font, LocalizedText.get("createthrusters.text.right_click_a_frequency_to_clear_it"),
                contentLeft + 32, top + 187, 0xFF92A1B1, false);
        renderRedstonePlayerInventory(graphics, mouseX, mouseY, contentLeft);
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 92,
                top + 204, 70, 21, LocalizedText.get("createthrusters.text.done"), app.accentColor());
    }

    // Draw the ghost frequency
    private void drawGhostFrequency(GuiGraphics graphics, int x, int y, ItemStack stack, int col) {
        drawGhostFrequency(graphics, x, y, stack, col, false);
    }

    // Draw the ghost frequency
    private void drawGhostFrequency(GuiGraphics graphics, int x, int y, ItemStack stack,
                                    int col, boolean selected) {
        if (selected) graphics.renderOutline(x - 2, y - 2, 24, 24, 0xFFF7F9FC);
        graphics.fill(x, y, x + 20, y + 20, 0xFF202936);
        graphics.fill(x + 1, y + 1, x + 19, y + 19, 0xFF151C26);
        graphics.renderOutline(x, y, 20, 20, col);
        if (!stack.isEmpty()) graphics.renderItem(stack, x + 2, y + 2);
    }

    // Draw the redstone player inventory
    private void renderRedstonePlayerInventory(GuiGraphics graphics, int mouseX, int mouseY,
                                               int contentLeft) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        int x = contentLeft + REDSTONE_MODAL_INVENTORY_X;
        int y = top + REDSTONE_MODAL_INVENTORY_Y;
        graphics.drawString(font, LocalizedText.get("createthrusters.text.player_inventory"), x, y - 12, 0xFFD6DEE8, false);
        for (int visualSlot = 0; visualSlot < 36; visualSlot++) {
            int inventorySlot = visualSlot < 27 ? visualSlot + 9 : visualSlot - 27;
            int column = visualSlot % 9;
            int row = visualSlot / 9;
            int slotX = x + column * REDSTONE_MODAL_INVENTORY_SLOT_SIZE;
            int slotY = y + row * REDSTONE_MODAL_INVENTORY_SLOT_SIZE;
            graphics.fill(slotX, slotY, slotX + 18, slotY + 18, 0xFF33404E);
            graphics.fill(slotX + 1, slotY + 1, slotX + 17, slotY + 17, 0xFF18212C);
            ItemStack stack = player.getInventory().getItem(inventorySlot);
            if (!stack.isEmpty()) {
                graphics.renderItem(stack, slotX + 1, slotY + 1);
                graphics.renderItemDecorations(font, stack, slotX + 1, slotY + 1);
            }
            if (inside(mouseX, mouseY, slotX, slotY, 18, 18)) {
                graphics.renderOutline(slotX, slotY, 18, 18, 0xFFFFFFFF);
            }
        }
    }

    // Draw the redstone inventory tooltip
    private void renderRedstoneInventoryTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!"redstone_editor".equals(editingAction) || !redstoneFrequencyModal) return;
        int slot = redstoneInventorySlotAt(mouseX, mouseY);
        Player player = Minecraft.getInstance().player;
        if (slot < 0 || player == null) return;
        ItemStack stack = player.getInventory().getItem(slot);
        if (!stack.isEmpty()) graphics.renderTooltip(font, stack, mouseX, mouseY);
    }

    // Get the redstone inventory slot
    private int redstoneInventorySlotAt(double mouseX, double mouseY) {
        int x = contentLeft() + REDSTONE_MODAL_INVENTORY_X;
        int y = top + REDSTONE_MODAL_INVENTORY_Y;
        if (!inside(mouseX, mouseY, x, y,
                9 * REDSTONE_MODAL_INVENTORY_SLOT_SIZE,
                4 * REDSTONE_MODAL_INVENTORY_SLOT_SIZE)) return -1;
        int column = (int) (mouseX - x) / REDSTONE_MODAL_INVENTORY_SLOT_SIZE;
        int row = (int) (mouseY - y) / REDSTONE_MODAL_INVENTORY_SLOT_SIZE;
        int visualSlot = row * 9 + column;
        return visualSlot < 27 ? visualSlot + 9 : visualSlot - 27;
    }

    // Check if this accepts redstone ghost
    public boolean acceptsRedstoneGhost(int mouseX, int mouseY) {
        return "redstone_editor".equals(editingAction) && redstoneFrequencyModal
                && (inside(mouseX, mouseY, contentLeft() + REDSTONE_MODAL_FIRST_SLOT_X,
                top + REDSTONE_MODAL_FIRST_SLOT_Y, 20, 20)
                || inside(mouseX, mouseY, contentLeft() + REDSTONE_MODAL_SECOND_SLOT_X,
                top + REDSTONE_MODAL_SECOND_SLOT_Y, 20, 20));
    }

    // Accept the redstone ghost
    public void acceptRedstoneGhost(int mouseX, int mouseY, ItemStack stack) {
        if (!acceptsRedstoneGhost(mouseX, mouseY) || stack == null || stack.isEmpty()) return;
        if (inside(mouseX, mouseY, contentLeft() + REDSTONE_MODAL_FIRST_SLOT_X,
                top + REDSTONE_MODAL_FIRST_SLOT_Y, 20, 20)) {
            redstoneFrequencyTarget = 0;
            redstoneFirstGhost = stack.copyWithCount(1);
        } else {
            redstoneFrequencyTarget = 1;
            redstoneSecondGhost = stack.copyWithCount(1);
        }
    }

    // Get the redstone ghost areas
    public List<Rect2i> redstoneGhostAreas() {
        if (!"redstone_editor".equals(editingAction) || !redstoneFrequencyModal) return List.of();
        return List.of(new Rect2i(contentLeft() + REDSTONE_MODAL_FIRST_SLOT_X,
                        top + REDSTONE_MODAL_FIRST_SLOT_Y, 20, 20),
                new Rect2i(contentLeft() + REDSTONE_MODAL_SECOND_SLOT_X,
                        top + REDSTONE_MODAL_SECOND_SLOT_Y, 20, 20));
    }

    // Get the tablet gui area
    public Rect2i tabletGuiArea() {
        return new Rect2i(left, top, PANEL_WIDTH, PANEL_HEIGHT);
    }

    // Accept the redstone ghost
    public void acceptRedstoneGhost(int slot, ItemStack stack) {
        if (stack == null || stack.isEmpty() || redstoneGhostAreas().isEmpty()) return;
        if (slot == 0) {
            redstoneFrequencyTarget = 0;
            redstoneFirstGhost = stack.copyWithCount(1);
        } else if (slot == 1) {
            redstoneFrequencyTarget = 1;
            redstoneSecondGhost = stack.copyWithCount(1);
        }
    }

    private void openRedstoneItemPicker(int slot){
        Player player = Minecraft.getInstance().player;
        if(player == null) return;
        var entries = ItemPickerScreen.registryEntries();
        ItemStack current = slot == 0 ? redstoneFirstGhost : redstoneSecondGhost;
        redstoneFrequencyTarget = slot;
        frequencyItemPicker = new PaintedSelectionModal(ItemPickerScreen.defaultAppearance(), font, Component.translatable("createthrusters.text.select_frequency_item"),
                entries, ItemPickerScreen.registrySelection(entries, current), false, ids -> {
            if(ids.isEmpty()) return;
            entries.stream().filter(entry -> entry.id().equals(ids.getFirst())).findFirst().ifPresent(entry -> {
                if(slot == 0) redstoneFirstGhost = entry.icon().copyWithCount(1);
                else redstoneSecondGhost = entry.icon().copyWithCount(1);
            });
        }, () -> frequencyItemPicker = null);
        setFocused(null);
    }

    // Draw the frequency picker
    private void drawFrequencyPicker(GuiGraphics graphics, int mouseX, int mouseY,
                                     int x, int y, int width, ListTag items, int idx, int accent) {
        drawNativeCard(graphics, x, y, width, 31, accent,
                inside(mouseX, mouseY, x, y, width, 31));
        if (items.isEmpty()) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.no_inventory_items"), x + 10, y + 11, 0xFF9BA7B5, false);
            return;
        }
        CompoundTag item = items.getCompound(Math.floorMod(idx, items.size()));
        ResourceLocation id = ResourceLocation.tryParse(item.getString("Id"));
        ItemStack stack = id == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(id)
                .map(ItemStack::new).orElse(ItemStack.EMPTY);
        if (!stack.isEmpty()) graphics.renderItem(stack, x + 8, y + 7);
        graphics.drawString(font, font.plainSubstrByWidth(item.getString("Name"), width - 58),
                x + 30, y + 11, 0xFFF5F7FB, false);
        graphics.drawString(font, "‹", x + width - 25, y + 10, 0xFFD7CEEF, false);
        graphics.drawString(font, "›", x + width - 12, y + 10, 0xFFD7CEEF, false);
    }

    // Draw the SCM app
    private void renderScmApp(GuiGraphics graphics, int mouseX, int mouseY,
                              TabletAppDefinition app, int contentLeft, int contentWidth) {
        // -----------------------------------------------------TAB CONTENT-----------------------------------------------------
        CompoundTag data = appData(app.id());
        ListTag targets = data.getList("Targets", Tag.TAG_COMPOUND);
        CompoundTag selected = selectedRow(targets);
        String tab = activeTab(app).id();
        if ("settings".equals(tab)) {
            renderPerAppSettings(graphics, mouseX, mouseY, app, contentLeft, contentWidth,
                    LocalizedText.get("createthrusters.text.safety_confirmations"), LocalizedText.get("createthrusters.text.show_engineering_values"));
            return;
        }
        if ("ships".equals(tab)) {
            renderScmShips(graphics, mouseX, mouseY, app, contentLeft, contentWidth,
                    targets, selected);
            return;
        }
        if("permissions".equals(tab)){
            renderScmPermissions(graphics, mouseX, mouseY, data, selected, contentLeft, contentWidth);
            return;
        }
        // ------------------------------------SELECTED TARGET------------------------------------
        graphics.drawString(font, LocalizedText.get("createthrusters.text.selected_ship_or_dock"), contentLeft, top + 70,
                0xFFAEBBCA, false);
        drawNativeCard(graphics, contentLeft, top + 82, contentWidth, 32,
                app.accentColor(), inside(mouseX, mouseY, contentLeft, top + 82, contentWidth, 32));
        if (selected == null) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.no_target_selected"), contentLeft + 12, top + 94,
                    0xFFE0E5EB, false);
            graphics.drawString(font, LocalizedText.get("createthrusters.text.use_reader_mode_on_a_dock_or_advanced_controller"),
                    contentLeft + 158, top + 94, 0xFF9EABB8, false);
        } else {
            graphics.drawString(font, font.plainSubstrByWidth(selected.getString("Name"), 205),
                    contentLeft + 12, top + 89, 0xFFF8F9FB, false);
            graphics.drawString(font, selected.getString("Kind").equals("dock") ? LocalizedText.get("createthrusters.text.ship_dock") : LocalizedText.get("createthrusters.text.ship_controller"),
                    contentLeft + 12, top + 101, 0xFFB6C2CD, false);
            graphics.drawString(font, selected.getBoolean("Online") ? "ONLINE" : "OFFLINE",
                    contentLeft + contentWidth - 58, top + 94,
                    selected.getBoolean("Online") ? 0xFF69D8A8 : 0xFFFF8A80, false);
        }
        if (selected == null) {
            int y = top + 129;
            for (int idx = 0; idx < Math.min(4, targets.size()); idx++) {
                CompoundTag target = targets.getCompound(idx);
                drawActionButton(graphics, mouseX, mouseY, contentLeft, y + idx * 27,
                        contentWidth, LocalizedText.get("createthrusters.text.select") + target.getString("Name"), app.accentColor());
            }
            return;
        }
        // -----------------------------------------------------LANDING-----------------------------------------------------
        if ("landing".equals(tab)) {
            renderLandingZoneApp(graphics, mouseX, mouseY, app, contentLeft, contentWidth, data, selected);
            return;
        }
        // -----------------------------------------------------LOGISTICS-----------------------------------------------------
        if ("logistics".equals(tab)) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.worker_managed_storage"), contentLeft, top + 126,
                    0xFFF2F4F7, false);
            drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 68,
                    top + 120, 68, 20, LocalizedText.get("createthrusters.text.schedule"),
                    selected.getBoolean("Pilot") ? app.accentColor() : 0xFF59636E);
            if (!"ship".equals(selected.getString("Kind"))) {
                graphics.drawWordWrap(font, Component.translatable("createthrusters.text.select_a_ship_controller_to_view_worker_managed_storage"),
                        contentLeft, top + 158, contentWidth, 0xFFFFB0A8);
                return;
            }
            graphics.drawString(font, LocalizedText.get("createthrusters.text.items_2") + selected.getLong("ManagedItems"),
                    contentLeft + 8, top + 164, 0xFF55D6FF, false);
            graphics.drawString(font, LocalizedText.get("createthrusters.text.fluids") + selected.getLong("ManagedFluids"),
                    contentLeft + 8, top + 186, 0xFF4A8DFF, false);
            graphics.drawString(font, "FE: " + selected.getLong("ManagedEnergy"),
                    contentLeft + 8, top + 208, 0xFFFFD54F, false);
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.workers_use_shipping_manifests_and_smart_vaults_tanks_and_batteries_mark_fuel_tanks_with_the_fu"),
                    contentLeft, top + 238, contentWidth, 0xFFAEBAC6);
            return;
        }
        // -----------------------------------------------------SHIP CONTROLS-----------------------------------------------------
        String status = selected.getString("Status");
        if (!selected.getBoolean("Ready")) {
            if (status.isBlank()) status = LocalizedText.get("createthrusters.text.waiting_for_initialization");
            graphics.drawString(font, status, contentLeft, top + 123, 0xFFBAC5CF, false);
        }
        String[] controls = {LocalizedText.get("createthrusters.text.initialize"), LocalizedText.get("createthrusters.text.hover"), LocalizedText.get("createthrusters.navigation_table.button.stop"), LocalizedText.get("createthrusters.text.landing_zone")};
        int[] colors = {0xFF42A5F5, 0xFF66BB6A, 0xFFEF5350, 0xFFFFB74D};
        for (int idx = 0; idx < controls.length; idx++) {
            int cardWidth = (contentWidth - 8) / 2;
            int x = contentLeft + idx % 2 * (cardWidth + 8);
            int y = top + 139 + idx / 2 * 47;
            drawNativeCard(graphics, x, y, cardWidth, 40, colors[idx],
                    inside(mouseX, mouseY, x, y, cardWidth, 40));
            AdvancedControllerV2Theme.drawRoundedRect(graphics, x + 10, y + 9,
                    22, 22, 11, colors[idx]);
            graphics.drawString(font, controls[idx], x + 41, y + 15, 0xFFF6F7F9, false);
        }
    }

    // Draw the SCM permission manager for the selected ship
    private void renderScmPermissions(GuiGraphics graphics, int mouseX, int mouseY,
                                      CompoundTag data, CompoundTag selected, int contentLeft, int contentWidth){
        if(selected == null || !"ship".equals(selected.getString("Kind"))){
            graphics.drawString(font, LocalizedText.get("createthrusters.text.select_a_ship_controller_first"), contentLeft, top + 90,
                    0xFFF1B18D, false);
            return;
        }
        CompoundTag permissions = data.getCompound("ShipPermissions");
        ListTag players = permissions.getList("Players", Tag.TAG_COMPOUND);
        graphics.drawString(font, LocalizedText.get("createthrusters.text.ship_permissions"), contentLeft, top + 73, 0xFFF4F7FB, false);
        if(!permissions.getBoolean("Enabled")){
            graphics.drawString(font, LocalizedText.get("createthrusters.text.permissions_are_disabled_in_single_player"), contentLeft, top + 101,
                    0xFFF1B18D, false);
            return;
        }
        boolean open = permissions.getBoolean("Open");
        drawNativeCard(graphics, contentLeft + 195, top + 68, 130, 22,
                open ? 0xFF5FB98A : 0xFF60798C,
                permissions.getBoolean("CanEdit") && inside(mouseX, mouseY, contentLeft + 195, top + 68, 130, 22));
        graphics.drawString(font, open ? LocalizedText.get("createthrusters.text.access_open") : LocalizedText.get("createthrusters.text.access_closed"), contentLeft + 204, top + 75,
                0xFFF4F7FB, false);
        if(!permissions.getBoolean("Claimed")){
            graphics.drawString(font, LocalizedText.get("createthrusters.text.open_to_everyone_close_access_to_claim_ownership"), contentLeft, top + 101,
                    0xFFF1B18D, false);
            return;
        }
        for(int row = 0; row < 6 && row + scmPermissionsScroll < players.size(); row++){
            CompoundTag player = players.getCompound(row + scmPermissionsScroll);
            int y = top + 95 + row * 25;
            boolean active = player.hasUUID("Id") && player.getUUID("Id").equals(scmPermissionsSelected);
            drawNativeCard(graphics, contentLeft, y, 178, 22,
                    active ? 0xFF52A5D8 : 0xFF60798C,
                    inside(mouseX, mouseY, contentLeft, y, 178, 22));
            String name = (player.getBoolean("Owner") ? LocalizedText.get("createthrusters.text.owner") : "") + player.getString("Name");
            graphics.drawString(font, font.plainSubstrByWidth(name, 156),
                    contentLeft + 9, y + 7, 0xFFF4F7FB, false);
        }
        CompoundTag player = selectedScmPermissionPlayer(players);
        if(player == null){
            graphics.drawString(font, LocalizedText.get("createthrusters.text.select_a_player"), contentLeft + 195, top + 101,
                    0xFFB7C7D6, false);
            return;
        }
        ShipPermission[] options = {ShipPermission.INTERACT, ShipPermission.ACC_GRAPH,
                ShipPermission.PLACE, ShipPermission.DESTROY, ShipPermission.PHYSICS_STAFF, ShipPermission.STORE};
        String[] labels = {LocalizedText.get("createthrusters.text.interact"), LocalizedText.get("createthrusters.text.acc_graph"), LocalizedText.get("createthrusters.text.place"), LocalizedText.get("createthrusters.text.destroy"), LocalizedText.get("item.createthrusters.physics_staff"), LocalizedText.get("createthrusters.text.store")};
        int visible = permissions.getBoolean("StoreEnabled") ? options.length : options.length - 1;
        for(int idx = 0; idx < visible; idx++){
            int y = top + 95 + idx * 25;
            boolean enabled = (player.getInt("Mask") & (1 << options[idx].ordinal())) != 0;
            drawNativeCard(graphics, contentLeft + 195, y, contentWidth - 195, 22,
                    enabled ? 0xFF5FB98A : 0xFF60798C,
                    inside(mouseX, mouseY, contentLeft + 195, y, contentWidth - 195, 22));
            graphics.drawString(font, (enabled ? "[x] " : "[ ] ") + labels[idx],
                    contentLeft + 204, y + 7, 0xFFF4F7FB, false);
        }
        drawNativeCard(graphics, contentLeft + 195, top + 248, contentWidth - 195, 22,
                0xFF60798C, permissions.getBoolean("CanEdit") && !player.getBoolean("Owner")
                        && inside(mouseX, mouseY, contentLeft + 195, top + 248, contentWidth - 195, 22));
        graphics.drawString(font, player.getBoolean("Owner") ? LocalizedText.get("createthrusters.text.current_owner") : LocalizedText.get("createthrusters.text.transfer_ownership"),
                contentLeft + 204, top + 255, 0xFFF4F7FB, false);
        graphics.drawString(font, open ? LocalizedText.get("createthrusters.text.open_permissions_are_ignored") : LocalizedText.get("createthrusters.text.closed_permissions_are_enforced"),
                contentLeft, top + 279, 0xFFB7C7D6, false);
    }

    private CompoundTag selectedScmPermissionPlayer(ListTag players){
        if(scmPermissionsSelected == null) return null;
        for(int idx = 0; idx < players.size(); idx++){
            CompoundTag player = players.getCompound(idx);
            if(player.hasUUID("Id") && player.getUUID("Id").equals(scmPermissionsSelected)) return player;
        }
        return null;
    }

    // Send access mode, ownership and member changes for the selected ship
    private boolean clickScmPermissions(double mouseX, double mouseY, CompoundTag data,
                                        CompoundTag selected, int contentLeft, int contentWidth){
        if(selected == null || !"ship".equals(selected.getString("Kind"))) return false;
        CompoundTag permissions = data.getCompound("ShipPermissions");
        if(!permissions.getBoolean("Enabled")) return false;
        if(permissions.getBoolean("CanEdit") && inside(mouseX, mouseY, contentLeft + 195, top + 68, 130, 22)){
            send("permissions_access", Boolean.toString(!permissions.getBoolean("Open")));
            return true;
        }
        ListTag players = permissions.getList("Players", Tag.TAG_COMPOUND);
        for(int row = 0; row < 6 && row + scmPermissionsScroll < players.size(); row++){
            int y = top + 95 + row * 25;
            if(!inside(mouseX, mouseY, contentLeft, y, 178, 22)) continue;
            CompoundTag player = players.getCompound(row + scmPermissionsScroll);
            scmPermissionsSelected = player.hasUUID("Id") ? player.getUUID("Id") : null;
            return true;
        }
        CompoundTag player = selectedScmPermissionPlayer(players);
        if(player == null || player.getBoolean("Owner") || !permissions.getBoolean("CanEdit")) return false;
        if(inside(mouseX, mouseY, contentLeft + 195, top + 248, contentWidth - 195, 22)){
            send("permissions_transfer", player.getUUID("Id").toString());
            return true;
        }
        ShipPermission[] options = {ShipPermission.INTERACT, ShipPermission.ACC_GRAPH,
                ShipPermission.PLACE, ShipPermission.DESTROY, ShipPermission.PHYSICS_STAFF, ShipPermission.STORE};
        int visible = permissions.getBoolean("StoreEnabled") ? options.length : options.length - 1;
        for(int idx = 0; idx < visible; idx++){
            int y = top + 95 + idx * 25;
            if(!inside(mouseX, mouseY, contentLeft + 195, y, contentWidth - 195, 22)) continue;
            boolean enabled = (player.getInt("Mask") & (1 << options[idx].ordinal())) == 0;
            send("permissions_set", player.getUUID("Id") + "|" + options[idx].id() + "|" + enabled);
            return true;
        }
        return false;
    }

    // Draw the landing zone app
    private void renderLandingZoneApp(GuiGraphics graphics, int mouseX, int mouseY,
                                      TabletAppDefinition app, int contentLeft, int contentWidth,
                                      CompoundTag data, CompoundTag selected) {
        boolean dock = "dock".equals(selected.getString("Kind"));
        ListTag zones = data.getList("LandingZones", Tag.TAG_COMPOUND);
        boolean zone = !zones.isEmpty();
        boolean draft = data.contains("LandingDraftStart");
        graphics.drawString(font, LocalizedText.get("createthrusters.text.persistent_landing_zone"), contentLeft, top + 127,
                0xFFF4F5F7, false);
        if (!dock) {
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.landing_zones_belong_to_a_ship_dock_select_a_dock_before_editing"),
                    contentLeft, top + 146, contentWidth, 0xFFFFB0A8);
            return;
        }
        String status = zone ? LocalizedText.get("createthrusters.text.zone_active_and_visible_while_this_tablet_is_held")
                : draft ? LocalizedText.get("createthrusters.text.start_corner_set_interact_again_for_the_end_corner")
                : LocalizedText.get("createthrusters.text.no_landing_zone_has_been_drawn");
        drawNativeCard(graphics, contentLeft, top + 143, contentWidth, 44,
                zone ? 0xFF4DB6AC : app.accentColor(), false);
        graphics.drawString(font, status, contentLeft + 12, top + 157,
                0xFFF2F5F6, false);
        for (int idx = 0; idx < Math.min(3, zones.size()); idx++) {
            CompoundTag row = zones.getCompound(idx);
            int y = top + 190 + idx * 18;
            graphics.drawString(font, (row.getInt("QueueOrder") + 1) + ". " + row.getString("Name"),
                    contentLeft + 8, y + 4, row.getBoolean("Selected") ? 0xFFFFFFFF : 0xFFAFBAC5, false);
            drawSmallButton(graphics, mouseX, mouseY, contentLeft + 235, y,
                    70, 17, row.getBoolean("Selected") ? LocalizedText.get("createthrusters.text.selected") : LocalizedText.get("createthrusters.text.select_2"), app.accentColor());
            drawSmallButton(graphics, mouseX, mouseY, contentLeft + 312, y,
                    54, 17, LocalizedText.get("item.createthrusters.contraption_network_linker.remove"), 0xFFE57373);
        }
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + 374, top + 190,
                72, 22, draft ? LocalizedText.get("createthrusters.text.set_end") : LocalizedText.get("createthrusters.text.add_zone"), app.accentColor());
        graphics.drawString(font, LocalizedText.get("createthrusters.text.sneak_scroll_a_selected_face_to_push_or_pull_it"),
                contentLeft + 235, top + 221, 0xFFAEBAC6, false);
    }

    // Draw the auto app
    private void renderAutoApp(GuiGraphics graphics, int mouseX, int mouseY,
                               TabletAppDefinition app, int contentLeft, int contentWidth) {
        CompoundTag data = appData(app.id());
        if ("settings".equals(activeTab(app).id())) {
            renderPerAppSettings(graphics, mouseX, mouseY, app, contentLeft, contentWidth,
                    LocalizedText.get("createthrusters.text.metric_telemetry"), LocalizedText.get("createthrusters.text.arrival_notifications"));
            return;
        }
        if (!data.getBoolean("Available")) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.g_g_auto"), contentLeft, top + 78,
                    0xFFF5F7FA, false);
            drawNativeCard(graphics, contentLeft, top + 98, contentWidth, 91,
                    app.accentColor(), false);
            graphics.drawString(font, LocalizedText.get("createthrusters.text.ship_connection_required"), contentLeft + 14,
                    top + 114, 0xFFF1F5F9, false);
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.place_this_tablet_on_an_initialized_ship_with_an_advanced_contraption_controller_to_view_teleme"),
                    contentLeft + 14, top + 134, contentWidth - 28, 0xFFB5C2CF);
            return;
        }
        graphics.drawString(font, data.getString("Ship"), contentLeft, top + 72,
                0xFFF5F7FA, false);
        graphics.drawString(font, data.getString("Destination").isBlank()
                        ? LocalizedText.get("createthrusters.text.no_destination") : LocalizedText.get("createthrusters.text.to") + data.getString("Destination"),
                contentLeft, top + 84, 0xFF9FB4CA, false);
        String[] labels = {LocalizedText.get("createthrusters.text.speed"), LocalizedText.get("createthrusters.text.weight"), LocalizedText.get("createthrusters.shipping_schedule.refuel_if.fuel"), LocalizedText.get("createthrusters.text.cargo"), LocalizedText.get("createthrusters.text.fluids_2"), LocalizedText.get("createthrusters.text.energy")};
        String[] values = {String.format(Locale.ROOT, LocalizedText.get("createthrusters.text.1f_m_s"), data.getDouble("Speed")),
                String.format(Locale.ROOT, LocalizedText.get("createthrusters.text.0f_kg"), data.getDouble("Weight")),
                Math.round(data.getDouble("Fuel") * 100.0D) + "%",
                Long.toString(data.getLong("Cargo")), Long.toString(data.getLong("Fluids")),
                data.getLong("Energy") + " FE"};
        for (int idx = 0; idx < labels.length; idx++) {
            int cardWidth = (contentWidth - 12) / 3;
            int x = contentLeft + idx % 3 * (cardWidth + 6);
            int y = top + 101 + idx / 3 * 47;
            drawNativeCard(graphics, x, y, cardWidth, 41, app.accentColor(),
                    inside(mouseX, mouseY, x, y, cardWidth, 41));
            graphics.drawString(font, labels[idx], x + 10, y + 8, 0xFF9FB0C3, false);
            graphics.drawString(font, font.plainSubstrByWidth(values[idx], cardWidth - 20),
                    x + 10, y + 22, 0xFFF8FAFC, false);
        }
        drawSmallButton(graphics, mouseX, mouseY, contentLeft, top + 204,
                104, 23, LocalizedText.get("createthrusters.text.navigate"), app.accentColor());
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + 111, top + 204,
                92, 23, LocalizedText.get("createthrusters.text.hover"), 0xFF43A047);
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + 210, top + 204,
                92, 23, LocalizedText.get("createthrusters.text.dock"), 0xFF3949AB);
        graphics.drawString(font, data.getBoolean("Pilot") ? LocalizedText.get("createthrusters.text.pilot_schedule_active") : LocalizedText.get("createthrusters.text.manual_trip"),
                contentLeft + 315, top + 211, 0xFFB8C5D2, false);
    }

    // Draw the nfc app
    private void renderNfcApp(GuiGraphics graphics, int mouseX, int mouseY,
                              TabletAppDefinition app, int contentLeft, int contentWidth) {
        CompoundTag data = appData(app.id());
        if ("settings".equals(activeTab(app).id())) {
            renderPerAppSettings(graphics, mouseX, mouseY, app, contentLeft, contentWidth,
                    LocalizedText.get("createthrusters.text.show_block_properties"), LocalizedText.get("createthrusters.text.allow_direct_signals"));
            return;
        }
        if (data.isEmpty() || !data.getBoolean("Available")) {
            graphics.drawWordWrap(font, Component.translatable(placed ? "createthrusters.text.this_tablet_is_not_attached_to_a_readable_block" : "createthrusters.text.tap_scan_close_the_tablet_then_interact_with_any_loaded_block"),
                    contentLeft, top + 100, contentWidth - 130, 0xFFB9C5D1);
            if (!placed) drawSmallButton(graphics, mouseX, mouseY,
                    contentLeft + contentWidth - 112, top + 91, 112, 27,
                    LocalizedText.get("createthrusters.text.scan_block"), app.accentColor());
            return;
        }
        drawNativeCard(graphics, contentLeft, top + 74, contentWidth, 48,
                app.accentColor(), false);
        graphics.drawString(font, data.getString("Name"), contentLeft + 12, top + 87,
                0xFFF5F8FB, false);
        graphics.drawString(font, data.getString("Block"), contentLeft + 12, top + 101,
                0xFFA8B7C7, false);
        ListTag properties = data.getList("Properties", Tag.TAG_COMPOUND);
        int visibleProperties = data.getBoolean("Controllable") ? 5 : 6;
        nfcPropertyScroll = Mth.clamp(nfcPropertyScroll, 0,
                Math.max(0, properties.size() - visibleProperties));
        int propertyWidth = data.getBoolean("Controllable") ? 270 : contentWidth;
        for (int visible = 0; visible < visibleProperties
                && nfcPropertyScroll + visible < properties.size(); visible++) {
            CompoundTag row = properties.getCompound(nfcPropertyScroll + visible);
            int y = top + 133 + visible * 18;
            graphics.drawString(font, font.plainSubstrByWidth(row.getString("Name"), 132),
                    contentLeft + 8, y,
                    0xFF9BAABC, false);
            graphics.drawString(font, font.plainSubstrByWidth(row.getString("Value"),
                            propertyWidth - 158), contentLeft + 150, y,
                    0xFFF0F4F8, false);
        }
        if (properties.size() > visibleProperties) {
            graphics.drawString(font, (nfcPropertyScroll + 1) + "-"
                            + Math.min(properties.size(), nfcPropertyScroll + visibleProperties)
                            + " / " + properties.size(), contentLeft + 8, top + 225,
                    0xFF8F9EAD, false);
        }
        if (data.getBoolean("Controllable")) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.redstone") + data.getInt("Signal"),
                    contentLeft + 285, top + 137, 0xFFF1F4F8, false);
            AdvancedControllerV2Theme.drawSlider(graphics, contentLeft + 285, top + 158,
                    150, data.getInt("Signal") / 15.0D, app.accentColor(), true);
        }
        if (!placed) drawSmallButton(graphics, mouseX, mouseY,
                contentLeft + contentWidth - 94, top + 202, 94, 23,
                LocalizedText.get("createthrusters.text.scan_again"), app.accentColor());
    }

    // Draw the per app settings
    private void renderPerAppSettings(GuiGraphics graphics, int mouseX, int mouseY,
                                      TabletAppDefinition app, int contentLeft, int contentWidth,
                                      String first, String second) {
        CompoundTag settings = appData(app.id()).getCompound("Settings");
        graphics.drawString(font, app.title().getString() + " settings", contentLeft, top + 74,
                0xFFF2F4F7, false);
        String[] names = {first, second};
        String[] keys = {"primary", "secondary"};
        for (int idx = 0; idx < names.length; idx++) {
            int y = top + 96 + idx * 48;
            boolean enabled = !"false".equalsIgnoreCase(settings.getString(keys[idx]));
            drawNativeCard(graphics, contentLeft, y, contentWidth, 40,
                    app.accentColor(), inside(mouseX, mouseY, contentLeft, y, contentWidth, 40));
            graphics.drawString(font, names[idx], contentLeft + 13, y + 15,
                    0xFFF3F5F8, false);
            drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 67,
                    y + 9, 55, 22, enabled ? "ON" : "OFF",
                    enabled ? app.accentColor() : 0xFF53606E);
        }
        graphics.drawString(font, LocalizedText.get("createthrusters.text.these_preferences_are_stored_only_for_this_app_on_this_tablet_id"),
                contentLeft, top + 207, 0xFFAEB8C3, false);
    }

    // Draw the rdp app
    private void renderRdpApp(GuiGraphics graphics, int mouseX, int mouseY,
                              TabletAppDefinition app, int contentLeft, int contentWidth) {
        CompoundTag data = appData(app.id());
        boolean connected = data.getBoolean("Connected");
        String status = connected
                ? data.getString("Controller") + "  |  graph " + data.getInt("GraphRevision")
                : data.isEmpty() ? LocalizedText.get("createthrusters.text.connecting_to_controller") : LocalizedText.get("createthrusters.text.no_controller_linked");
        graphics.drawString(font, font.plainSubstrByWidth(status, contentWidth - 76),
                contentLeft, top + 84, connected ? 0xFF4FC3C8 : AdvancedControllerV2Theme.MUTED, false);
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 70,
                top + 81, 70, 18, LocalizedText.get("createthrusters.text.refresh"), app.accentColor());

        List<CompoundTag> controls = rdpControls(data);
        if (connected && controls.isEmpty()) {
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.the_active_graph_has_no_rdp_display_elements_add_an_acc_display_widget_or_advanced_hud_element"),
                    contentLeft, top + 112, contentWidth, AdvancedControllerV2Theme.MUTED);
        }
        for (int idx = 0; idx < Math.min(6, controls.size()); idx++) {
            CompoundTag control = controls.get(idx);
            int cardGap = 8;
            int cardWidth = (contentWidth - cardGap) / 2;
            int x = contentLeft + idx % 2 * (cardWidth + cardGap);
            int y = top + 106 + idx / 2 * 34;
            boolean needsKeyboard = "text_input".equals(control.getString("Type"));
            boolean interactive = control.getBoolean("Interactive")
                    && !(surfaceProjection() && needsKeyboard);
            boolean hovered = interactive && inside(mouseX, mouseY, x, y, cardWidth, 28);
            drawNativeCard(graphics, x, y, cardWidth, 28, app.accentColor(), hovered);
            String title = control.getString("Text");
            graphics.drawString(font, font.plainSubstrByWidth(title, cardWidth - 62), x + 10, y + 6,
                    interactive ? AdvancedControllerV2Theme.PRIMARY : AdvancedControllerV2Theme.SECONDARY, false);
            String detail = surfaceProjection() && needsKeyboard
                    ? LocalizedText.get("createthrusters.text.sneak_use_to_edit") : rdpControlDetail(control);
            graphics.drawString(font, font.plainSubstrByWidth(detail, cardWidth - 62), x + 10, y + 17,
                    AdvancedControllerV2Theme.MUTED, false);
            String type = control.getString("Type").toUpperCase(Locale.ROOT);
            graphics.drawString(font, font.plainSubstrByWidth(type, 45), x + cardWidth - 50, y + 11,
                    app.accentColor(), false);
        }
        int footerY = top + PANEL_HEIGHT - 88;
        boolean hiddenTextInput = surfaceProjection() && controls.stream()
                .anyMatch(control -> "text_input".equals(control.getString("Type")));
        graphics.drawString(font, hiddenTextInput
                        ? LocalizedText.get("createthrusters.text.sneak_use_the_tablet_to_edit_text_controls")
                        : controls.size() > 6
                        ? LocalizedText.get("createthrusters.text.showing_6_of") + controls.size() + LocalizedText.get("createthrusters.text.display_elements")
                        : LocalizedText.get("createthrusters.text.live_values_refresh_automatically"),
                contentLeft, footerY, AdvancedControllerV2Theme.MUTED, false);
        if (!placed && !state.selections().isEmpty()) {
            drawSmallButton(graphics, mouseX, mouseY, contentLeft, footerY + 15,
                    144, 20, LocalizedText.get("createthrusters.text.push_configured_blocks"), 0xFFFFB74D);
        }
    }

    // Draw the journey app
    private void renderJourneyApp(GuiGraphics graphics, int mouseX, int mouseY,
                                  TabletAppDefinition app, int contentLeft, int contentWidth) {
        CompoundTag data = appData(app.id());
        ListTag docks = data.getList("Docks", Tag.TAG_COMPOUND);
        ListTag departures = data.getList("Departures", Tag.TAG_COMPOUND);
        ListTag stations = data.getList("TrainStations", Tag.TAG_COMPOUND);
        String status = data.isEmpty() ? LocalizedText.get("createthrusters.text.loading_live_journey_information")
                : docks.size() + " dock(s)  |  " + stations.size() + " station(s)  |  "
                + departures.size() + " journey(s)";
        graphics.drawString(font, status, contentLeft, top + 84,
                AdvancedControllerV2Theme.SECONDARY, false);
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 70,
                top + 81, 70, 18, LocalizedText.get("createthrusters.text.refresh"), app.accentColor());
        if ("stations".equals(activeTab(app).id())) {
            renderJourneyStations(graphics, stations, contentLeft, contentWidth, app.accentColor());
        } else if ("docks".equals(activeTab(app).id())) {
            renderJourneyDocks(graphics, docks, contentLeft, contentWidth, app.accentColor());
        } else {
            renderJourneyDepartures(graphics, departures, contentLeft, contentWidth, app.accentColor());
        }
    }

    // Draw the block360 app
    private void renderBlock360App(GuiGraphics graphics, int mouseX, int mouseY,
                                   TabletAppDefinition app, int contentLeft, int contentWidth) {
        CompoundTag data = appData(app.id());
        ListTag pending = data.getList("Pending", Tag.TAG_COMPOUND);
        ListTag friends = data.getList("Friends", Tag.TAG_COMPOUND);
        String status = data.contains("Error") ? LocalizedText.read(data, "Error").getString()
                : friends.size() + " friend(s)  |  " + pending.size() + " pending";
        int statusWidth = surfaceProjection() ? contentWidth - 76 : contentWidth - 152;
        graphics.drawString(font, font.plainSubstrByWidth(status, statusWidth),
                contentLeft, top + 84, data.contains("Error")
                        ? AdvancedControllerV2Theme.DANGER : AdvancedControllerV2Theme.SECONDARY, false);
        if (surfaceProjection()) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.sneak_to_add"), contentLeft + contentWidth - 145,
                    top + 86, AdvancedControllerV2Theme.MUTED, false);
        } else {
            drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 146,
                    top + 81, 72, 18, LocalizedText.get("createthrusters.text.add_friend"), app.accentColor());
        }
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 70,
                top + 81, 70, 18, LocalizedText.get("createthrusters.text.refresh"), app.accentColor());

        int y = top + 106;
        if (!pending.isEmpty()) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.pending_requests"), contentLeft, y,
                    AdvancedControllerV2Theme.PRIMARY, false);
            y += 12;
            for (int idx = 0; idx < Math.min(2, pending.size()); idx++) {
                CompoundTag row = pending.getCompound(idx);
                graphics.fill(contentLeft, y, contentLeft + contentWidth, y + 22,
                        AdvancedControllerV2Theme.PANEL_RAISED);
                graphics.drawString(font, font.plainSubstrByWidth(row.getString("Name"), 225),
                        contentLeft + 7, y + 7, AdvancedControllerV2Theme.PRIMARY, false);
                drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 67,
                        y + 2, 62, 18, LocalizedText.get("createthrusters.text.accept"), app.accentColor());
                y += 25;
            }
        }
        graphics.drawString(font, LocalizedText.get("createthrusters.text.friends"), contentLeft, y,
                AdvancedControllerV2Theme.PRIMARY, false);
        y += 12;
        if (friends.isEmpty()) {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.no_friends_yet_add_an_online_player_or_use_reader_mode_on_them"),
                    contentLeft, y + 6, AdvancedControllerV2Theme.MUTED, false);
            return;
        }
        int availableRows = Math.max(1, (top + PANEL_HEIGHT - 36 - y) / 27);
        for (int idx = 0; idx < Math.min(availableRows, friends.size()); idx++) {
            CompoundTag row = friends.getCompound(idx);
            graphics.fill(contentLeft, y, contentLeft + contentWidth, y + 24,
                    idx % 2 == 0 ? AdvancedControllerV2Theme.PANEL_RAISED
                            : AdvancedControllerV2Theme.PANEL_BACKGROUND);
            int presence = row.getBoolean("Online") ? app.accentColor() : AdvancedControllerV2Theme.MUTED;
            graphics.fill(contentLeft + 5, y + 6, contentLeft + 9, y + 18, presence);
            graphics.drawString(font, font.plainSubstrByWidth(row.getString("Name"), 130),
                    contentLeft + 15, y + 4, AdvancedControllerV2Theme.PRIMARY, false);
            String location = row.getBoolean("Online")
                    ? row.getInt("X") + ", " + row.getInt("Y") + ", " + row.getInt("Z")
                    + "  " + row.getString("Dimension") : LocalizedText.get("createthrusters.text.offline");
            graphics.drawString(font, font.plainSubstrByWidth(location, 215),
                    contentLeft + 15, y + 14, AdvancedControllerV2Theme.MUTED, false);
            drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 67,
                    y + 3, 62, 18, LocalizedText.get("item.createthrusters.contraption_network_linker.remove"), 0xFFE57373);
            y += 27;
        }
    }

    // Draw the redstone link app
    private void renderRedstoneLinkApp(GuiGraphics graphics, int mouseX, int mouseY,
                                       TabletAppDefinition app, int contentLeft, int contentWidth) {
        boolean surfaceProjection = surfaceProjection();
        CompoundTag data = appData(app.id());
        ListTag channels = data.getList("Channels", Tag.TAG_COMPOUND);
        int pageCount = Math.max(1, (channels.size() + 3) / 4);
        redstonePage = Math.max(0, Math.min(redstonePage, pageCount - 1));
        int maxChannels = data.getInt("MaxChannels");
        if (maxChannels <= 0) maxChannels = DiagnosticTabletData.MAX_REDSTONE_LINK_CHANNELS;
        graphics.drawString(font, channels.size() + " / " + maxChannels
                        + LocalizedText.get("createthrusters.text.wireless_channels"), contentLeft, top + 85,
                0xFFB8C8DA, false);
        if (pageCount > 1) {
            graphics.drawString(font, "‹", contentLeft + contentWidth - 154, top + 84,
                    0xFFDCE7F4, false);
            graphics.drawCenteredString(font, (redstonePage + 1) + " / " + pageCount,
                    contentLeft + contentWidth - 128, top + 85, 0xFFB8C8DA);
            graphics.drawString(font, "›", contentLeft + contentWidth - 102, top + 84,
                    0xFFDCE7F4, false);
        }
        if (!surfaceProjection) {
            drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 86,
                    top + 80, 86, 20, LocalizedText.get("createthrusters.text.add_channel"), app.accentColor());
        } else {
            graphics.drawString(font, LocalizedText.get("createthrusters.text.sneak_to_edit"), contentLeft + contentWidth - 86,
                    top + 86, AdvancedControllerV2Theme.MUTED, false);
        }

        int first = redstonePage * 4;
        for (int visible = 0; visible < 4 && first + visible < channels.size(); visible++) {
            CompoundTag channel = channels.getCompound(first + visible);
            int y = top + 105 + visible * 36;
            drawNativeCard(graphics, contentLeft, y, contentWidth, 32,
                    app.accentColor(), inside(mouseX, mouseY, contentLeft, y, contentWidth, 32));
            graphics.drawString(font, font.plainSubstrByWidth(channel.getString("Label"), 172),
                    contentLeft + 10, y + 6, 0xFFF2F6FB, false);
            String frequency = channel.getString("FirstName") + " + " + channel.getString("SecondName");
            graphics.drawString(font, font.plainSubstrByWidth(frequency, 172),
                    contentLeft + 10, y + 18, 0xFF90A5BC, false);

            String mode = channel.getString("Mode");
            int modeX = contentLeft + 190;
            AdvancedControllerV2Theme.drawRoundedRect(graphics, modeX, y + 7, 58, 18,
                    9, 0xFF283D52);
            graphics.drawCenteredString(font, label(mode), modeX + 29, y + 13,
                    app.accentColor());

            int controlX = contentLeft + 256;
            if ("slider".equals(mode)) {
                int strength = channel.getInt("Strength");
                AdvancedControllerV2Theme.drawSlider(graphics, controlX + 8, y + 16,
                        91, strength / 15.0D, app.accentColor(), true);
                graphics.drawString(font, Integer.toString(strength), controlX + 104, y + 12,
                        0xFFE6EEF7, false);
            } else {
                String control = "toggle".equals(mode)
                        ? (channel.getInt("Strength") > 0 ? "ON" : "OFF") : "SEND";
                drawSmallButton(graphics, mouseX, mouseY, controlX, y + 7,
                        112, 18, control, app.accentColor());
            }
            if (surfaceProjection) {
                drawSmallButton(graphics, mouseX, mouseY, contentLeft + 376, y + 7,
                        70, 18, LocalizedText.get("item.createthrusters.contraption_network_linker.remove"), 0xFFE57373);
            } else {
                drawSmallButton(graphics, mouseX, mouseY, contentLeft + 376, y + 7,
                        37, 18, LocalizedText.get("createthrusters.text.edit"), 0xFF607D8B);
                drawSmallButton(graphics, mouseX, mouseY, contentLeft + 418, y + 7,
                        28, 18, "×", 0xFFE57373);
            }
        }
        if (channels.isEmpty()) {
            String emptyMessage = surfaceProjection
                    ? LocalizedText.get("createthrusters.text.sneak_use_the_tablet_to_open_its_full_screen_and_add_a_channel")
                    : LocalizedText.get("createthrusters.text.tap_add_channel_then_use_the_tablet_on_a_configured_redstone_link");
            graphics.drawWordWrap(font, Component.literal(
                            emptyMessage),
                    contentLeft + 12, top + 124, contentWidth - 24, 0xFFAFC0D3);
        }
    }

    // Draw the journey departures
    private void renderJourneyDepartures(GuiGraphics graphics, ListTag departures,
                                         int contentLeft, int contentWidth, int accent) {
        if (departures.isEmpty()) {
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.no_scheduled_ships_are_currently_reporting_to_docks_in_this_dimension"),
                    contentLeft, top + 113, contentWidth, AdvancedControllerV2Theme.MUTED);
            return;
        }
        for (int idx = 0; idx < Math.min(5, departures.size()); idx++) {
            CompoundTag row = departures.getCompound(idx);
            int y = top + 106 + idx * 24;
            graphics.fill(contentLeft, y, contentLeft + contentWidth, y + 21,
                    idx % 2 == 0 ? AdvancedControllerV2Theme.PANEL_RAISED
                            : AdvancedControllerV2Theme.PANEL_BACKGROUND);
            graphics.fill(contentLeft, y, contentLeft + 3, y + 21, accent);
            String route = row.getString("Ship") + "  ->  " + row.getString("Destination");
            graphics.drawString(font, font.plainSubstrByWidth(route, 205),
                    contentLeft + 9, y + 4, AdvancedControllerV2Theme.PRIMARY, false);
            graphics.drawString(font, formatEta(row.getLong("Eta")),
                    contentLeft + 224, y + 4, accent, false);
            String detail = row.getString("Status") + LocalizedText.get("createthrusters.text.fuel")
                    + Math.round(row.getDouble("Fuel") * 100.0D) + "%";
            graphics.drawString(font, font.plainSubstrByWidth(detail, contentWidth - 18),
                    contentLeft + 9, y + 13, AdvancedControllerV2Theme.MUTED, false);
        }
    }

    // Draw the journey docks
    private void renderJourneyDocks(GuiGraphics graphics, ListTag docks,
                                    int contentLeft, int contentWidth, int accent) {
        if (docks.isEmpty()) {
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.no_ship_docks_are_available_in_this_dimension"),
                    contentLeft, top + 113, contentWidth, AdvancedControllerV2Theme.MUTED);
            return;
        }
        for (int idx = 0; idx < Math.min(5, docks.size()); idx++) {
            CompoundTag row = docks.getCompound(idx);
            int y = top + 106 + idx * 24;
            graphics.fill(contentLeft, y, contentLeft + contentWidth, y + 21,
                    idx % 2 == 0 ? AdvancedControllerV2Theme.PANEL_RAISED
                            : AdvancedControllerV2Theme.PANEL_BACKGROUND);
            graphics.fill(contentLeft, y, contentLeft + 3, y + 21, accent);
            graphics.drawString(font, font.plainSubstrByWidth(row.getString("Name"), 190),
                    contentLeft + 9, y + 4, AdvancedControllerV2Theme.PRIMARY, false);
            graphics.drawString(font, Math.round(row.getDouble("Distance")) + "m",
                    contentLeft + 224, y + 4, accent, false);
            String services = dockServices(row) + "  |  " + row.getInt("Ships") + " ship(s)";
            graphics.drawString(font, font.plainSubstrByWidth(services, contentWidth - 18),
                    contentLeft + 9, y + 13, AdvancedControllerV2Theme.MUTED, false);
        }
    }

    // Draw the journey stations
    private void renderJourneyStations(GuiGraphics graphics, ListTag stations,
                                       int contentLeft, int contentWidth, int accent) {
        if (stations.isEmpty()) {
            graphics.drawWordWrap(font, Component.translatable("createthrusters.text.no_create_train_stations_are_registered_on_the_railway_network"),
                    contentLeft, top + 113, contentWidth, AdvancedControllerV2Theme.MUTED);
            return;
        }
        for (int idx = 0; idx < Math.min(6, stations.size()); idx++) {
            CompoundTag row = stations.getCompound(idx);
            int y = top + 106 + idx * 21;
            graphics.fill(contentLeft, y, contentLeft + contentWidth, y + 18,
                    idx % 2 == 0 ? AdvancedControllerV2Theme.PANEL_RAISED
                            : AdvancedControllerV2Theme.PANEL_BACKGROUND);
            graphics.fill(contentLeft, y, contentLeft + 3, y + 18, accent);
            graphics.drawString(font, font.plainSubstrByWidth(row.getString("Name"), contentWidth - 24),
                    contentLeft + 9, y + 6, AdvancedControllerV2Theme.PRIMARY, false);
        }
    }

    // Draw the tabs
    private void renderTabs(GuiGraphics graphics, int mouseX, int mouseY, TabletAppDefinition app,
                            int contentLeft, int contentWidth) {
        List<TabletTabDefinition> tabs = visibleTabs(app);
        if(tabs.isEmpty()) return;
        int gap = 3;
        int tabWidth = Math.max(44, (contentWidth - gap * (tabs.size() - 1)) / tabs.size());
        int x = contentLeft;
        TabletTabDefinition active = activeTab(app);
        for (TabletTabDefinition tab : tabs) {
            boolean selected = tab.id().equals(active.id());
            int col = selected ? (0xEE000000 | app.accentColor() & 0x00FFFFFF)
                    : 0x99152538;
            AdvancedControllerV2Theme.drawRoundedRect(graphics, x, top + PANEL_HEIGHT - 42,
                    tabWidth, 24, 12, col);
            String label = font.plainSubstrByWidth(tab.title().getString(), tabWidth - 8);
            graphics.drawCenteredString(font, label, x + tabWidth / 2, top + PANEL_HEIGHT - 34,
                    selected ? 0xFF071017 : 0xFFD6E0EC);
            x += tabWidth + gap;
        }
    }

    // Draw the inline editor
    private void renderInlineEditor(GuiGraphics graphics, int mouseX, int mouseY,
                                    int contentLeft, int contentWidth) {
        int y = top + PANEL_HEIGHT - 99;
        graphics.fill(contentLeft - 5, y, contentLeft + contentWidth + 5,
                top + PANEL_HEIGHT - 32, 0xFF101821);
        boolean journey = "journey_search".equals(editingAction);
        graphics.drawString(font, journey ? LocalizedText.get("createthrusters.text.from_to")
                        : editingPrompt.isBlank() ? prompt(editingAction) : editingPrompt,
                contentLeft, journey ? y + 2 : y + 8,
                AdvancedControllerV2Theme.PRIMARY, false);
        drawSmallButton(graphics, mouseX, mouseY, contentLeft + contentWidth - 82,
                journey ? top + 220 : y + 30, 76, 18, LocalizedText.get("createthrusters.pose_screen.apply"), 0xFF4FC3C8);
    }

    // Draw the navigation bar
    private void renderNavigationBar(GuiGraphics graphics) {
        if(smartContainer || isHome()) return;
        int barWidth = isHome() ? 58 : 82;
        int barLeft = left + (PANEL_WIDTH - barWidth) / 2;
        AdvancedControllerV2Theme.drawRoundedRect(graphics, barLeft,
                top + PANEL_HEIGHT - 12, barWidth, 3, 2, 0xFFB6C4D5);
        if (!isHome()) {
            graphics.drawString(font, "‹", left + 15, top + PANEL_HEIGHT - 19,
                    0xFFDCE7F4, false);
        }
    }

    // Handle mouse clicked
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int btn) {
        if(frequencyItemPicker != null) return frequencyItemPicker.mouseClicked(width, height, mouseX, mouseY, btn);
        if(!appDialogOpen && editingAction.isBlank() && (btn == 0 || btn == 1 && surfaceProjection()) && titlebarClick(mouseX, mouseY)) return true;
        if(btn == 1 && menu instanceof SmartContainerMenu){
            TabletAppDefinition app = selectedApp();
            TabletAppClientRenderer renderer = app == null ? null : TabletAppClientRegistry.renderer(app.id());
            if(renderer != null && renderer.mouseClicked(clientAppContext(app, null, (int)mouseX, (int)mouseY),
                    appClientSession.stateFor(app.id(), renderer), mouseX, mouseY, btn)) return true;
        }

        if(btn == 0 && "redstone_editor".equals(editingAction) && !redstoneFrequencyModal
                && inside(mouseX, mouseY, contentLeft() + 320, top + 190, 126, 25)){
            saveRedstoneEditor();
            return true;
        }
        if(btn == 0 && "redstone_editor".equals(editingAction) && actionInput.visible
                && actionInput.mouseClicked(mouseX, mouseY, btn)){
            setFocused(actionInput);
            return true;
        }
        if (btn == 1 && "redstone_editor".equals(editingAction) && redstoneFrequencyModal) {
            if (inside(mouseX, mouseY, contentLeft() + REDSTONE_MODAL_FIRST_SLOT_X,
                    top + REDSTONE_MODAL_FIRST_SLOT_Y, 20, 20)) {
                redstoneFrequencyTarget = 0;
                redstoneFirstGhost = ItemStack.EMPTY;
                return true;
            }
            if (inside(mouseX, mouseY, contentLeft() + REDSTONE_MODAL_SECOND_SLOT_X,
                    top + REDSTONE_MODAL_SECOND_SLOT_Y, 20, 20)) {
                redstoneFrequencyTarget = 1;
                redstoneSecondGhost = ItemStack.EMPTY;
                return true;
            }
        }
        if(btn == 1){
            TabletAppDefinition app = selectedApp();
            TabletAppClientRenderer renderer = app == null ? null : TabletAppClientRegistry.renderer(app.id());
            if(renderer != null){
                boolean handled = renderer.mouseClicked(clientAppContext(app, null, (int) mouseX, (int) mouseY),
                        appClientSession.stateFor(app.id(), renderer), mouseX, mouseY, btn);
                if(handled){ appClientSession.saveDrafts(); return true; }
            }
        }
        if (btn != 0) return super.mouseClicked(mouseX, mouseY, btn);
        if (!editingAction.isBlank() && !"redstone_editor".equals(editingAction)) {
            int contentLeft = contentLeft();
            int contentWidth = contentWidth();
            int y = top + PANEL_HEIGHT - 99;
            int applyY = "journey_search".equals(editingAction) ? top + 220 : y + 30;
            if (inside(mouseX, mouseY, contentLeft + contentWidth - 82, applyY, 76, 18)) {
                String val = "journey_search".equals(editingAction)
                        ? actionInput.getValue().trim() + "|" + secondaryInput.getValue().trim()
                        : editingValuePrefix + actionInput.getValue().trim();
                send(editingAction, val);
                stopEditing();
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, btn);
        }

        List<TabletAppDefinition> apps = installedApps();
        int navigationWidth = 82;
        int navigationLeft = left + (PANEL_WIDTH - navigationWidth) / 2;
        if (!smartContainer && !isHome() && (inside(mouseX, mouseY, navigationLeft,
                top + PANEL_HEIGHT - 18, navigationWidth, 13) || inside(mouseX, mouseY,
                left + 8, top + PANEL_HEIGHT - 27, 30, 22))) {
            select(DiagnosticTabletData.appId("home"), "");
            return true;
        }
        if (isHome()) return clickHome(mouseX, mouseY, apps);
        return clickApp(mouseX, mouseY);
    }

    // Handle the home click
    private boolean clickHome(double mouseX, double mouseY, List<TabletAppDefinition> apps) {
        TabletLayout.Bounds bounds = launcherBounds();
        int pageCount = TabletLauncherLayout.pageCount(apps.size());
        homePage = Mth.clamp(homePage, 0, pageCount - 1);
        if(pageCount > 1 && TabletLauncherLayout.pageButton(bounds, false).contains(mouseX, mouseY)){
            homePage = (homePage + pageCount - 1) % pageCount;
            return true;
        }
        if(pageCount > 1 && TabletLauncherLayout.pageButton(bounds, true).contains(mouseX, mouseY)){
            homePage = (homePage + 1) % pageCount;
            return true;
        }
        List<TabletAppDefinition> quickLaunch = quickLaunchApps(apps);
        for(int idx = 0; idx < quickLaunch.size(); idx++){
            if(TabletLauncherLayout.quickLaunch(bounds, idx).contains(mouseX, mouseY)){
                TabletAppDefinition app = quickLaunch.get(idx);
                select(app.id(), app.tabs().isEmpty() ? "" : app.tabs().getFirst().id());
                return true;
            }
        }
        int firstApp = homePage * TabletLauncherLayout.APPS_PER_PAGE;
        for(int visible = 0; visible < TabletLauncherLayout.APPS_PER_PAGE && firstApp + visible < apps.size(); visible++){
            if(TabletLauncherLayout.app(bounds, visible).contains(mouseX, mouseY)){
                TabletAppDefinition app = apps.get(firstApp + visible);
                select(app.id(), app.tabs().isEmpty() ? "" : app.tabs().getFirst().id());
                return true;
            }
        }
        return false;
    }

    // Handle the app click
    private boolean clickApp(double mouseX, double mouseY) {
        // -----------------------------------------------------APP CONTROLS-----------------------------------------------------
        TabletAppDefinition app = selectedApp();
        if (app == null) return false;
        int contentLeft = contentLeft();
        int contentWidth = contentWidth();
        TabletAppClientRenderer renderer = TabletAppClientRegistry.renderer(app.id());
        if (renderer == null || !renderer.ownsAppSurface()) {
            if (!placed && usesReaderMode(app) && inside(mouseX, mouseY, contentLeft + contentWidth - 92,
                    top + 34, 92, 18)) {
                if (!placed && state.mode() == TabletInteractionMode.READER) {
                    state = state.withMode(TabletInteractionMode.STANDARD, "");
                    send("mode_cycle", TabletInteractionMode.STANDARD.id());
                } else {
                    beginReaderMode(readerActionFor(app));
                }
                return true;
            }
            int gap = 3;
            List<TabletTabDefinition> tabs = visibleTabs(app);
            int tabWidth = tabs.isEmpty() ? contentWidth
                    : Math.max(44, (contentWidth - gap * (tabs.size() - 1)) / tabs.size());
            int tabX = contentLeft;
            for (TabletTabDefinition tab : tabs) {
                if (inside(mouseX, mouseY, tabX, top + PANEL_HEIGHT - 43, tabWidth, 26)) {
                    select(app.id(), tab.id());
                    return true;
                }
                tabX += tabWidth + gap;
            }
        }

        // -----------------------------------------------------BUILT IN APPS-----------------------------------------------------
        if (isBuiltInApp(app, "rdp") && renderer == null) {
            return clickRdpNativeApp(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        if (isBuiltInApp(app, "journey")) {
            return clickJourneyNativeApp(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        if (isBuiltInApp(app, "block360") && (renderer == null || !"circle".equals(activeTab(app).id()))) {
            return clickBlock360NativeApp(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        if (isBuiltInApp(app, "redstone_link") && renderer == null) {
            return clickRedstoneNativeApp(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        if (isBuiltInApp(app, "scm")) {
            return clickScmNativeApp(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        if (isBuiltInApp(app, "gg_auto") && renderer == null) {
            return clickAutoApp(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        if (isBuiltInApp(app, "nfc") && renderer == null) {
            return clickNfcApp(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        if (renderer != null) {
            boolean handled = renderer.mouseClicked(clientAppContext(app, null, (int) mouseX, (int) mouseY),
                    appClientSession.stateFor(app.id(), renderer), mouseX, mouseY, 0);
            if(handled) appClientSession.saveDrafts();
            return handled || (menu instanceof SmartContainerMenu && super.mouseClicked(mouseX, mouseY, 0));
        }

        int actionIndex = 0;
        TabletTabDefinition active = activeTab(app);
        List<String> visibleActions = visibleActions(active);
        int actionColumns = visibleActions.size() > 8 ? 3 : 2;
        int actionGap = 5;
        int actionWidth = (contentWidth - actionGap * (actionColumns - 1)) / actionColumns;
        for (String action : visibleActions) {
            int x = contentLeft + actionIndex % actionColumns * (actionWidth + actionGap);
            int y = top + 88 + actionIndex / actionColumns * 29;
            if (y > top + PANEL_HEIGHT - 91) break;
            if (inside(mouseX, mouseY, x, y, actionWidth, 23)) {
                beginAction(action);
                return true;
            }
            actionIndex++;
        }
        int footerY = top + PANEL_HEIGHT - 73;
        if (!placed && (isBuiltInApp(app, "scm") || isBuiltInApp(app, "rdp"))
                && !state.selections().isEmpty()
                && inside(mouseX, mouseY, contentLeft, footerY, 144, 20)) {
            state = state.withMode(TabletInteractionMode.PUSH, "push_configured");
            send("begin_push", "push_configured");
            onClose();
            return true;
        }
        return false;
    }

    // Handle the rdp app click
    private boolean clickRdpApp(double mouseX, double mouseY, TabletAppDefinition app,
                                int contentLeft, int contentWidth) {
        if (inside(mouseX, mouseY, contentLeft + contentWidth - 70, top + 81, 70, 18)) {
            send("refresh", "");
            return true;
        }
        List<CompoundTag> controls = rdpControls(appData(app.id()));
        for (int idx = 0; idx < Math.min(6, controls.size()); idx++) {
            CompoundTag control = controls.get(idx);
            int cardGap = 8;
            int cardWidth = (contentWidth - cardGap) / 2;
            int x = contentLeft + idx % 2 * (cardWidth + cardGap);
            int y = top + 106 + idx / 2 * 34;
            if (!control.getBoolean("Interactive")
                    || surfaceProjection() && "text_input".equals(control.getString("Type"))
                    || !inside(mouseX, mouseY, x, y, cardWidth, 28)) {
                continue;
            }
            String action = control.getString("Action");
            switch (control.getString("Type")) {
                case "slider" -> {
                    double minimum = control.getDouble("Min");
                    double maximum = control.getDouble("Max");
                    if (!(maximum > minimum)) maximum = minimum + 1.0D;
                    double fraction = Math.max(0.0D, Math.min(1.0D, (mouseX - x) / cardWidth));
                    send(action, Double.toString(minimum + (maximum - minimum) * fraction));
                }
                case "text_input" -> beginRdpTextInput(action, control);
                default -> send(action, control.getString("CurrentValue"));
            }
            return true;
        }
        int footerY = top + PANEL_HEIGHT - 73;
        if (!placed && !state.selections().isEmpty()
                && inside(mouseX, mouseY, contentLeft, footerY, 144, 20)) {
            state = state.withMode(TabletInteractionMode.PUSH, "push_configured");
            send("begin_push", "push_configured");
            onClose();
            return true;
        }
        return false;
    }

    // Handle the rdp native app click
    private boolean clickRdpNativeApp(double mouseX, double mouseY, TabletAppDefinition app,
                                      int contentLeft, int contentWidth) {
        if ("settings".equals(activeTab(app).id())) {
            return clickPerAppSettings(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        if (inside(mouseX, mouseY, contentLeft + contentWidth - 78, top + 76, 66, 19)) {
            send("refresh", "");
            return true;
        }
        ListTag devices = appData(app.id()).getList("Devices", Tag.TAG_COMPOUND);
        for (int idx = 0; idx < Math.min(3, devices.size()); idx++) {
            CompoundTag device = devices.getCompound(idx);
            int y = top + 108 + idx * 42;
            String key = device.getString("Key");
            boolean computer = "computer".equals(device.getString("Type"));
            int right = contentLeft + contentWidth;
            if (device.getBoolean("Online")) {
                int controlX = computer ? right - 132 : right - 230;
                if (inside(mouseX, mouseY, controlX, y + 8, 56, 21)) {
                    send("remote_control", key);
                    return true;
                }
                if (!computer && inside(mouseX, mouseY, right - 170, y + 8, 48, 21)) {
                    send("open_graph", key);
                    return true;
                }
                if (!computer && inside(mouseX, mouseY, right - 118, y + 8, 42, 21)) {
                    send("open_plotter", key);
                    return true;
                }
            }
            if (inside(mouseX, mouseY, right - 72, y + 8, 34, 21)) {
                beginTextEdit("rename_controller", LocalizedText.get("createthrusters.text.controller_name"), key + "|" + device.getString("Name"));
                return true;
            }
            if (inside(mouseX, mouseY, right - 34, y + 8, 24, 21)) {
                send("remove_controller", key);
                return true;
            }
        }
        return false;
    }

    // Handle the journey native app click
    private boolean clickJourneyNativeApp(double mouseX, double mouseY, TabletAppDefinition app,
                                          int contentLeft, int contentWidth) {
        String tab = activeTab(app).id();
        if ("settings".equals(tab)) {
            return clickPerAppSettings(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        CompoundTag data = appData(app.id());
        if ("search".equals(tab) && !journeyPicker.isBlank()) {
            int pickerX = "from".equals(journeyPicker) ? contentLeft + 10 : contentLeft + 200;
            String filter = actionInput.getValue().strip().toLowerCase(Locale.ROOT);
            List<String> choices = new ArrayList<>();
            appendJourneyChoices(choices, data.getList("Docks", Tag.TAG_COMPOUND), filter);
            appendJourneyChoices(choices, data.getList("TrainStations", Tag.TAG_COMPOUND), filter);
            journeyPickerScroll = Mth.clamp(journeyPickerScroll, 0, Math.max(0, choices.size() - 4));
            for (int visible = 0; visible < Math.min(4, choices.size()); visible++) {
                int idx = journeyPickerScroll + visible;
                if (inside(mouseX, mouseY, pickerX + 4, top + 148 + visible * 18, 172, 17)) {
                    if ("from".equals(journeyPicker)) journeyFrom = choices.get(idx);
                    else journeyTo = choices.get(idx);
                    journeyPicker = "";
                    actionInput.setVisible(false);
                    setFocused(null);
                    return true;
                }
            }
        }
        if ("search".equals(tab) && inside(mouseX, mouseY,
                contentLeft + 10, top + 76, 180, 42)) {
            beginJourneyPicker("from", contentLeft + 10);
            return true;
        }
        if ("search".equals(tab) && inside(mouseX, mouseY,
                contentLeft + 200, top + 76, 180, 42)) {
            beginJourneyPicker("to", contentLeft + 200);
            return true;
        }
        if ("search".equals(tab) && inside(mouseX, mouseY,
                contentLeft + 390, top + 84, 56, 34)) {
            if (!journeyFrom.isBlank() && !journeyTo.isBlank()) {
                send("journey_search", journeyFrom + "|" + journeyTo);
            }
            return true;
        }
        if ("search".equals(tab) && inside(mouseX, mouseY,
                contentLeft + 390, top + 119, 56, 18)
                && !journeyFrom.isBlank() && !journeyTo.isBlank()) {
            send("journey_save", journeyFrom + " -> " + journeyTo);
            return true;
        }
        if ("saved".equals(tab)) {
            ListTag saved = data.getList("Saved", Tag.TAG_COMPOUND);
            for (int idx = 0; idx < Math.min(5, saved.size()); idx++) {
                int y = top + 91 + idx * 29;
                if (inside(mouseX, mouseY, contentLeft + contentWidth - 31, y, 31, 25)) {
                    send("journey_remove", saved.getCompound(idx).getString("Route"));
                    return true;
                }
            }
        }
        return false;
    }

    // Begin the journey picker
    private void beginJourneyPicker(String side, int x) {
        journeyPicker = side;
        journeyPickerScroll = 0;
        resetEditorInputLayout();
        actionInput.setValue("");
        actionInput.setHint(Component.translatable("createthrusters.text.search_docks_and_stations"));
        actionInput.setX(x + 6);
        actionInput.setY(top + 125);
        actionInput.setWidth(168);
        actionInput.setVisible(true);
        setInitialFocus(actionInput);
    }

    // Handle the block360 native app click
    private boolean clickBlock360NativeApp(double mouseX, double mouseY,
                                           TabletAppDefinition app, int contentLeft, int contentWidth) {
        String tab = activeTab(app).id();
        if ("settings".equals(tab) || "places".equals(tab)) {
            return clickPerAppSettings(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        int panelX = contentLeft + 296;
        if (!surfaceProjection() && inside(mouseX, mouseY, panelX, top + 99, 150, 22)) {
            beginAction("add_friend");
            return true;
        }
        ListTag pending = appData(app.id()).getList("Pending", Tag.TAG_COMPOUND);
        ListTag friends = appData(app.id()).getList("Friends", Tag.TAG_COMPOUND);
        for (int idx = 0; idx < Math.min(6, friends.size()); idx++) {
            CompoundTag friend = friends.getCompound(idx);
            int x = contentLeft + 30 + idx % 3 * 86;
            int y = top + 92 + idx / 3 * 70;
            if (friend.getBoolean("Online") && inside(mouseX, mouseY,
                    x - 10, y + 50, 54, 16)) {
                send("navigate_friend", friend.getString("Uuid"));
                return true;
            }
        }
        if (!pending.isEmpty() && inside(mouseX, mouseY,
                panelX + 94, top + 139, 49, 20)) {
            send("accept_friend", pending.getCompound(0).getString("Uuid"));
            return true;
        }
        if (inside(mouseX, mouseY, panelX, top + 181, 72, 20)) {
            send("refresh", "");
            return true;
        }
        return false;
    }

    // Handle the redstone native app click
    private boolean clickRedstoneNativeApp(double mouseX, double mouseY,
                                           TabletAppDefinition app, int contentLeft, int contentWidth) {
        // -----------------------------------------------------TAB CHECK-----------------------------------------------------
        String tab = activeTab(app).id();
        if ("settings".equals(tab)) {
            return clickPerAppSettings(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        CompoundTag data = appData(app.id());
        ListTag channels = data.getList("Channels", Tag.TAG_COMPOUND);
        ListTag items = data.getList("FrequencyItems", Tag.TAG_COMPOUND);
        // ------------------------------------CHANNEL EDITOR------------------------------------
        if ("redstone_editor".equals(editingAction)) {
            if (redstoneFrequencyModal) {
                if (inside(mouseX, mouseY, contentLeft + REDSTONE_MODAL_FIRST_SLOT_X,
                        top + REDSTONE_MODAL_FIRST_SLOT_Y, 20, 20)) {
                    openRedstoneItemPicker(0);
                    return true;
                }
                if (inside(mouseX, mouseY, contentLeft + REDSTONE_MODAL_SECOND_SLOT_X,
                        top + REDSTONE_MODAL_SECOND_SLOT_Y, 20, 20)) {
                    openRedstoneItemPicker(1);
                    return true;
                }
                int inventorySlot = redstoneInventorySlotAt(mouseX, mouseY);
                if (inventorySlot >= 0) {
                    Player player = Minecraft.getInstance().player;
                    ItemStack stack = player == null
                            ? ItemStack.EMPTY : player.getInventory().getItem(inventorySlot);
                    if (!stack.isEmpty()) acceptRedstoneGhost(redstoneFrequencyTarget, stack);
                    return true;
                }
                if (inside(mouseX, mouseY, contentLeft + contentWidth - 92,
                        top + 204, 70, 21)) {
                    redstoneFrequencyModal = false;
                    actionInput.setVisible(true);
                    return true;
                }
                return false;
            }
            if (inside(mouseX, mouseY, contentLeft + 54, top + 98, 132, 23)) {
                redstoneFrequencyModal = true;
                redstoneFrequencyTarget = redstoneFirstGhost.isEmpty() ? 0 : 1;
                actionInput.setVisible(false);
                setFocused(null);
                return true;
            }
            if (inside(mouseX, mouseY, contentLeft + 194, top + 98, 120, 23)) {
                redstoneFirstGhost = withNextRedstoneColor(redstoneFirstGhost);
                return true;
            }
            if (inside(mouseX, mouseY, contentLeft + 322, top + 98, 124, 23)) {
                redstoneSecondGhost = withNextRedstoneColor(redstoneSecondGhost);
                return true;
            }
            String[] modes = {"button", "toggle", "slider"};
            for (int idx = 0; idx < modes.length; idx++) {
                if (inside(mouseX, mouseY, contentLeft + idx * 100, top + 151, 92, 22)) {
                    redstoneMode = modes[idx];
                    return true;
                }
            }
            if (inside(mouseX, mouseY, contentLeft, top + 194, 300, 20)) {
                redstoneStrength = (int) Math.round(Math.max(0.0D, Math.min(1.0D,
                        (mouseX - contentLeft) / 300.0D)) * 15.0D);
                return true;
            }
            if (inside(mouseX, mouseY, contentLeft + 320, top + 190, 126, 25)) {
                saveRedstoneEditor();
                return true;
            }
            return false;
        }
        // -----------------------------------------------------DEVICE LIST-----------------------------------------------------
        if ("devices".equals(tab) && !surfaceProjection()) {
            if (inside(mouseX, mouseY, contentLeft + contentWidth - 145, top + 70, 92, 23)) {
                beginRedstoneEditor(null, data);
                return true;
            }
            if (inside(mouseX, mouseY, contentLeft + contentWidth - 48, top + 70, 48, 23)) {
                beginAction("bind_channel");
                return true;
            }
        }
        // -----------------------------------------------------CHANNEL LIST-----------------------------------------------------
        int firstIndex = redstonePage * 4;
        for (int visible = 0; visible < 4 && firstIndex + visible < channels.size(); visible++) {
            CompoundTag channel = channels.getCompound(firstIndex + visible);
            int cardWidth = (contentWidth - 8) / 2;
            int x = contentLeft + visible % 2 * (cardWidth + 8);
            int y = top + 101 + visible / 2 * 64;
            String id = channel.getUUID("Id").toString();
            String mode = channel.getString("Mode");
            if (inside(mouseX, mouseY, x + cardWidth - 58, y + 8, 49, 21)) {
                if ("button".equals(mode)) send("channel_button", id);
                else if ("toggle".equals(mode)) send("channel_toggle", id);
                return true;
            }
            if (inside(mouseX, mouseY, x + 12, y + 37, cardWidth - 24, 20)) {
                int strength = (int) Math.round(Math.max(0.0D, Math.min(1.0D,
                        (mouseX - x - 12) / (cardWidth - 24.0D))) * 15.0D);
                send("slider".equals(mode) ? "channel_slider" : "channel_strength",
                        id + "|" + strength);
                return true;
            }
            if ("devices".equals(tab) && !surfaceProjection()
                    && inside(mouseX, mouseY, x + cardWidth - 43, y + 31, 43, 24)) {
                beginRedstoneEditor(channel, data);
                return true;
            }
        }
        return false;
    }

    // Handle the SCM native app click
    private boolean clickScmNativeApp(double mouseX, double mouseY, TabletAppDefinition app,
                                      int contentLeft, int contentWidth) {
        String tab = activeTab(app).id();
        if ("settings".equals(tab)) {
            return clickPerAppSettings(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        CompoundTag data = appData(app.id());
        ListTag targets = data.getList("Targets", Tag.TAG_COMPOUND);
        CompoundTag selected = selectedRow(targets);
        if("permissions".equals(tab)){
            return clickScmPermissions(mouseX, mouseY, data, selected, contentLeft, contentWidth);
        }
        if ("ships".equals(tab)) {
            for (int idx = 0; idx < Math.min(5, targets.size()); idx++) {
                int y = top + 86 + idx * 29;
                if (inside(mouseX, mouseY, contentLeft, y, 176, 25)) {
                    send("select_target", targets.getCompound(idx).getString("Key"));
                    return true;
                }
            }
            if (selected == null) return false;
            String[] actions = {"manual_control", "navigate", "follow", "climb",
                    "hover", "initialize", "dock"};
            int panelX = contentLeft + 187;
            for (int idx = 0; idx < actions.length; idx++) {
                int x = panelX + idx % 2 * 130;
                int y = top + 105 + idx / 2 * 29;
                if (inside(mouseX, mouseY, x, y, 124, 23)) {
                    if("dock".equals(actions[idx])) beginTextEdit("dock", LocalizedText.get("gadgetsngizmos.text.dock_name"), "");
                    else beginAction(actions[idx]);
                    return true;
                }
            }
            return false;
        }
        if (selected == null) {
            for (int idx = 0; idx < Math.min(4, targets.size()); idx++) {
                if (inside(mouseX, mouseY, contentLeft, top + 129 + idx * 27,
                        contentWidth, 23)) {
                    send("select_target", targets.getCompound(idx).getString("Key"));
                    return true;
                }
            }
            return false;
        }
        if ("landing".equals(tab) && "dock".equals(selected.getString("Kind"))) {
            ListTag zones = data.getList("LandingZones", Tag.TAG_COMPOUND);
            for (int idx = 0; idx < Math.min(3, zones.size()); idx++) {
                CompoundTag row = zones.getCompound(idx);
                int y = top + 190 + idx * 18;
                if (inside(mouseX, mouseY, contentLeft + 235, y, 70, 17)) {
                    send("select_landing_zone", row.getUUID("Id").toString());
                    return true;
                }
                if (inside(mouseX, mouseY, contentLeft + 312, y, 54, 17)) {
                    send("remove_landing_zone", row.getUUID("Id").toString());
                    return true;
                }
            }
            if (inside(mouseX, mouseY, contentLeft + 374, top + 190, 72, 22)) {
                beginAction("landing_zone");
                return true;
            }
            return false;
        }
        if ("logistics".equals(tab)) {
            if (inside(mouseX, mouseY, contentLeft + contentWidth - 68,
                    top + 120, 68, 20) && selected.getBoolean("Pilot")) {
                beginAction("schedule");
                return true;
            }
            return false;
        }
        String[] actions = {"initialize", "hover", "stop", "landing_zone"};
        for (int idx = 0; idx < actions.length; idx++) {
            int cardWidth = (contentWidth - 8) / 2;
            int x = contentLeft + idx % 2 * (cardWidth + 8);
            int y = top + 139 + idx / 2 * 47;
            if (inside(mouseX, mouseY, x, y, cardWidth, 40)) {
                if ("landing_zone".equals(actions[idx])) select(app.id(), "landing");
                else send(actions[idx], "");
                return true;
            }
        }
        return false;
    }

    // Handle the auto app click
    private boolean clickAutoApp(double mouseX, double mouseY, TabletAppDefinition app,
                                 int contentLeft, int contentWidth) {
        if ("settings".equals(activeTab(app).id())) {
            return clickPerAppSettings(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        if (!appData(app.id()).getBoolean("Available")) return false;
        if (inside(mouseX, mouseY, contentLeft, top + 204, 104, 23)) {
            beginTextEdit("navigate", "X, Y, Z coordinates", "");
            return true;
        }
        if (inside(mouseX, mouseY, contentLeft + 111, top + 204, 92, 23)) {
            send("hover", "");
            return true;
        }
        if (inside(mouseX, mouseY, contentLeft + 210, top + 204, 92, 23)) {
            send("dock", "");
            return true;
        }
        return false;
    }

    // Handle the nfc app click
    private boolean clickNfcApp(double mouseX, double mouseY, TabletAppDefinition app,
                                int contentLeft, int contentWidth) {
        if ("settings".equals(activeTab(app).id())) {
            return clickPerAppSettings(mouseX, mouseY, app, contentLeft, contentWidth);
        }
        CompoundTag data = appData(app.id());
        if (!placed && inside(mouseX, mouseY, contentLeft + contentWidth - 112,
                data.getBoolean("Available") ? top + 202 : top + 91,
                data.getBoolean("Available") ? 94 : 112, data.getBoolean("Available") ? 23 : 27)) {
            beginAction("nfc_scan");
            return true;
        }
        if (data.getBoolean("Controllable") && inside(mouseX, mouseY,
                contentLeft + 285, top + 150, 150, 22)) {
            int signal = (int) Math.round(Math.max(0.0D, Math.min(1.0D,
                    (mouseX - contentLeft - 285) / 150.0D)) * 15.0D);
            send("nfc_signal", Integer.toString(signal));
            return true;
        }
        return false;
    }

    // Handle the per app settings click
    private boolean clickPerAppSettings(double mouseX, double mouseY, TabletAppDefinition app,
                                        int contentLeft, int contentWidth) {
        CompoundTag settings = appData(app.id()).getCompound("Settings");
        String[] keys = {"primary", "secondary"};
        for (int idx = 0; idx < keys.length; idx++) {
            int y = top + 96 + idx * 48;
            if (inside(mouseX, mouseY, contentLeft + contentWidth - 67, y + 9, 55, 22)) {
                boolean enabled = !"false".equalsIgnoreCase(settings.getString(keys[idx]));
                send("app_setting", keys[idx] + "|" + !enabled);
                return true;
            }
        }
        return false;
    }

    // Handle the block360 app click
    private boolean clickBlock360App(double mouseX, double mouseY, TabletAppDefinition app,
                                     int contentLeft, int contentWidth) {
        if (!surfaceProjection() && inside(mouseX, mouseY,
                contentLeft + contentWidth - 146, top + 81, 72, 18)) {
            beginAction("add_friend");
            return true;
        }
        if (inside(mouseX, mouseY, contentLeft + contentWidth - 70, top + 81, 70, 18)) {
            send("refresh", "");
            return true;
        }
        CompoundTag data = appData(app.id());
        ListTag pending = data.getList("Pending", Tag.TAG_COMPOUND);
        ListTag friends = data.getList("Friends", Tag.TAG_COMPOUND);
        int y = top + 106;
        if (!pending.isEmpty()) {
            y += 12;
            for (int idx = 0; idx < Math.min(2, pending.size()); idx++) {
                CompoundTag row = pending.getCompound(idx);
                if (inside(mouseX, mouseY, contentLeft + contentWidth - 67, y + 2, 62, 18)) {
                    send("accept_friend", row.getString("Uuid"));
                    return true;
                }
                y += 25;
            }
        }
        y += 12;
        int availableRows = Math.max(1, (top + PANEL_HEIGHT - 36 - y) / 27);
        for (int idx = 0; idx < Math.min(availableRows, friends.size()); idx++) {
            CompoundTag row = friends.getCompound(idx);
            if (inside(mouseX, mouseY, contentLeft + contentWidth - 67, y + 3, 62, 18)) {
                send("remove_friend", row.getString("Uuid"));
                return true;
            }
            y += 27;
        }
        return false;
    }

    // Handle the redstone link app click
    private boolean clickRedstoneLinkApp(double mouseX, double mouseY, TabletAppDefinition app,
                                         int contentLeft, int contentWidth) {
        boolean surfaceProjection = surfaceProjection();
        CompoundTag data = appData(app.id());
        ListTag channels = data.getList("Channels", Tag.TAG_COMPOUND);
        int pageCount = Math.max(1, (channels.size() + 3) / 4);
        if (!surfaceProjection && inside(mouseX, mouseY,
                contentLeft + contentWidth - 86, top + 80, 86, 20)) {
            beginAction("bind_channel");
            return true;
        }
        if (pageCount > 1 && inside(mouseX, mouseY,
                contentLeft + contentWidth - 160, top + 80, 28, 20)) {
            redstonePage = (redstonePage + pageCount - 1) % pageCount;
            return true;
        }
        if (pageCount > 1 && inside(mouseX, mouseY,
                contentLeft + contentWidth - 116, top + 80, 28, 20)) {
            redstonePage = (redstonePage + 1) % pageCount;
            return true;
        }
        int first = redstonePage * 4;
        for (int visible = 0; visible < 4 && first + visible < channels.size(); visible++) {
            CompoundTag channel = channels.getCompound(first + visible);
            int y = top + 105 + visible * 36;
            String id = channel.getUUID("Id").toString();
            String mode = channel.getString("Mode");
            if (inside(mouseX, mouseY, contentLeft + 190, y + 7, 58, 18)) {
                String nextMode = "button".equals(mode) ? "toggle"
                        : "toggle".equals(mode) ? "slider" : "button";
                send("channel_mode", id + "|" + nextMode);
                return true;
            }
            boolean controlHit = "slider".equals(mode)
                    ? inside(mouseX, mouseY, contentLeft + 264, y + 9, 91, 14)
                    : inside(mouseX, mouseY, contentLeft + 256, y + 5, 112, 22);
            if (controlHit) {
                if ("slider".equals(mode)) {
                    double fraction = Math.max(0.0D, Math.min(1.0D,
                            (mouseX - contentLeft - 264) / 91.0D));
                    send("channel_slider", id + "|" + Math.round(fraction * 15.0D));
                } else {
                    send("toggle".equals(mode) ? "channel_toggle" : "channel_button", id);
                }
                return true;
            }
            if (!surfaceProjection
                    && inside(mouseX, mouseY, contentLeft + 376, y + 7, 37, 18)) {
                beginRedstoneRename(id, channel.getString("Label"));
                return true;
            }
            int removeX = surfaceProjection ? contentLeft + 376 : contentLeft + 418;
            int removeWidth = surfaceProjection ? 70 : 28;
            if (inside(mouseX, mouseY, removeX, y + 7, removeWidth, 18)) {
                send("channel_remove", id);
                return true;
            }
        }
        return false;
    }

    // Begin the rdp text input
    private void beginRdpTextInput(String action, CompoundTag control) {
        if (surfaceProjection()) {
            openProjectedTextInput(action, control.getString("Text"),
                    control.getString("CurrentValue"), "");
            return;
        }
        resetEditorInputLayout();
        editingAction = action;
        editingPrompt = control.getString("Text");
        editingValuePrefix = "";
        actionInput.setValue(control.getString("CurrentValue"));
        actionInput.setHint(Component.translatable("createthrusters.text.enter_remote_text"));
        actionInput.setVisible(true);
        setInitialFocus(actionInput);
    }

    // Begin the action
    private void beginAction(String action) {
        if (surfaceProjection() && keyboardAction(action)) {
            openProjectedTextInput(action, prompt(action), "", "");
            return;
        }
        if (readerAction(action) && !placed) {
            beginReaderMode(action);
            return;
        }
        if (keyboardAction(action)) {
            resetEditorInputLayout();
            editingAction = action;
            editingPrompt = prompt(action);
            editingValuePrefix = "";
            actionInput.setValue("");
            actionInput.setHint(Component.literal(placeholder(action)));
            actionInput.setVisible(true);
            setInitialFocus(actionInput);
            return;
        }
        send(action, "");
    }

    // Begin the redstone rename
    private void beginRedstoneRename(String id, String label) {
        if (surfaceProjection()) {
            openProjectedTextInput("channel_rename", LocalizedText.get("createthrusters.text.channel_name"), label, id + "|");
            return;
        }
        resetEditorInputLayout();
        editingAction = "channel_rename";
        editingPrompt = LocalizedText.get("createthrusters.text.channel_name");
        editingValuePrefix = id + "|";
        actionInput.setValue(label);
        actionInput.setHint(Component.translatable("createthrusters.text.channel_name"));
        actionInput.setVisible(true);
        setInitialFocus(actionInput);
    }

    // Use the same save path for the editor button and keyboard submission
    private void saveRedstoneEditor(){
        if(redstoneFrequencyModal) return;
        if(redstoneFirstGhost.isEmpty() || redstoneSecondGhost.isEmpty()){
            if(minecraft != null && minecraft.player != null) minecraft.player.displayClientMessage(
                    Component.translatable("createthrusters.text.choose_both_frequency_items_before_saving_the_control"), true);
            return;
        }
        String name = actionInput.getValue().isBlank() ? LocalizedText.get("createthrusters.text.redstone_control") : actionInput.getValue().strip();
        String encoded = BuiltInRegistries.ITEM.getKey(redstoneFirstGhost.getItem()) + "|"
                + redstoneColor(redstoneFirstGhost) + "|"
                + BuiltInRegistries.ITEM.getKey(redstoneSecondGhost.getItem()) + "|"
                + redstoneColor(redstoneSecondGhost) + "|"
                + redstoneMode + "|" + redstoneStrength + "|" + name;
        PacketDistributor.sendToServer(new DiagnosticTabletActionPayload(placed, hand,
                tabletPos, tabletSubLevelId, sourceTabletId, DiagnosticTabletData.appId("redstone_link"),
                "devices", redstoneEditingId.isBlank() ? "channel_create" : "channel_update",
                redstoneEditingId.isBlank() ? encoded : redstoneEditingId + "|" + encoded));
        stopEditing();
        redstoneEditingId = "";
    }

    // Begin the redstone editor
    private void beginRedstoneEditor(CompoundTag channel, CompoundTag data) {
        if (surfaceProjection()) return;
        editingAction = "redstone_editor";
        redstoneEditingId = channel == null ? "" : channel.getUUID("Id").toString();
        redstoneMode = channel == null ? "button" : channel.getString("Mode");
        redstoneStrength = channel == null ? 15 : channel.getInt("Strength");
        redstoneFrequencyModal = false;
        redstoneFrequencyTarget = 0;
        redstoneFirstGhost = itemStack(channel == null ? "" : channel.getString("FirstItem"),
                channel == null ? -1 : channel.getInt("FirstColor"));
        redstoneSecondGhost = itemStack(channel == null ? "" : channel.getString("SecondItem"),
                channel == null ? -1 : channel.getInt("SecondColor"));
        actionInput.setValue(channel == null ? "" : channel.getString("Label"));
        actionInput.setHint(Component.translatable("createthrusters.text.control_name"));
        actionInput.setVisible(true);
        actionInput.setX(contentLeft() + 38);
        actionInput.setY(top + 214);
        actionInput.setWidth(250);
        secondaryInput.setVisible(false);
        ListTag items = data.getList("FrequencyItems", Tag.TAG_COMPOUND);
        redstoneFirstIndex = frequencyIndex(items, channel == null ? "" : channel.getString("FirstItem"));
        redstoneSecondIndex = frequencyIndex(items, channel == null ? "" : channel.getString("SecondItem"));
        setInitialFocus(actionInput);
    }

    // Get the item stack
    private static ItemStack itemStack(String id) {
        return itemStack(id, -1);
    }

    // Get the item stack
    private static ItemStack itemStack(String id, int col) {
        ResourceLocation resource = ResourceLocation.tryParse(id);
        ItemStack stack = resource == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(resource)
                .map(item -> new ItemStack(item, 1)).orElse(ItemStack.EMPTY);
        if (!stack.isEmpty() && col >= 0) {
            stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR,
                    new net.minecraft.world.item.component.DyedItemColor(col, false));
        }
        return stack;
    }

    // Get the redstone color
    private static int redstoneColor(ItemStack stack) {
        net.minecraft.world.item.component.DyedItemColor col = stack.get(
                net.minecraft.core.component.DataComponents.DYED_COLOR);
        return col == null ? -1 : col.rgb();
    }

    // Get the redstone button color
    private static int redstoneButtonColor(ItemStack stack, int fallback) {
        int col = redstoneColor(stack);
        return col < 0 ? fallback : 0xFF000000 | col;
    }

    // Copy the diagnostic tablet with the next redstone color
    private static ItemStack withNextRedstoneColor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return stack;
        int current = redstoneColor(stack);
        int next = REDSTONE_CONTROL_COLORS[0];
        for (int idx = 0; idx < REDSTONE_CONTROL_COLORS.length; idx++) {
            if (REDSTONE_CONTROL_COLORS[idx] == current) {
                next = REDSTONE_CONTROL_COLORS[(idx + 1) % REDSTONE_CONTROL_COLORS.length];
                break;
            }
        }
        ItemStack coloured = stack.copyWithCount(1);
        coloured.set(net.minecraft.core.component.DataComponents.DYED_COLOR,
                new net.minecraft.world.item.component.DyedItemColor(next, false));
        return coloured;
    }

    // Begin the text edit
    private void beginTextEdit(String action, String prompt, String val) {
        if (surfaceProjection()) {
            openProjectedTextInput(action, prompt, val, "");
            return;
        }
        resetEditorInputLayout();
        editingAction = action;
        editingPrompt = prompt;
        editingValuePrefix = "";
        actionInput.setValue(val == null ? "" : val);
        actionInput.setHint(Component.literal(prompt));
        actionInput.setVisible(true);
        secondaryInput.setVisible(false);
        setInitialFocus(actionInput);
    }

    // Open the projected text input
    private void openProjectedTextInput(String action, String prompt, String initial,
                                        String prefix) {
        Minecraft.getInstance().setScreen(new ControllerTextInputScreen(null,
                Component.translatable("block.createthrusters.diagnostic_tablet"), Component.literal(prompt), initial,
                val -> send(action, prefix + val), 192));
    }

    // Reset the editor input layout
    private void resetEditorInputLayout() {
        actionInput.setX(contentLeft() + 10);
        actionInput.setY(top + PANEL_HEIGHT - 66);
        actionInput.setWidth(contentWidth() - 104);
        secondaryInput.setX(contentLeft() + 10);
        secondaryInput.setY(top + PANEL_HEIGHT - 43);
        secondaryInput.setWidth(contentWidth() - 104);
    }

    // Stop the editing
    private void stopEditing() {
        editingAction = "";
        editingPrompt = "";
        editingValuePrefix = "";
        actionInput.setVisible(false);
        secondaryInput.setVisible(false);
        setFocused(null);
    }

    // Select the diagnostic tablet
    private void select(ResourceLocation app, String tab) {
        if(smartContainer && !com.rieno.gadgetsandgizmos.content.SmartContainerManifest.ID.equals(app)) return;
        stopEditing();
        state = state.withApp(app, tab);
        if(menu instanceof SmartContainerMenu storage) storage.selectClientTab(tab);
        if(com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.MANIFEST.id().equals(app)){
            state = state.withMode(TabletInteractionMode.STANDARD, "");
        }
        observedSelectedDefinition = TabletAppRegistry.definition(app);
        send("select", "");
        reqActiveAppSnapshot();
    }

    // Request the active app snapshot
    private void reqActiveAppSnapshot() {
        TabletAppDefinition app = selectedApp();
        if(app != null){
            var renderer = TabletAppClientRegistry.renderer(app.id());
            if(renderer == null) send("refresh", "");
            else renderer.refresh(clientAppContext(app, null, 0, 0), appClientSession.stateFor(app.id(), renderer));
        }
        requestSettingsSnapshot();
    }

    // Request the settings snapshot
    private void requestSettingsSnapshot() {
        if(smartContainer) return;
        PacketDistributor.sendToServer(new DiagnosticTabletActionPayload(placed, hand,
                tabletPos, tabletSubLevelId, sourceTabletId,
                DiagnosticTabletData.appId("settings"), "tablet", "background_refresh", ""));
    }

    // Send the diagnostic tablet
    private void send(String action, String val) {
        if(menu instanceof SmartContainerMenu storage){
            if("storage_control".equals(action)){
                try{ minecraft.gameMode.handleInventoryButtonClick(storage.containerId, Integer.parseInt(val)); }
                catch(NumberFormatException ignored){}
                return;
            }
            if("refresh".equals(action)) action = "menu_refresh";
        }
        TabletAppDefinition app = selectedApp();
        String tab = app == null ? state.tab() : activeTab(app).id();
        PacketDistributor.sendToServer(new DiagnosticTabletActionPayload(placed, hand,
                tabletPos, tabletSubLevelId, sourceTabletId, state.app(), tab, action,
                val == null ? "" : val));
    }

    // Get the client app context
    private TabletAppClientContext clientAppContext(TabletAppDefinition app,
                                                    GuiGraphics graphics, int mouseX, int mouseY) {
        appClientSession.bindDrafts(Minecraft.getInstance().getConnection(), sourceTabletId);
        TabletAppClientSurface surface = ownsTabletSurface(app)
                ? new TabletAppClientSurface(left, top, PANEL_WIDTH, PANEL_HEIGHT)
                : new TabletAppClientSurface(left + 3, top + STATUS_BAR_HEIGHT,
                        PANEL_WIDTH - 6, PANEL_HEIGHT - STATUS_BAR_HEIGHT - 3);
        return new TabletAppClientContext(app, activeTab(app), appData(app.id()), graphics, font,
                contentLeft(), top + 69, contentWidth(), PANEL_HEIGHT - 112,
                surface,
                mouseX, mouseY, this::sendClientAppAction, this::reqActiveAppSnapshot,
                new TabletAppClientUi(){
                    @Override public boolean projected(){ return surfaceProjection(); }
                    @Override public boolean placed(){ return placed; }
                    @Override public TabletInteractionMode interactionMode(){ return state.mode(); }
                    @Override public void beginReader(String pendingAction){ sendClientAppAction("begin_reader", pendingAction); }
                    @Override public void setInteractionMode(TabletInteractionMode mode){
                        if(mode == null) return;
                        state = state.withMode(mode, "");
                        send("mode_cycle", mode.id());
                    }
                    @Override public void selectTab(String tabId){
                        if(app.tabs().stream().anyMatch(tab -> tab.id().equals(tabId))) select(app.id(), tabId);
                    }
                    @Override public void openApp(ResourceLocation appId, String tabId){
                        if(installedApps().stream().anyMatch(installed -> installed.id().equals(appId))) select(appId, tabId);
                    }
                    @Override public TabletMenuInventory inventory(){
                        return menu instanceof SmartContainerMenu ? new TabletMenuInventory(menu, leftPos, topPos) : null;
                    }

                    @Override public void editText(String prompt, String initial, int maximumLength, java.util.function.Consumer<String> accept){
                        appDialogOpen = !surfaceProjection();
                        Minecraft.getInstance().setScreen(new ControllerTextInputScreen(surfaceProjection() ? null : DiagnosticTabletScreen.this,
                                Component.translatable("block.createthrusters.diagnostic_tablet"), Component.literal(prompt), initial, val -> {
                                    accept.accept(val);
                                    appClientSession.saveDrafts();
                                }, maximumLength));
                    }

                    @Override public void pickItem(ResourceLocation selected, java.util.function.Consumer<ResourceLocation> accept){
                        appDialogOpen = !surfaceProjection();
                        Minecraft.getInstance().setScreen(new ItemPickerScreen(
                                surfaceProjection() ? null : DiagnosticTabletScreen.this, selected, val -> {
                                    accept.accept(val);
                                    appClientSession.saveDrafts();
                                }));
                    }

                    @Override public void pickFluidContainer(ResourceLocation selected, ResourceLocation fluid,
                                                               int millibuckets,
                                                               java.util.function.Consumer<ResourceLocation> accept){
                        appDialogOpen = !surfaceProjection();
                        Minecraft.getInstance().setScreen(new ItemPickerScreen(
                                surfaceProjection() ? null : DiagnosticTabletScreen.this, selected, val -> {
                                    accept.accept(val);
                                    appClientSession.saveDrafts();
                                }, stack -> {
                                    var access = com.rieno.gadgetsandgizmos.lib.worker.WorkerContainerAccess
                                            .fluidHandler(stack.copyWithCount(1));
                                    var selectedFluid = BuiltInRegistries.FLUID.get(fluid);
                                    return access instanceof net.neoforged.neoforge.fluids.capability.IFluidHandlerItem
                                            && selectedFluid != null && access.fill(
                                            new net.neoforged.neoforge.fluids.FluidStack(selectedFluid, millibuckets),
                                            net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE)
                                            == millibuckets;
                                },
                                LocalizedText.get("createthrusters.text.select_fluid_container")));
                    }
                });
    }

    // Apply mode changes requested by an app surface through the host tablet
    private void sendClientAppAction(String action, String val){
        if("schematic_preview".equals(action) && com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.DIGISABLE.id().equals(state.app())){
            try{
                java.util.UUID id = java.util.UUID.fromString(val);
                if(com.rieno.gadgetsandgizmos.lib.client.schematic.ClientSchematicFiles.contains(id)){
                    var request = new DiagnosticTabletActionPayload(placed, hand, tabletPos, tabletSubLevelId,
                            sourceTabletId, state.app(), "schematics", action, val);
                    com.rieno.gadgetsandgizmos.lib.client.schematic.ClientSchematicFiles.upload(id,
                            chunk -> PacketDistributor.sendToServer(new com.rieno.gadgetsandgizmos.neoforge.network.DigisableSchematicUploadPayload(
                                    request, chunk.total(), chunk.offset(), chunk.data())),
                            err -> {
                                if(minecraft != null && minecraft.player != null) minecraft.player.displayClientMessage(
                                        Component.literal(err.getMessage()), true);
                            });
                    return;
                }
            }catch(IllegalArgumentException err){
                if(minecraft != null && minecraft.player != null) minecraft.player.displayClientMessage(Component.literal(err.getMessage()), true);
                return;
            }
        }
        if("prepare_extract".equals(action) || "prepare_build".equals(action)){
            if(placed){
                if(minecraft != null && minecraft.player != null) minecraft.player.displayClientMessage(
                        Component.translatable("createthrusters.text.hold_a_tablet_to_place_an_assembly"), true);
                return;
            }
            try{
                com.rieno.gadgetsandgizmos.neoforge.client.tablet.apps.DigisablePlacementClient.begin(
                        hand, state.tabletId(), java.util.UUID.fromString(val), "prepare_build".equals(action));
                send(action, val);
                onClose();
            }catch(IllegalArgumentException err){
                if(minecraft != null && minecraft.player != null) minecraft.player.displayClientMessage(
                        Component.translatable("createthrusters.text.select_a_stored_sublevel_first"), true);
            }
            return;
        }
        if("begin_reader".equals(action)){
            if(placed){
                if(minecraft != null && minecraft.player != null) minecraft.player.displayClientMessage(
                        Component.translatable("createthrusters.text.hold_a_tablet_to_select_a_world_target_in_reader_mode"), true);
            }else beginReaderMode(val);
            return;
        }
        send(action, val);
    }

    // Check if the app owns the area below the status bar
    private boolean ownsAppSurface(TabletAppDefinition app) {
        if (app == null) return false;
        TabletAppClientRenderer renderer = TabletAppClientRegistry.renderer(app.id());
        return renderer != null && renderer.ownsAppSurface();
    }

    // Give a painted app the complete frame while keeping live status and navigation
    private boolean ownsTabletSurface(TabletAppDefinition app){
        if(app == null) return false;
        TabletAppClientRenderer renderer = TabletAppClientRegistry.renderer(app.id());
        return renderer != null && renderer.ownsTabletSurface();
    }

    // Draw the action button
    private void drawActionButton(GuiGraphics graphics, int mouseX, int mouseY,
                                  int x, int y, String text, int accent) {
        drawActionButton(graphics, mouseX, mouseY, x, y, 166, text, accent);
    }

    // Draw the action button
    private void drawActionButton(GuiGraphics graphics, int mouseX, int mouseY,
                                  int x, int y, int width, String text, int accent) {
        boolean hovered = inside(mouseX, mouseY, x, y, width, 23);
        drawNativeCard(graphics, x, y, width, 23, accent, hovered);
        AdvancedControllerV2Theme.drawRoundedRect(graphics, x + 8, y + 8, 7, 7, 4, accent);
        graphics.drawString(font, font.plainSubstrByWidth(text, width - 37), x + 21, y + 8,
                0xFFF0F5FA, false);
        graphics.drawString(font, "›", x + width - 13, y + 7, 0xFF9FB2C8, false);
    }

    // Draw the small button
    private void drawSmallButton(GuiGraphics graphics, int mouseX, int mouseY,
                                 int x, int y, int width, int height, String text, int accent) {
        boolean hovered = inside(mouseX, mouseY, x, y, width, height);
        int col = hovered ? accent : (0xCC000000 | accent & 0x00FFFFFF);
        AdvancedControllerV2Theme.drawRoundedRect(graphics, x, y, width, height,
                Math.min(9, height / 2), col);
        graphics.drawCenteredString(font, text, x + width / 2, y + 6,
                0xFFF7FAFD);
    }

    // Draw the native card
    private void drawNativeCard(GuiGraphics graphics, int x, int y, int width, int height,
                                int accent, boolean hovered) {
        AdvancedControllerV2Theme.drawRoundedRect(graphics, x, y, width, height, 8,
                hovered ? (0x77000000 | accent & 0x00FFFFFF) : 0xD916273B);
        AdvancedControllerV2Theme.drawRoundedRect(graphics, x + 1, y + 1,
                width - 2, height - 2, 7, hovered ? 0xFF253C54 : 0xFF17283B);
    }

    // Draw the app icon
    private void drawAppIcon(GuiGraphics graphics, TabletAppDefinition app,
                             int x, int y, int size) {
        com.rieno.gadgetsandgizmos.lib.client.tablet.TabletAppIcons.render(app, graphics, x, y, size);
    }

    // Get the minimum ecraft time
    private String minecraftTime() {
        long time = Math.floorMod(minecraftDayTime(), 24000L);
        int hours = (int) ((time / 1000L + 6L) % 24L);
        int minutes = (int) ((time % 1000L) * 60L / 1000L);
        return String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
    }

    // Get the world status
    private String worldStatus() {
        Level level = Minecraft.getInstance().level;
        long day = Math.floorDiv(minecraftDayTime(), 24000L) + 1L;
        String weather = level == null ? LocalizedText.get("createthrusters.text.unknown_weather")
                : level.isThundering() ? LocalizedText.get("createthrusters.text.thunder")
                : level.isRaining() ? LocalizedText.get("createthrusters.text.rain")
                : LocalizedText.get("item.createthrusters.contraption_network_linker.clear");
        String season = seasonName(level);
        return season.isBlank() ? LocalizedText.get("createthrusters.text.day") + day + " · " + weather
                : LocalizedText.get("createthrusters.text.day") + day + " · " + season + " · " + weather;
    }

    // Get the minimum ecraft day time
    private long minecraftDayTime() {
        Level level = Minecraft.getInstance().level;
        return level == null ? 0L : level.getDayTime();
    }

    // Get the season name
    private static String seasonName(Level level) {
        if (level == null || !ModList.get().isLoaded("sereneseasons")) return "";
        try {
            Object state = Class.forName("sereneseasons.api.season.SeasonHelper")
                    .getMethod("getSeasonState", Level.class).invoke(null, level);
            if (state == null) return "";
            Object season = state.getClass().getMethod("getSeason").invoke(state);
            return season == null ? "" : season.toString().toLowerCase(Locale.ROOT)
                    .replace('_', ' ');
        } catch (ReflectiveOperationException ignored) {
            return "";
        }
    }

    // Get the notification count
    private int notificationCount() {
        return notificationCount(null);
    }

    // Get the notification count
    private int notificationCount(ResourceLocation appId) {
        int total = 0;
        for (int idx = 0; idx < settingsData().getList("NotificationCounts", Tag.TAG_COMPOUND).size(); idx++) {
            CompoundTag notification = settingsData().getList("NotificationCounts", Tag.TAG_COMPOUND)
                    .getCompound(idx);
            if (appId == null || appId.toString().equals(notification.getString("Id"))) {
                total += Math.max(0, notification.getInt("Count"));
            }
        }
        return total;
    }

    // Get the content left
    private int contentLeft() {
        return left + CONTENT_MARGIN;
    }

    // Get the content width
    private int contentWidth() {
        return PANEL_WIDTH - CONTENT_MARGIN * 2;
    }

    // Reconcile the runtime apps
    private void reconcileRuntimeApps() {
        if(smartContainer) return;
        TabletAppRegistry.Snapshot snapshot = TabletAppRegistry.snapshot();
        if (snapshot.revision() == observedRegistryRevision) return;
        observedRegistryRevision = snapshot.revision();
        if (isHome()) {
            observedSelectedDefinition = null;
            return;
        }
        TabletAppDefinition selected = snapshot.apps().stream()
                .filter(app -> app.id().equals(state.app())).findFirst().orElse(null);
        if (selected == null) {
            if (actionInput != null && !editingAction.isBlank()) stopEditing();
            state = state.withApp(DiagnosticTabletData.appId("home"), "");
            observedSelectedDefinition = null;
            send("select", "");
            return;
        }
        boolean replaced = observedSelectedDefinition != null
                && observedSelectedDefinition != selected;
        if (replaced && actionInput != null && !editingAction.isBlank()) stopEditing();
        String resolvedTab = selected.tabs().stream().anyMatch(tab -> tab.id().equals(state.tab()))
                ? state.tab() : selected.tabs().isEmpty() ? "" : selected.tabs().getFirst().id();
        if (!resolvedTab.equals(state.tab())) {
            state = state.withApp(selected.id(), resolvedTab);
            send("select", "");
        }
        observedSelectedDefinition = selected;
    }

    // Check if this is home
    private boolean isHome() {
        return DiagnosticTabletData.appId("home").equals(state.app());
    }

    // Check if the built is in the app
    private static boolean isBuiltInApp(TabletAppDefinition app, String id) {
        return DiagnosticTabletApps.isCanonicalDefinition(app, id);
    }

    // Get the selected app
    private TabletAppDefinition selectedApp() {
        if(smartContainer) return com.rieno.gadgetsandgizmos.content.SmartContainerManifest.APP;
        return TabletAppRegistry.apps().stream().filter(app -> app.id().equals(state.app()))
                .findFirst().orElse(null);
    }

    // Use the server snapshot for both tab layout and click targets
    private List<TabletTabDefinition> visibleTabs(TabletAppDefinition app){
        if(!com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.DIGISABLE.id().equals(app.id())
                || appData(app.id()).getBoolean("SublevelsAllowed")) return app.tabs();
        return app.tabs().stream().filter(tab -> !"sublevels".equals(tab.id())).toList();
    }

    // Get the active tab
    private TabletTabDefinition activeTab(TabletAppDefinition app) {
        List<TabletTabDefinition> tabs = visibleTabs(app);
        return tabs.stream().filter(tab -> tab.id().equals(state.tab())).findFirst()
                .orElse(tabs.isEmpty()
                        ? new TabletTabDefinition("", Component.empty(), List.of()) : tabs.getFirst());
    }

    // Get the app data
    private CompoundTag appData(ResourceLocation appId) {
        return DiagnosticTabletClientAppData.get(appId, placed, sourceTabletId,
                tabletSubLevelId, placed ? tabletPos : null);
    }

    // Get the settings data
    private CompoundTag settingsData() {
        return appData(DiagnosticTabletData.appId("settings"));
    }

    // Get the installed apps
    private List<TabletAppDefinition> installedApps() {
        ListTag rows = settingsData().getList("Apps", Tag.TAG_COMPOUND);
        if (rows.isEmpty()) {
            TabletAppDefinition settings = TabletAppRegistry.definition(
                    DiagnosticTabletData.appId("settings"));
            return settings == null ? List.of() : List.of(settings);
        }
        Set<ResourceLocation> installed = new java.util.HashSet<>();
        for (int idx = 0; idx < rows.size(); idx++) {
            CompoundTag row = rows.getCompound(idx);
            ResourceLocation id = ResourceLocation.tryParse(row.getString("Id"));
            if (id != null && row.getBoolean("Installed")) installed.add(id);
        }
        // The server only offers contextual apps for the block a placed tablet is mounted on
        ListTag contextual = settingsData().getList("ContextualApps", Tag.TAG_STRING);
        for (int idx = 0; placed && idx < contextual.size(); idx++) {
            ResourceLocation id = ResourceLocation.tryParse(contextual.getString(idx));
            if (id != null) installed.add(id);
        }
        return TabletAppRegistry.apps().stream()
                .filter(app -> installed.contains(app.id()))
                .toList();
    }

    // Get the selected row
    private static CompoundTag selectedRow(ListTag rows) {
        for (int idx = 0; idx < rows.size(); idx++) {
            CompoundTag row = rows.getCompound(idx);
            if (row.getBoolean("Selected")) return row;
        }
        return null;
    }

    // Get the frequency index
    private static int frequencyIndex(ListTag items, String itemId) {
        for (int idx = 0; idx < items.size(); idx++) {
            if (itemId.equals(items.getCompound(idx).getString("Id"))) return idx;
        }
        return 0;
    }

    // Match launcher controls to the painted background
    private TabletLayout.Bounds launcherBounds(){
        return TabletLauncherLayout.bounds(left, top, PANEL_WIDTH, PANEL_HEIGHT);
    }

    // Resolve saved and legacy wallpaper values against the current resource packs
    private ResourceLocation launcherTexture(){
        return TabletLauncherResources.resolve(settingsData().getString("Wallpaper"),
                DiagnosticTabletSettingsApp.DEFAULT_LAUNCHER_TEXTURE);
    }


    // Fill the painted tray with this tablet's most frequently launched installed apps
    private List<TabletAppDefinition> quickLaunchApps(List<TabletAppDefinition> apps){
        return TabletAppUsage.mostUsed(apps, settingsData(), TabletLauncherLayout.QUICK_LAUNCH_SIZE);
    }

    // Check if surface projection is enabled
    private boolean surfaceProjection() {
        return placed && projected;
    }

    // Get the visible actions
    private List<String> visibleActions(TabletTabDefinition tab) {
        return tab.actions();
    }

    // Handle the reader action
    private boolean readerAction(String action) {
        TabletAppDefinition app = selectedApp();
        return app != null && com.rieno.gadgetsandgizmos.lib.tablet.TabletReaderApps.readerAction(app.id(), action)
                || READER_ACTIONS.contains(action) && (isBuiltInApp(app, "scm") || isBuiltInApp(app, "redstone_link"));
    }

    // Check if this uses reader mode
    private static boolean usesReaderMode(TabletAppDefinition app) {
        return app != null && com.rieno.gadgetsandgizmos.lib.tablet.TabletReaderApps.usesReaderMode(app.id())
                || isBuiltInApp(app, "rdp") || isBuiltInApp(app, "scm")
                || isBuiltInApp(app, "redstone_link") || isBuiltInApp(app, "nfc")
                || app != null && com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.readerEnabled(app.id());
    }

    // Get the reader action
    private static String readerActionFor(TabletAppDefinition app) {
        if(app != null && com.rieno.gadgetsandgizmos.lib.tablet.TabletReaderApps.usesReaderMode(app.id()))
            return com.rieno.gadgetsandgizmos.lib.tablet.TabletReaderApps.defaultAction(app.id());
        if(app != null && com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.DIGISABLE.id().equals(app.id())) return "store";
        if(app != null && com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.BLOCKMATES.id().equals(app.id())) return "pair";
        if(app != null && com.rieno.gadgetsandgizmos.content.tablet.PaidTabletApps.CCTV.id().equals(app.id())) return "pair";
        if (isBuiltInApp(app, "nfc")) return "nfc_scan";
        if (isBuiltInApp(app, "redstone_link")) return "bind_channel";
        return "";
    }

    // Begin the reader mode
    private void beginReaderMode(String action) {
        state = state.withMode(TabletInteractionMode.READER, action);
        if(!placed && minecraft != null && minecraft.player != null){
            ItemStack stack = minecraft.player.getItemInHand(hand);
            if(stack.getItem() instanceof DiagnosticTabletItem) DiagnosticTabletData.write(stack, state);
        }
        send("begin_reader", action);
        onClose();
    }

    // Handle keyboard action
    private boolean keyboardAction(String action) {
        TabletAppDefinition app = selectedApp();
        return app != null && activeTab(app).requiresKeyboard(action);
    }

    // Reconcile the source tablet
    private void reconcileSourceTablet() {
        if(smartContainer) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) return;
        DiagnosticTabletData.State physicalState;
        if (placed) {
            if (!(SimulatedHelper.findLoadedBlockEntityExact(minecraft.level,
                    tabletSubLevelId, tabletPos) instanceof DiagnosticTabletBlockEntity tablet)) {
                return;
            }
            physicalState = tablet.state();
        } else {
            ItemStack stack = minecraft.player.getItemInHand(hand);
            if (!(stack.getItem() instanceof DiagnosticTabletItem)) return;
            physicalState = DiagnosticTabletData.read(stack);
        }
        UUID physicalId = physicalState.tabletId();
        if (physicalId == null || physicalId.equals(sourceTabletId)) return;
        sourceTabletId = physicalId;
        state = physicalState;
        if (actionInput != null && !editingAction.isBlank()) stopEditing();
        observedSelectedDefinition = selectedApp();
        snapshotRefreshTicks = 0;
        reqActiveAppSnapshot();
    }

    // Get the rdp controls
    private static List<CompoundTag> rdpControls(CompoundTag data) {
        List<CompoundTag> interactiveControls = new ArrayList<>();
        List<CompoundTag> displayElements = new ArrayList<>();
        ListTag widgets = data.getList("Widgets", Tag.TAG_COMPOUND);
        for (int widgetIndex = 0; widgetIndex < widgets.size(); widgetIndex++) {
            CompoundTag widget = widgets.getCompound(widgetIndex);
            ListTag elements = widget.getList("Elements", Tag.TAG_COMPOUND);
            if (elements.isEmpty()) {
                CompoundTag empty = new CompoundTag();
                empty.putString("Text", widget.getString("Label"));
                empty.putString("Type", "display");
                displayElements.add(empty);
                continue;
            }
            for (int elementIndex = 0; elementIndex < elements.size(); elementIndex++) {
                CompoundTag elm = elements.getCompound(elementIndex).copy();
                String text = elm.getString("Text");
                elm.putString("Text", text.isBlank() ? widget.getString("Label") : text);
                String type = elm.getString("Type");
                boolean interactive = Set.of("button", "toggle", "slider", "text_input").contains(type)
                        && !elm.getString("InteractionId").isBlank();
                elm.putBoolean("Interactive", interactive);
                elm.putString("Action", "widget:" + widget.getString("Id") + ":"
                        + elm.getString("InteractionId"));
                (interactive ? interactiveControls : displayElements).add(elm);
            }
        }
        interactiveControls.addAll(displayElements);
        return List.copyOf(interactiveControls);
    }

    // Get the rdp control detail
    private static String rdpControlDetail(CompoundTag control) {
        return switch (control.getString("Type")) {
            case "toggle" -> control.getBoolean("CurrentBoolean") ? LocalizedText.get("createthrusters.thruster.enabled_on") : LocalizedText.get("createthrusters.thruster.enabled_off");
            case "slider" -> compactNumber(control.getDouble("CurrentNumber")) + "  ["
                    + compactNumber(control.getDouble("Min")) + " - "
                    + compactNumber(control.getDouble("Max")) + "]";
            case "text_input" -> control.getString("CurrentValue").isBlank()
                    ? LocalizedText.get("createthrusters.text.tap_to_enter_text") : control.getString("CurrentValue");
            case "progress" -> Math.round(control.getDouble("Value") * 100.0D) + "%";
            case "button" -> LocalizedText.get("createthrusters.text.tap_to_send");
            default -> control.getString("CurrentValue");
        };
    }

    // Get the dock services
    private static String dockServices(CompoundTag dock) {
        List<String> services = new ArrayList<>();
        if (dock.getBoolean("Refuel")) services.add(LocalizedText.get("createthrusters.shipping_schedule.refuel_if.fuel"));
        if (dock.getBoolean("Restock")) services.add(LocalizedText.get("createthrusters.smart_container_manifest.stock"));
        if (dock.getBoolean("Packages")) services.add(LocalizedText.get("createthrusters.text.packages"));
        return services.isEmpty() ? LocalizedText.get("createthrusters.text.no_advertised_services") : String.join(" / ", services);
    }

    // Format the eta
    private static String formatEta(long seconds) {
        if (seconds < 0L) return "ETA --:--";
        if (seconds == 0L) return LocalizedText.get("createthrusters.text.arrived");
        long hours = seconds / 3_600L;
        long minutes = seconds % 3_600L / 60L;
        long remainder = seconds % 60L;
        return hours > 0L ? "%d:%02d:%02d".formatted(hours, minutes, remainder)
                : "%02d:%02d".formatted(minutes, remainder);
    }

    // Get the compact number
    private static String compactNumber(double val) {
        return val == Math.rint(val) ? Long.toString(Math.round(val))
                : String.format(Locale.ROOT, "%.2f", val);
    }

    // Get the label
    private static String label(String id) {
        String[] words = id.split("_");
        StringBuilder res = new StringBuilder();
        for (String word : words) {
            if (!res.isEmpty()) res.append(' ');
            if (!word.isEmpty()) res.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return res.toString();
    }

    // Get the prompt
    private static String prompt(String action) {
        return switch (action) {
            case "rename_dock" -> LocalizedText.get("createthrusters.ship_dock.name");
            case "dock_capabilities" -> LocalizedText.get("createthrusters.text.advertised_capabilities");
            case "add_friend", "accept_friend", "remove_friend" -> LocalizedText.get("createthrusters.text.player_name_or_uuid");
            case "request_items" -> LocalizedText.get("createthrusters.text.requested_item_and_amount");
            case "route", "navigate" -> LocalizedText.get("createthrusters.text.destination_dock_or_waypoint");
            case "schedule" -> LocalizedText.get("createthrusters.text.schedule_name");
            case "remove_waypoint" -> LocalizedText.get("createthrusters.text.waypoint_name");
            case "remove_landing_zone" -> LocalizedText.get("createthrusters.text.landing_zone_name");
            case "enable_connector", "disable_connector", "reserve_connector", "release_connector" ->
                    LocalizedText.get("createthrusters.text.connector_name_or_coordinates");
            default -> label(action);
        };
    }

    // Get the placeholder
    private static String placeholder(String action) {
        return switch (action) {
            case "dock_capabilities" -> "refuel, restock, packages";
            case "request_items" -> "minecraft:iron_ingot 64";
            case "route", "navigate" -> LocalizedText.get("createthrusters.text.dock_or_waypoint_name");
            default -> prompt(action);
        };
    }

    // Check if the point is inside the bounds
    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    // Handle mouse scrolled
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if(frequencyItemPicker != null) return frequencyItemPicker.mouseScrolled(scrollY);
        TabletAppDefinition app = selectedApp();
        if(isBuiltInApp(app, "scm") && "permissions".equals(activeTab(app).id())
                && inside(mouseX, mouseY, contentLeft(), top + 95, 178, 150)){
            int maximum = Math.max(0, appData(app.id()).getCompound("ShipPermissions")
                    .getList("Players", Tag.TAG_COMPOUND).size() - 6);
            scmPermissionsScroll = Mth.clamp(scmPermissionsScroll - (int)Math.signum(scrollY), 0, maximum);
            return true;
        }
        TabletAppClientRenderer renderer = app == null ? null : TabletAppClientRegistry.renderer(app.id());
        if(renderer != null){
            TabletAppClientContext ctx = clientAppContext(app, null, (int)mouseX, (int)mouseY);
            boolean overApp = renderer.ownsAppSurface()
                    ? inside(mouseX, mouseY, ctx.surface().left(), ctx.surface().top(), ctx.surface().width(), ctx.surface().height())
                    : inside(mouseX, mouseY, ctx.left(), ctx.top(), ctx.width(), ctx.height());
            if(overApp && renderer.mouseScrolled(ctx, appClientSession.stateFor(app.id(), renderer),
                    mouseX, mouseY, scrollX, scrollY)) return true;
        }
        if (isBuiltInApp(app, "journey") && "search".equals(activeTab(app).id())
                && !journeyPicker.isBlank()) {
            int pickerX = "from".equals(journeyPicker) ? contentLeft() + 10 : contentLeft() + 200;
            if (inside(mouseX, mouseY, pickerX, top + 121, 180, 106)) {
                CompoundTag data = appData(app.id());
                String filter = actionInput == null
                        ? "" : actionInput.getValue().strip().toLowerCase(Locale.ROOT);
                List<String> choices = new ArrayList<>();
                appendJourneyChoices(choices, data.getList("Docks", Tag.TAG_COMPOUND), filter);
                appendJourneyChoices(choices, data.getList("TrainStations", Tag.TAG_COMPOUND), filter);
                int maximum = Math.max(0, choices.size() - 4);
                int dir = scrollY > 0.0D ? -1 : scrollY < 0.0D ? 1 : 0;
                journeyPickerScroll = Mth.clamp(journeyPickerScroll + dir, 0, maximum);
                return true;
            }
        }
        if (isBuiltInApp(app, "nfc") && renderer == null && "inspect".equals(activeTab(app).id())
                && inside(mouseX, mouseY, contentLeft(), top + 126, contentWidth(), 112)) {
            ListTag properties = appData(app.id()).getList("Properties", Tag.TAG_COMPOUND);
            int visible = appData(app.id()).getBoolean("Controllable") ? 5 : 6;
            int dir = scrollY > 0.0D ? -1 : scrollY < 0.0D ? 1 : 0;
            if (dir != 0) {
                nfcPropertyScroll = Mth.clamp(nfcPropertyScroll + dir,
                        0, Math.max(0, properties.size() - visible));
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // Handle key pressed
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if(frequencyItemPicker != null) return frequencyItemPicker.keyPressed(keyCode, scanCode, modifiers);
        TabletAppDefinition app = selectedApp();
        TabletAppClientRenderer renderer = app == null ? null : TabletAppClientRegistry.renderer(app.id());
        if(renderer != null && renderer.keyPressed(clientAppContext(app, null, 0, 0), appClientSession.stateFor(app.id(), renderer), keyCode, scanCode, modifiers)){
            appClientSession.saveDrafts();
            return true;
        }
        if ("redstone_editor".equals(editingAction) && (keyCode == 257 || keyCode == 335)) {
            saveRedstoneEditor();
            return true;
        }
        if (!editingAction.isBlank() && (keyCode == 257 || keyCode == 335)) {
            send(editingAction, editingValuePrefix + actionInput.getValue().trim());
            stopEditing();
            return true;
        }
        if (!editingAction.isBlank() && keyCode == 256) {
            stopEditing();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public boolean keyReleased(int key, int scan, int modifiers){
        var app = selectedApp(); var renderer = app == null ? null : TabletAppClientRegistry.renderer(app.id());
        if(renderer != null && renderer.keyReleased(clientAppContext(app, null, 0, 0), appClientSession.stateFor(app.id(), renderer), key, scan, modifiers)) return true;
        return super.keyReleased(key, scan, modifiers);
    }

    // Check if this is a pause screen
    @Override
    public boolean charTyped(char ch, int modifiers){
        if(frequencyItemPicker != null) return frequencyItemPicker.charTyped(ch, modifiers);
        TabletAppDefinition app = selectedApp();
        TabletAppClientRenderer renderer = app == null ? null : TabletAppClientRegistry.renderer(app.id());
        if(renderer != null && renderer.chatTyped(clientAppContext(app, null, 0, 0), appClientSession.stateFor(app.id(), renderer), ch, modifiers)){
            appClientSession.saveDrafts();
            return true;
        }
        return super.charTyped(ch, modifiers);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy){
        if(frequencyItemPicker != null) return frequencyItemPicker.mouseDragged(width, height, y, button);
        TabletAppDefinition app = selectedApp();
        TabletAppClientRenderer renderer = app == null ? null : TabletAppClientRegistry.renderer(app.id());
        if(renderer != null && renderer.mouseDragged(clientAppContext(app, null, (int) x, (int) y), appClientSession.stateFor(app.id(), renderer), x, y, button, dx, dy)) return true;
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button){
        if(frequencyItemPicker != null) return frequencyItemPicker.mouseReleased();
        TabletAppDefinition app = selectedApp();
        TabletAppClientRenderer renderer = app == null ? null : TabletAppClientRegistry.renderer(app.id());
        if(renderer != null && renderer.mouseReleased(clientAppContext(app, null, (int) x, (int) y), appClientSession.stateFor(app.id(), renderer), x, y, button)) return true;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public void removed(){
        if(frequencyItemPicker != null) frequencyItemPicker.close();
        appClientSession.saveDrafts();
        if(!appDialogOpen) appClientSession.clear();
        super.removed();
    }

    // Check if this is a pause screen
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // Handle the tablet overlay menu
    static final class TabletOverlayMenu extends AbstractContainerMenu {
        // Initialize the tablet overlay menu
        private TabletOverlayMenu() {
            super(null, -1);
            addSlot(new Slot(new SimpleContainer(1), 0, -10_000, -10_000) {
                // Check if this is active
                @Override
                public boolean isActive() {
                    return false;
                }

                // Check if this may pickup
                @Override
                public boolean mayPickup(Player player) {
                    return false;
                }

                // Check if this may place
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }

        // Move the stack quickly
        @Override
        public ItemStack quickMoveStack(Player player, int idx) {
            return ItemStack.EMPTY;
        }

        // Check if the still is valid
        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }
}

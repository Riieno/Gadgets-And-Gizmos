package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.content.advanced.*;
import com.rieno.gadgetsandgizmos.lib.client.ui.HudTextLayout;
import com.rieno.gadgetsandgizmos.lib.compat.numismatics.NumismaticsDataAdapter;
import com.rieno.gadgetsandgizmos.lib.graph.GraphValue;
import com.rieno.gadgetsandgizmos.lib.physics.RcsNozzlePower;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermissionManager;
import com.rieno.gadgetsandgizmos.lib.util.DeferredLookup;
import com.rieno.gadgetsandgizmos.lib.util.DeferredWorkScheduler;
import com.rieno.gadgetsandgizmos.lib.view.GraphViewControls;
import com.rieno.gadgetsandgizmos.lib.worker.*;
import com.mojang.blaze3d.font.GlyphInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

// Exercise the reported regressions through their production APIs
public final class AccIssueChecks{
    private static int checks;
    public static void main(String[] args) throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var loaded = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", List.class);
        loaded.setAccessible(true); loaded.invoke(net.neoforged.fml.ModList.get(), List.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        rcsStress(); textWrap(); overlayLayout(); cameraPorts(); cameraAim(); workerPlanning(); lookupRefresh(); climbArrival(); shops(); permissions();
        System.out.println("ACC issue regression checks passed: " + checks + " assertions");
    }

    private static void rcsStress(){
        near(RcsNozzlePower.stressImpact(256, 32, 256, 1, 1, 1, 1) * 256, 128, "Four full nozzles draw 128 SU");
        near(RcsNozzlePower.stressUnits(256, 1, 32, 256), 32, "One full nozzle draws 32 SU");
        near(RcsNozzlePower.stressUnits(128, .5, 32, 256), 8, "Half speed and half throttle draw 8 SU");
        near(RcsNozzlePower.stressUnits(-256, .25, 32, 256), 8, "Reverse rotation uses absolute RPM");
        near(RcsNozzlePower.stressImpact(128, 32, 256, 1, .5, .25, 0) * 128, 28, "Each nozzle contributes its own throttle");
        near(RcsNozzlePower.stressUnits(512, 1, 32, 256), 32, "Overspeed respects the configured maximum");
        near(RcsNozzlePower.stressUnits(0, 1, 32, 256), 0, "A stopped shaft draws zero SU");
        near(RcsNozzlePower.stressUnits(256, 1, 64, 256), 64, "The server option scales the per-nozzle maximum");
        near(RcsNozzlePower.stressImpact(0, 32, 256, 1), .125, "A stalled shaft retains demand so overload cannot oscillate");
        near(RcsNozzlePower.stressImpact(Double.NaN, 32, 256, 1), 0, "Invalid RPM cannot corrupt a stress network");
    }

    private static void textWrap(){
        var set = new FontSet(null, ResourceLocation.parse("issue_checks:font")){
            @Override public GlyphInfo getGlyphInfo(int point, boolean filter){ return (GlyphInfo.SpaceGlyphInfo)() -> 1; }
        };
        Font font = new Font(ignored -> set, false);
        var wrapped = HudTextLayout.create(font, "one two three", "regular", 5, 9, 1, true);
        check(wrapped.lines().size() == 3 && wrapped.height() == 27, "Wrapping grows the vertical text extent");
        var scaled = HudTextLayout.create(font, "one two three", "regular", 10, 9, 2, true);
        check(scaled.lines().size() == 3 && scaled.height() == 54, "Wrapping uses scaled glyph widths and line heights");
        var breaks = HudTextLayout.create(font, "one\ntwo", "bold", 100, 9, 1, true);
        check(breaks.lines().size() == 2 && breaks.lines().getFirst().getStyle().isBold(), "Newlines and font styles survive wrapping");
        check(HudTextLayout.create(font, "one two", "regular", 4, 9, 1, false).lines().size() == 1,
                "Existing text keeps single-line fitting until Wrap Text is enabled");
    }

    @SuppressWarnings("unchecked")
    private static void overlayLayout() throws Exception{
        Class<?> overlay = com.rieno.gadgetsandgizmos.neoforge.client.CTPhysicsGogglesClient.class;
        Class<?> boxType = Class.forName(overlay.getName() + "$OverlayBox");
        var boxConstructor = boxType.getDeclaredConstructor(); boxConstructor.setAccessible(true);
        Object box = boxConstructor.newInstance();
        for(var entry : Map.of("x", 300, "y", 200, "width", 320, "height", 120).entrySet())
            field(boxType, entry.getKey()).setInt(box, entry.getValue());
        field(boxType, "userPlaced").setBoolean(box, true);
        var boxes = (Map<String, Object>)field(overlay, "CUSTOM_HUD_BOXES").get(null);
        boxes.put("issue_check", box);
        Class<?> sizeType = Class.forName(overlay.getName() + "$Size");
        var sizeConstructor = sizeType.getDeclaredConstructor(int.class, int.class); sizeConstructor.setAccessible(true);
        Method place = method(overlay, "placeCustomHud", net.minecraft.client.gui.GuiGraphics.class,
                String.class, sizeType, List.class, int.class);
        Object measured = sizeConstructor.newInstance(100, 50);
        place.invoke(null, graphics(150, 80), "issue_check", measured, List.of(), 0);
        check(field(boxType, "x").getInt(box) == 300 && field(boxType, "width").getInt(box) == 320,
                "A smaller GUI does not overwrite authored HUD position or size");
        Object restored = place.invoke(null, graphics(900, 600), "issue_check", measured, List.of(), 0);
        check((int)method(restored.getClass(), "x").invoke(restored) == 300
                && (int)method(restored.getClass(), "width").invoke(restored) == 320,
                "Returning to a larger GUI restores the saved HUD layout");
        boxes.remove("issue_check");
    }

    private static Graphics graphics(int width, int height) throws Exception{
        Graphics graphics = allocate(Graphics.class);
        field(Graphics.class, "width").setInt(graphics, width);
        field(Graphics.class, "height").setInt(graphics, height);
        return graphics;
    }

    public static final class Graphics extends net.minecraft.client.gui.GuiGraphics{
        private final int width, height;
        Graphics(int width, int height){ super(null, (net.minecraft.client.renderer.MultiBufferSource.BufferSource)null); this.width = width; this.height = height; }
        @Override public int guiWidth(){ return width; }
        @Override public int guiHeight(){ return height; }
    }

    private static void cameraAim() throws Exception{
        CameraBlockEntity camera = allocate(CameraBlockEntity.class);
        var rig = new com.rieno.gadgetsandgizmos.lib.view.ViewRig(); rig.aim(52, -37);
        field(CameraBlockEntity.class, "rig").set(camera, rig);
        field(CameraBlockEntity.class, "mode").set(camera, com.rieno.gadgetsandgizmos.lib.view.ViewRig.Mode.LOCKED);
        field(CameraBlockEntity.class, "controlled").setBoolean(camera, true);
        camera.setViewControlled(false);
        check(camera.viewControlState().mode() == com.rieno.gadgetsandgizmos.lib.view.ViewRig.Mode.MANUAL
                && rig.pan() == 52 && rig.tilt() == -37, "Leaving a non-sentry camera keeps its last manual aim");
        field(CameraBlockEntity.class, "mode").set(camera, com.rieno.gadgetsandgizmos.lib.view.ViewRig.Mode.SENTRY);
        field(CameraBlockEntity.class, "overrideMode").set(camera, null);
        field(CameraBlockEntity.class, "controlled").setBoolean(camera, true);
        camera.setViewControlled(false);
        check(camera.viewControlState().mode() == com.rieno.gadgetsandgizmos.lib.view.ViewRig.Mode.SENTRY,
                "Leaving a sentry camera resumes sentry mode");
    }

    private static void cameraPorts(){
        CompoundTag saved = new CompoundTag();
        CompoundTag target = new CompoundTag(); target.putLong("BlockPos", BlockPos.ZERO.asLong()); target.putString("NodeId", "camera");
        saved.put("TargetData", target);
        var node = new AdvancedGraphDocument.Node("camera_control", "control_camera", "", 0, 0, saved);
        check(AdvancedGraphCatalog.inputs(node).keySet().containsAll(GraphViewControls.inputs().keySet()), "Control Camera exposes all supported settings");
        check(AdvancedGraphCatalog.outputs(node).get("target").equals("target"), "Control Camera publishes an inspectable target");
        check(node.data().getCompound("Defaults").getCompound("fov").getCompound("Payload").getDouble("Value") == 70,
                "Previously saved Control Camera nodes gain safe zoom defaults");
        var graph = new AdvancedGraphDocument(); graph.nodes().add(node);
        var runtime = new GraphRuntime(null);
        check(runtime.previewOutput(graph, node, "target").payload().equals(target), "The target is inspectable before execution");
        runtime.clear();
        check(!AdvancedGraphCatalog.get("camera").inputs().containsKey("fov"), "The separate Camera sensor keeps its existing schema");
    }

    private static WorkerResourceKey item(String id){ return new WorkerResourceKey(WorkerResourceType.ITEM, ResourceLocation.parse(id)); }
    private static WorkerRecipeDefinition recipe(String id, WorkerResourceKey output, WorkerResourceKey... inputs){
        return new WorkerRecipeDefinition(ResourceLocation.parse(id), ResourceLocation.parse("issue_checks:world"),
                WorkerRecipePlan.Operation.WORKER_CRAFTING, Arrays.stream(inputs)
                .map(input -> new WorkerRecipeDefinition.Ingredient(List.of(input), 1)).toList(), output, 1);
    }
    private static void workerPlanning(){
        var log = item("minecraft:oak_log"); var stripped = item("minecraft:stripped_oak_log");
        var axe = item("minecraft:iron_axe"); var alloy = item("create:andesite_alloy"); var casing = item("create:andesite_casing");
        var strip = recipe("issue_checks:strip", stripped, log, axe);
        var apply = recipe("issue_checks:apply", casing, stripped, alloy);
        WorkerRecipeSource source = new WorkerRecipeSource(){
            @Override public List<WorkerRecipeDefinition> producing(WorkerResourceKey output){
                return output.equals(casing) ? List.of(apply) : output.equals(stripped) ? List.of(strip) : List.of();
            }
            @Override public WorkerRecipeRelationships relationships(Collection<WorkerResourceKey> outputs){
                throw new AssertionError("A stocked two-stage recipe must not expand the complete recipe dependency graph");
            }
        };
        var result = WorkerRecipePlanner.planFromStock(casing, 2, Map.of(log, 2L, alloy, 2L, axe, 1L), source,
                null, recipe -> true, plan -> true, plan -> true, plan -> 0,
                (recipe, idx) -> recipe == strip && idx == 1 ? Long.MAX_VALUE : 0);
        check(result.chain().executable(), "A log, reusable axe and alloy produce an executable casing chain");
        var steps = result.chain().steps();
        check(steps.size() == 2 && steps.getFirst().plan().recipeId().equals(strip.recipeId())
                && steps.getLast().plan().recipeId().equals(apply.recipeId()), "World stripping runs before item application");
        check(steps.getLast().requestedAmount() == 2, "Multi-item craft requests preserve their output quantity");
    }

    private static void lookupRefresh() throws Exception{
        try(var scheduler = new DeferredWorkScheduler()){
            var lookup = new DeferredLookup<String, Integer>(8, 100);
            var entered = new CountDownLatch(1); var release = new CountDownLatch(1); var runs = new AtomicInteger();
            java.util.function.Supplier<Integer> task = () -> {
                runs.incrementAndGet(); entered.countDown();
                try{ if(!release.await(2, TimeUnit.SECONDS)) throw new AssertionError("Lookup did not resume"); }
                catch(InterruptedException err){ throw new RuntimeException(err); }
                return 17;
            };
            try{ lookup.getForRequest(scheduler, "worker", "initial-stock", task); throw new AssertionError("Expected Pending"); }
            catch(DeferredWorkScheduler.Pending expected){}
            check(entered.await(2, TimeUnit.SECONDS), "The worker recipe lookup starts");
            for(int idx = 0; idx < 20; idx++) lookup.invalidateCompleted();
            release.countDown();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            Integer ready = null;
            while(ready == null && System.nanoTime() < deadline){
                scheduler.tick();
                try{ ready = lookup.getForRequest(scheduler, "worker", "new-stock", task); }
                catch(DeferredWorkScheduler.Pending expected){ Thread.yield(); }
            }
            check(Objects.equals(ready, 17) && runs.get() == 1, "Endpoint refreshes preserve the original in-flight request without restarting it");
        }
    }

    @SuppressWarnings("unchecked")
    private static void climbArrival() throws Exception{
        var runtime = new ShipControlModuleRuntime(null);
        Class<?> command = Class.forName(ShipControlModuleRuntime.class.getName() + "$ActiveShipCommand");
        Method altitude = method(command, "altitude", String.class, String.class, double.class, double.class, double.class);
        Method register = method(ShipControlModuleRuntime.class, "registerCommand", command);
        Object climb = altitude.invoke(null, "climb", "ship_climb", 20D, 5D, 1D);
        register.invoke(runtime, climb);
        Class<?> telemetry = Class.forName(ShipControlModuleRuntime.class.getName() + "$Telemetry");
        var constructor = telemetry.getDeclaredConstructors()[0]; constructor.setAccessible(true);
        Object arrived = constructor.newInstance(true, new Vec3(0, 20, 0), new Vec3(0, 3, 0), Vec3.ZERO, Vec3.ZERO, Vec3.ZERO);
        method(ShipControlModuleRuntime.class, "updateCommandCompletion", telemetry).invoke(runtime, arrived);
        var active = (Map<String, Object>)field(ShipControlModuleRuntime.class, "activeCommands").get(runtime);
        check(runtime.isCommandComplete("climb", "ship_climb"), "Climb completes when it reaches its target altitude");
        check(active.size() == 3 && active.keySet().stream().noneMatch(key -> key.startsWith("climb")), "Arrival removes navigation and installs hover plus linear and yaw damping");
        register.invoke(runtime, climb);
        check(active.size() == 3, "Repeated equal pulses retain the idle hover without restarting navigation");
        register.invoke(runtime, altitude.invoke(null, "climb", "ship_climb", 30D, 5D, 1D));
        check(active.size() == 1 && !runtime.isCommandComplete("climb", "ship_climb"), "A new destination releases the arrival hold and resets success");
        ((Collection<?>)field(ShipControlModuleRuntime.class, "LIVE_RUNTIMES").get(null)).remove(runtime);
    }

    private static void shops() throws Exception{
        var shop = new Shop();
        var adapter = new NumismaticsDataAdapter();
        check(adapter.read(shop, "stock").asNumber() == 12345 && adapter.read(shop, "stock_units").asNumber() == 24,
                "Energy stock and complete sale units use the actual shop buffer");
        check(adapter.read(shop, "balance").asNumber() == 9000 && adapter.read(shop, "cash").asNumber() == 100,
                "Attached account balance and physical cash remain separate");
        shop.setLevel(allocate(ServerLevel.class));
        check(adapter.write(shop, "price", GraphValue.number(10000)) && adapter.read(shop, "price").asNumber() == 10000,
                "Programmatic total prices are decomposed into exact native coin amounts");
        check(!adapter.write(shop, "price", GraphValue.number(-1)) && !adapter.write(shop, "price", GraphValue.number(1.5)),
                "Negative and fractional prices are rejected");
        check(!adapter.write(shop, "price_sun", GraphValue.number(Integer.MAX_VALUE)), "Coin price changes cannot overflow total price");
        check(adapter.write(shop, "sale_amount", GraphValue.number(1250)) && adapter.read(shop, "sale_amount").asNumber() == 1250,
                "Energy sale quantities use the native filter without changing stock");
        check(adapter.read(shop, "stock").asNumber() == 12345, "Changing sale quantity does not create or consume energy");
        shop.transaction = new Object();
        check(!adapter.write(shop, "sale_amount", GraphValue.number(100)) && !adapter.write(shop, "price", GraphValue.number(1)),
                "An active paid transaction keeps its agreed price and quantity");
        check(adapter.ports(shop).stream().anyMatch(port -> port.id().equals("sale_amount") && port.access().canWrite()),
                "Sale quantity is exposed through Get/Set Data");
    }

    private static void permissions() throws Exception{
        UUID ship = UUID.randomUUID(), owner = UUID.randomUUID();
        var row = new CompoundTag(); row.putUUID("Ship", ship); row.putUUID("Owner", owner); row.putBoolean("Open", false);
        var permissions = new ListTag(); permissions.add(StringTag.valueOf(ShipPermission.NUMISMATICS_SHOP.id()));
        row.put("PublicPermissions", permissions); var rows = new ListTag(); rows.add(row);
        var saved = new CompoundTag(); saved.put("Claims", rows);
        Method load = method(ShipPermissionManager.class, "load", CompoundTag.class, HolderLookup.Provider.class);
        var manager = (ShipPermissionManager)load.invoke(null, saved, null);
        check(manager.allowsPublic(ship, ShipPermission.NUMISMATICS_SHOP) && !manager.isOpen(ship),
                "Public shops survive loading while the ship stays closed");
        check(!manager.allowsPublic(ship, ShipPermission.INTERACT) && !manager.allowsPublic(ship, ShipPermission.DESTROY),
                "Public shopping does not grant interaction or destruction");
        var reloaded = (ShipPermissionManager)load.invoke(null, manager.save(new CompoundTag(), null), null);
        check(reloaded.allowsPublic(ship, ShipPermission.NUMISMATICS_SHOP), "The shop filter round-trips through saved ship permissions");
    }

    public enum Coin{ SPUR(1), CROWN(512), SUN(4096); public final int value; Coin(int value){ this.value = value; } }
    public enum Kind{ ENERGY; public String getId(){ return name(); } }
    public static final class Energy{ private long amount; Energy(long amount){ this.amount = amount; } public long getAmount(){ return amount; } public Energy copy(){ return new Energy(amount); } public Energy setAmount(long amount){ this.amount = amount; return this; } }
    public static final class Buffer{ public long getAmount(){ return 12345; } public long getCapacity(){ return 1000000; } }
    public static final class State{
        private Energy filter = new Energy(500); private final Buffer buffer = new Buffer();
        public Kind getType(){ return Kind.ENERGY; } public Energy getFilter(){ return filter.copy(); }
        public long getFilterCapacity(){ return 1000000; }
        public boolean setFilter(Energy energy, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player){ filter = energy.copy(); return true; }
    }
    public static final class Bank{ public final UUID id = UUID.randomUUID(); public int getBalance(){ return 9000; } }
    public static final class Cash{ public int getValue(){ return 100; } }
    public static final class Shop extends BlockEntity{
        private final Map<Coin, Integer> prices = new EnumMap<>(Coin.class); private final State state = new State();
        private final Cash inventory = new Cash(); private Object transaction;
        Shop(){ super(BlockEntityType.CHEST, BlockPos.ZERO, Blocks.CHEST.defaultBlockState()); }
        public int getTotalPrice(){ return prices.entrySet().stream().mapToInt(entry -> entry.getKey().value * entry.getValue()).sum(); }
        public int getPrice(Coin coin){ return prices.getOrDefault(coin, 0); }
        public void setPrice(Coin coin, int amount){ prices.put(coin, amount); }
        public int getCoinCount(Coin coin){ return 1; }
        public Bank getAccount(){ return new Bank(); }
        public State getSalepointState(){ return state; }
        public Object getTransaction(){ return transaction; }
        @Override public void setChanged(){}
        public void notifyUpdate(){}
    }

    private static Method method(Class<?> type, String name, Class<?>... parameters) throws Exception{ var method = type.getDeclaredMethod(name, parameters); method.setAccessible(true); return method; }
    private static Field field(Class<?> type, String name) throws Exception{ var field = type.getDeclaredField(name); field.setAccessible(true); return field; }
    private static <T> T allocate(Class<T> type) throws Exception{
        Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); field.setAccessible(true);
        return type.cast(((sun.misc.Unsafe)field.get(null)).allocateInstance(type));
    }
    private static void near(double actual, double expected, String message){ check(Math.abs(actual - expected) < 1E-8, message); }
    private static void check(boolean passed, String message){ if(!passed) throw new AssertionError(message); checks++; }
}

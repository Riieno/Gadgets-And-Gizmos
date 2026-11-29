package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.content.AndesiteCableBlock;
import com.rieno.gadgetsandgizmos.content.BlackstonePipeBlock;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// Add Create's pipe connectors, rims, drains and junction casing to the Blackstone Pipe from its own model copies
public final class BlackstonePipeModel extends BakedModelWrapper<BakedModel>{
    private static final ResourceLocation PIPE = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "blackstone_pipe");
    private static final ModelProperty<Attachments> ATTACHMENTS = new ModelProperty<>();
    private static final ResourceLocation CASING = part("casing");

    // Create's attachment kinds and the model parts each one draws
    private enum Attachment{
        NONE(), CONNECTION("connection"), DETAILED_CONNECTION("rim_connector"),
        RIM("rim_connector", "rim"), DRAIN("rim_connector", "drain");

        private final String[] parts;
        Attachment(String... parts){ this.parts = parts; }
    }

    private record Attachments(Attachment[] sides, boolean casing){}

    private BlackstonePipeModel(BakedModel model){ super(model); }

    private static ResourceLocation part(String path){
        return ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "block/blackstone_pipe/" + path);
    }

    private static ResourceLocation part(String part, Direction dir){ return part(part + "/" + dir.getSerializedName()); }

    public static void registerParts(ModelEvent.RegisterAdditional evt){
        evt.register(new ModelResourceLocation(CASING, "standalone"));
        for(String part : new String[]{"connection", "rim_connector", "rim", "drain"}){
            for(Direction dir : Direction.values()) evt.register(new ModelResourceLocation(part(part, dir), "standalone"));
        }
    }

    public static void wrapModels(ModelEvent.ModifyBakingResult evt){
        evt.getModels().replaceAll((location, model) -> location.id().equals(PIPE)
                && !ModelResourceLocation.INVENTORY_VARIANT.equals(location.getVariant())
                && !(model instanceof BlackstonePipeModel) ? new BlackstonePipeModel(model) : model);
    }

    // A part that failed to load is skipped rather than drawn as the missing-model cube
    private static @Nullable BakedModel model(ResourceLocation id){
        var models = Minecraft.getInstance().getModelManager();
        var model = models.getModel(new ModelResourceLocation(id, "standalone"));
        return model == models.getMissingModel() ? null : model;
    }

    @Override
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state,
                                           @NotNull ModelData data){
        if(!(state.getBlock() instanceof BlackstonePipeBlock)) return data;
        Attachment[] sides = new Attachment[6];
        for(Direction dir : Direction.values()) sides[dir.get3DDataValue()] = attachment(level, pos, state, dir);
        return data.derive().with(ATTACHMENTS, new Attachments(sides, casing(state))).build();
    }

    // Mirror Create's rules for what each open side of a pipe draws
    private static Attachment attachment(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction dir){
        if(!state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(dir))) return Attachment.NONE;
        BlockPos next = pos.relative(dir);
        BlockState other = level.getBlockState(next);
        if(other.getBlock() instanceof PumpBlock && other.hasProperty(BlockStateProperties.FACING)
                && other.getValue(BlockStateProperties.FACING) == dir.getOpposite()) return Attachment.NONE;
        boolean pipe = other.getBlock() instanceof BlackstonePipeBlock && AndesiteCableBlock.isConnected(other, dir.getOpposite())
                || FluidPipeBlock.isPipe(other);
        if(pipe) return BlackstonePipeBlock.straightAxis(state) == dir.getAxis() ? Attachment.CONNECTION : Attachment.DETAILED_CONNECTION;
        if(BlockEntityBehaviour.get(level, next, FluidTransportBehaviour.TYPE) != null) return Attachment.DETAILED_CONNECTION;
        return FluidPropagator.hasFluidCapability(level, next, dir.getOpposite()) ? Attachment.DRAIN : Attachment.RIM;
    }

    // Junctions with more than two side branches on any axis get Create's casing
    private static boolean casing(BlockState state){
        for(Direction.Axis axis : Direction.Axis.values()){
            int connections = 0;
            for(Direction dir : Direction.values()){
                if(dir.getAxis() != axis && state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(dir))) connections++;
            }
            if(connections > 2) return true;
        }
        return false;
    }

    private static List<BakedModel> parts(@Nullable Attachments attachments){
        List<BakedModel> res = new ArrayList<>();
        if(attachments == null) return res;
        for(Direction dir : Direction.values()){
            for(String part : attachments.sides()[dir.get3DDataValue()].parts) add(res, model(part(part, dir)));
        }
        if(attachments.casing()) add(res, model(CASING));
        return res;
    }

    private static void add(List<BakedModel> parts, @Nullable BakedModel part){
        if(part != null) parts.add(part);
    }

    @Override
    public @NotNull ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource rand, @NotNull ModelData data){
        List<ChunkRenderTypeSet> sets = new ArrayList<>();
        sets.add(super.getRenderTypes(state, rand, data));
        for(var part : parts(data.get(ATTACHMENTS))) sets.add(part.getRenderTypes(state, rand, ModelData.EMPTY));
        return ChunkRenderTypeSet.union(sets);
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand,
                                             @NotNull ModelData data, @Nullable RenderType renderType){
        var quads = super.getQuads(state, side, rand, data, renderType);
        var parts = parts(data.get(ATTACHMENTS));
        if(parts.isEmpty()) return quads;
        List<BakedQuad> res = new ArrayList<>(quads);
        for(var part : parts){
            if(renderType != null && state != null && !part.getRenderTypes(state, rand, ModelData.EMPTY).contains(renderType)) continue;
            res.addAll(part.getQuads(state, side, rand, ModelData.EMPTY, renderType));
        }
        return res;
    }
}

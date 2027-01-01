package io.github.xiao232ming.oritechaddonsone.client.page;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

import io.github.xiao232ming.oritechaddonsone.OritechAddonsOne;

/**
 * The render type the blocks around the machine are drawn with on 传输插件's 3D page
 * ({@link MachinePreviewPipRenderer}): vanilla's translucent block sheet with one change - it does not write
 * to the depth buffer.
 * <p>
 * <b>Why that change.</b> The page's markings - the blue and orange washes of the configured faces and the
 * white hover fill - are quads lifted a little off the machine's faces and drawn after the model, depth tested
 * ({@code RenderTypes#debugQuads()}). A block around the machine sits right outside such a face, so its
 * geometry is nearer to the viewer than the marking; with the stock sheet it writes that depth, and the
 * marking fails its test wherever a surrounding block is in front of it. Without the depth write the block is
 * still tested against the machine - hidden behind it as it should be - but it can never hide anything drawn
 * after it, so the markings stay on top of it.
 * <p>
 * Everything else is the stock sheet ({@code RenderTypes#entityTranslucentCullItemTarget}): the entity shader
 * with its 0.1 alpha cutout, the block atlas, lightmap and overlay, back face culling and ordinary translucent
 * blending, so the blocks look exactly as they did. Vanilla has no such type - its translucent types either
 * write depth or stop culling back faces - which is why this one exists.
 * <p>
 * A pipeline cannot be built at runtime: it has to be handed to the mod event bus's
 * {@link RegisterRenderPipelinesEvent}, which is what the subscriber here does. The render type itself is an
 * ordinary object, so it is a constant built on that pipeline.
 */
@EventBusSubscriber(modid = OritechAddonsOne.MODID, value = Dist.CLIENT)
final class GhostBlockRenderType {

    /** The stock {@code entity_translucent_cull} pipeline, with the depth write taken out of its depth state. */
    private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(OritechAddonsOne.MODID, "pipeline/ghost_block"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withSampler("Sampler1")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
            .build();

    /** The type the renderer submits the blocks with: the pipeline above, drawing the block atlas. */
    static final RenderType GHOST_BLOCK = RenderType.create("oritechaddonsone_ghost_block",
            RenderSetup.builder(PIPELINE)
                    .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS)
                    .setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET)
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .createRenderSetup());

    private GhostBlockRenderType() {
    }

    /** Registers the pipeline while the mod's pipelines are collected, i.e. before anything is drawn. */
    @SubscribeEvent
    static void registerPipeline(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(PIPELINE);
    }
}

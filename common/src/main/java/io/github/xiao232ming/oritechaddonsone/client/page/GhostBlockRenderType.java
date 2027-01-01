package io.github.xiao232ming.oritechaddonsone.client.page;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;

/**
 * The render type the blocks around the machine are drawn with on 传输插件's 3D page
 * ({@link FacePreviewWidget}): vanilla's translucent block sheet with one change - it does not write to the
 * depth buffer.
 * <p>
 * <b>Why that change.</b> The page's markings - the blue and orange washes of the configured faces and the
 * white hover fill - are quads lifted a little off the machine's faces and drawn after the model, depth tested
 * ({@code RenderType#debugQuads()}). A block around the machine sits right outside such a face, so its
 * geometry is nearer to the viewer than the marking; with the stock sheet it writes that depth, and the
 * marking fails its test wherever a surrounding block is in front of it. Without the depth write the block is
 * still tested against the machine - hidden behind it as it should be - but it can never hide anything drawn
 * after it, so the markings stay on top of it.
 * <p>
 * Everything else is the stock {@code entity_translucent_cull} type ({@code Sheets#translucentCullBlockSheet()}):
 * its shader, the block atlas, lightmap and overlay, back face culling, ordinary translucent blending and the
 * sort on upload, so the blocks look exactly as they did. The depth test and the culling are spelled out
 * although they are the defaults, because together with the colour-only write mask they are the whole point of
 * the type. Vanilla has no such type - its translucent types either write depth or stop culling back faces -
 * which is why this one exists.
 * <p>
 * The members this is built from are protected in vanilla; the mod's access transformer and Fabric's access
 * widener open exactly the ones a composite render type needs, the same entries Oritech's own transformer
 * carries (see {@code META-INF/accesstransformer.cfg}).
 */
final class GhostBlockRenderType {

    /** The stock {@code entity_translucent_cull} type, with its depth write taken out. */
    static final RenderType GHOST_BLOCK = RenderType.create("oritechaddonsone_ghost_block",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_BLOCKS, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(true));

    private GhostBlockRenderType() {
    }
}

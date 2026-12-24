package io.github.mackle449.trimsgalore.client.mixin;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Why: {@code RenderType.create} is package-private and no vanilla or Fabric API builds a translucent render type
 * with armor's {@code VIEW_OFFSET_Z_LAYERING}; the worn twinkling overlay needs one to pass the depth test against
 * the trim it covers (see {@code TrimOverlays}). Voided's render types (its own pipeline plus a color-strip sampler and
 * a custom layering, see {@code VoidedPipeline}) need it for the same reason. An invoker only, no behavior change.
 */
@Mixin(RenderType.class)
public interface RenderTypeAccessor {
	@Invoker("create")
	static RenderType trimsgalore$create(String name, RenderSetup setup) {
		throw new AssertionError("mixin invoker");
	}
}

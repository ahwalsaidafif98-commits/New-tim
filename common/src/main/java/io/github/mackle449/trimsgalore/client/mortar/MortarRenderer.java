package io.github.mackle449.trimsgalore.client.mortar;

import io.github.mackle449.trimsgalore.platform.ClientServices;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.mortar.MortarBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the mortar's pestle (an extra block model, so it can turn) and the bowl's items: upright (vanilla extruded
 * thickness, FIXED), quarter size, standing on the floor as spokes. Grind progress sinks them into the floor in whole
 * pixels; their baked quads are cropped at the floor ({@link FloorCrop}) so nothing is drawn below the base. A
 * model with no quads (special-rendered) is drawn unsunk instead. Pestle and
 * items share one spin about the bowl's center ({@link MortarSpin}, kept per block entity, client only).
 */
public class MortarRenderer implements BlockEntityRenderer<MortarBlockEntity, MortarRenderer.State> {
	private static boolean warnedNoPestle;
	private static final Identifier PESTLE_ID = TrimsGalore.id("block/mortar_pestle");
	private static final Supplier<BlockStateModel> PESTLE = ClientServices.RENDER.registerExtraBlockModel(PESTLE_ID, "mortar pestle");
	private static final float PX = 1.0F / 16.0F;
	private static final float FLOOR = PX;
	private static final float OUT = 2 * PX;
	private static final float SIZE = 0.25F;

	private static final Map<MortarBlockEntity, MortarSpin> SPINS = new WeakHashMap<>();

	private final ItemModelResolver itemModelResolver;

	public MortarRenderer(BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
	}

	/** Loads this class so the pestle model registers during client init; nothing may load it earlier. */
	public static void init() {
	}

	public static class State extends BlockEntityRenderState {
		public List<ItemStackRenderState> items = List.of();
		public List<BlockStateModelPart> pestle = List.of();
		/** Whole pixels each item has sunk into the floor (0..3; 0 for a model that can't be cropped). */
		public List<Integer> sunk = List.of();
		public float spinDegrees;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(MortarBlockEntity mortar, State state, float partialTick, Vec3 camera,
			ModelFeatureRenderer.CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(mortar, state, partialTick, camera, breakProgress);
		int seed = (int) mortar.getBlockPos().asLong();
		List<ItemStackRenderState> items = new ArrayList<>();
		List<Integer> sunk = new ArrayList<>();
		int steps = mortar.steps();
		int sink = FloorCrop.sink(mortar.progress(), steps);
		List<ItemStack> contents = mortar.contents();
		for (int i = 0; i < contents.size(); i++) {
			ItemStackRenderState item = new ItemStackRenderState();
			itemModelResolver.updateForTopItem(item, contents.get(i), ItemDisplayContext.FIXED, mortar.getLevel(), null, seed + i);
			items.add(item);
			sunk.add(!item.isEmpty() && FloorCrop.crop(item, sink) ? sink : 0);
		}
		state.items = items;
		state.sunk = sunk;

		BlockStateModel model = PESTLE.get();
		List<BlockStateModelPart> parts = new ArrayList<>();
		if (model != null) {
			model.collectParts(RandomSource.create(42L), parts);
		}
		if (parts.isEmpty() && !warnedNoPestle) {
			warnedNoPestle = true;
			TrimsGalore.LOGGER.warn("Mortar pestle model {} did not resolve; drawing no pestle", PESTLE_ID);
		}
		state.pestle = parts;

		MortarSpin spin = SPINS.computeIfAbsent(mortar, m -> new MortarSpin());
		spin.observe(mortar.progress(), steps, contents.size());
		double ticks = (mortar.getLevel() == null ? 0 : mortar.getLevel().getGameTime()) + partialTick;
		state.spinDegrees = (float) Math.toDegrees(spin.angleAt(ticks / 20.0));
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0.5F, 0.0F, 0.5F);
		pose.rotateDegrees(Axis.YP, state.spinDegrees);
		if (!state.pestle.isEmpty()) {
			pose.pushPose();
			pose.translate(-0.5F, 0.0F, -0.5F);
			collector.submitBlockModel(pose, RenderTypes.cutoutMovingBlock(), state.pestle, new int[0], state.lightCoords,
				OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
		int n = state.items.size();
		for (int i = 0; i < n; i++) {
			ItemStackRenderState item = state.items.get(i);
			if (item.isEmpty()) {
				continue;
			}
			pose.pushPose();
			pose.translate(0.0F, FLOOR + SIZE / 2.0F - state.sunk.get(i) * PX, 0.0F);
			pose.rotateDegrees(Axis.YP, i * 360.0F / n + 20.0F);
			if (n > 1) {
				pose.translate(OUT, 0.0F, 0.0F);
			}
			pose.scale(SIZE, SIZE, SIZE);
			item.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
		pose.popPose();
	}
}

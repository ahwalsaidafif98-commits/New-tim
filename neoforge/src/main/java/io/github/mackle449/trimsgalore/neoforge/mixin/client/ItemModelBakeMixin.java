package io.github.mackle449.trimsgalore.neoforge.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.mackle449.trimsgalore.client.model.ItemModelWrapping;
import net.minecraft.client.renderer.item.ItemModel;
import net.neoforged.neoforge.client.model.item.TrimmedArmorModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Why a mixin: NeoForge 26.3 has no API to the unbaked item model tree ({@code ModelBakery.clientInfos} is private and
 * {@code ModelEvent.ModifyBakingResult} has only baked models). Same injection point as Fabric API's own
 * {@code modifyItemModelAfterBake} ({@code ModelBakeryMixin}): each client item's {@code bake} in {@code bakeModels}.
 */
@Mixin(ModelBakery.class)
abstract class ItemModelBakeMixin {
	@WrapOperation(method = "lambda$bakeModels$1", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/item/ItemModel$Unbaked;bake(Lnet/minecraft/client/renderer/item/ItemModel$BakingContext;Lorg/joml/Matrix4fc;)Lnet/minecraft/client/renderer/item/ItemModel;"))
	private ItemModel trimsgalore$wrapItemModel(ItemModel.Unbaked unbaked, ItemModel.BakingContext context, Matrix4fc transformation,
			Operation<ItemModel> original, @Local(argsOnly = true) Identifier itemId) {
		// NeoForge swaps vanilla's trim select for its own TrimmedArmorModel (base model + trim layers): our base is its base model.
		boolean neoForgeTrim = unbaked instanceof TrimmedArmorModel.Unbaked;
		ItemModel.Unbaked base = neoForgeTrim ? ((TrimmedArmorModel.Unbaked) unbaked).baseModel() : unbaked;
		return ItemModelWrapping.wrap(itemId, original.call(unbaked, context, transformation), base, transformation, context, neoForgeTrim);
	}
}

package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.core.ChamberManager;
import com.zestiex.orbitalstasis.data.ChamberData;
import com.zestiex.orbitalstasis.util.RodTagHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.InstrumentItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/**
 * Intercepts goat horn right-clicks on the server to trigger wireless stasis recalls while letting
 * vanilla {@link InstrumentItem#use} play the horn's default instrument sound and cooldown.
 */
@Mixin(InstrumentItem.class)
public abstract class InstrumentItemMixin {
	/**
	 * Before vanilla plays the horn sound, checks whether the goat horn holds an active
	 * {@code chamberId}. Valid chambers trigger recall and consume the tag; vanilla {@code use()}
	 * always continues so the default horn sound, animation, and cooldown play normally.
	 */
	@Inject(method = "use", at = @At("HEAD"))
	private void orbitalStasis$onUseHead(
			Level level,
			Player player,
			InteractionHand hand,
			CallbackInfoReturnable<InteractionResult> cir
	) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}

		ItemStack stack = player.getItemInHand(hand);
		if (!stack.is(Items.GOAT_HORN)) {
			return;
		}

		UUID chamberId = RodTagHelper.getChamberId(stack);
		if (chamberId == null) {
			return;
		}

		RodTagHelper.clearChamberId(stack);
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.containerMenu.broadcastChanges();
		}
		ChamberData chamber = ChamberManager.consumeChamber(serverLevel.getServer(), chamberId);
		if (chamber != null) {
			ChamberManager.triggerRecall(serverLevel.getServer(), chamber);
		}
	}
}

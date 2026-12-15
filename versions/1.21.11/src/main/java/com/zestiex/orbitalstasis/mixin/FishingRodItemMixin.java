package com.zestiex.orbitalstasis.mixin;

import com.zestiex.orbitalstasis.bridge.FishingHookHandTracker;
import com.zestiex.orbitalstasis.core.ChamberManager;
import com.zestiex.orbitalstasis.data.ChamberData;
import com.zestiex.orbitalstasis.util.RodTagHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/**
 * Intercepts fishing rod right-clicks on the server to trigger wireless stasis recalls for bound
 * rods and record the casting hand for newly spawned bobbers.
 */
@Mixin(FishingRodItem.class)
public abstract class FishingRodItemMixin {
	/**
	 * Before vanilla casts a bobber, checks whether the rod holds an active {@code chamberId}.
	 * Valid chambers trigger recall and return {@link InteractionResult#SUCCESS}; stale/invalid tags
	 * are stripped so vanilla casting proceeds cleanly.
	 */
	@Inject(method = "use", at = @At("HEAD"), cancellable = true)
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
		UUID chamberId = RodTagHelper.getChamberId(stack);
		if (chamberId == null) {
			return;
		}

		RodTagHelper.clearChamberId(stack);
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.containerMenu.broadcastChanges();
		}
		ChamberData chamber = ChamberManager.consumeChamber(serverLevel.getServer(), chamberId);
		if (chamber == null) {
			return;
		}

		FishingHook activeHook = player.fishing;
		if (activeHook != null) {
			InteractionHand hookHand = ((FishingHookHandTracker) activeHook).orbitalStasis$getCastHand();
			if (hookHand == hand || ChamberManager.isHookOnPlate(activeHook, chamber)) {
				activeHook.discard();
				if (player.fishing == activeHook) {
					player.fishing = null;
				}
			}
		}

		level.playSound(
				null,
				player.getX(),
				player.getY(),
				player.getZ(),
				SoundEvents.FISHING_BOBBER_RETRIEVE,
				SoundSource.NEUTRAL,
				1.0F,
				0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F)
		);
		stack.causeUseVibration(player, GameEvent.ITEM_INTERACT_FINISH);
		ChamberManager.triggerRecall(serverLevel.getServer(), chamber);
		cir.setReturnValue(InteractionResult.SUCCESS);
	}

	/**
	 * Records which hand cast the active {@code FishingHook} so dual-wielding two fishing rods
	 * always tags the exact rod that cast the bobber.
	 */
	@Inject(method = "use", at = @At("RETURN"))
	private void orbitalStasis$onUseReturn(
			Level level,
			Player player,
			InteractionHand hand,
			CallbackInfoReturnable<InteractionResult> cir
	) {
		if (level instanceof ServerLevel && player.fishing != null) {
			FishingHookHandTracker tracker = (FishingHookHandTracker) player.fishing;
			if (tracker.orbitalStasis$getCastHand() == null) {
				tracker.orbitalStasis$setCastHand(hand);
			}
		}
	}
}

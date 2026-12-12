package com.zestiex.orbitalstasis.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Objects;

/**
 * Uniquely identifies a pressure plate block position within a specific dimension.
 */
public record PlateKey(ResourceKey<Level> dimension, BlockPos pos) {
	public static final Codec<PlateKey> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(PlateKey::dimension),
			BlockPos.CODEC.fieldOf("pos").forGetter(PlateKey::pos)
	).apply(instance, PlateKey::new));

	public PlateKey {
		Objects.requireNonNull(dimension, "dimension");
		Objects.requireNonNull(pos, "pos");
		pos = pos.immutable();
	}
}

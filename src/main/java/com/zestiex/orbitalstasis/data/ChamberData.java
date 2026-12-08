package com.zestiex.orbitalstasis.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Objects;
import java.util.UUID;

/**
 * Persistent metadata for a single fishing-rod stasis chamber binding.
 */
public record ChamberData(ResourceKey<Level> dimension, BlockPos platePos, UUID ownerUuid) {
	public static final Codec<ChamberData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(ChamberData::dimension),
			BlockPos.CODEC.fieldOf("plate_pos").forGetter(ChamberData::platePos),
			UUIDUtil.STRING_CODEC.fieldOf("owner_uuid").forGetter(ChamberData::ownerUuid)
	).apply(instance, ChamberData::new));

	public ChamberData {
		Objects.requireNonNull(dimension, "dimension");
		Objects.requireNonNull(platePos, "platePos");
		Objects.requireNonNull(ownerUuid, "ownerUuid");
		platePos = platePos.immutable();
	}

	public PlateKey plateKey() {
		return new PlateKey(this.dimension, this.platePos);
	}
}

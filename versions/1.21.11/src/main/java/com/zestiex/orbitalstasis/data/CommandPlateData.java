package com.zestiex.orbitalstasis.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Objects;

/**
 * Immutable metadata for a special pressure plate configured to execute a server command when
 * triggered via a bound fishing rod or goat horn.
 */
public record CommandPlateData(
		String name,
		ResourceKey<Level> dimension,
		BlockPos platePos,
		String command
) {
	public static final Codec<CommandPlateData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("name").forGetter(CommandPlateData::name),
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(CommandPlateData::dimension),
			BlockPos.CODEC.fieldOf("plate_pos").forGetter(CommandPlateData::platePos),
			Codec.STRING.fieldOf("command").forGetter(CommandPlateData::command)
	).apply(instance, CommandPlateData::new));

	public CommandPlateData {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(dimension, "dimension");
		Objects.requireNonNull(platePos, "platePos");
		Objects.requireNonNull(command, "command");
		platePos = platePos.immutable();
	}

	public PlateKey plateKey() {
		return new PlateKey(this.dimension, this.platePos);
	}
}

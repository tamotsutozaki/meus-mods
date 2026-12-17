package dev.meusmods.golem;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/**
 * O que o golem está levando além do item na mão: de qual baú de cobre saiu, pra onde vai, as pilhas extras e
 * quantas pilhas ainda esperavam no baú de cobre quando ele saiu (é isso que deixa ele com pressa).
 */
public record Carga(BlockPos origem, Optional<BlockPos> destino, List<ItemStack> extras, int pendentes) {
	public static final Codec<Carga> CODEC = RecordCodecBuilder.create(i -> i.group(
		BlockPos.CODEC.fieldOf("origem").forGetter(Carga::origem),
		BlockPos.CODEC.optionalFieldOf("destino").forGetter(Carga::destino),
		ItemStack.CODEC.listOf().optionalFieldOf("extras", List.of()).forGetter(Carga::extras),
		Codec.INT.optionalFieldOf("pendentes", 0).forGetter(Carga::pendentes)
	).apply(i, Carga::new));

	public Carga comDestino(BlockPos novo) {
		return new Carga(this.origem, Optional.ofNullable(novo), this.extras, this.pendentes);
	}

	public Carga comExtras(List<ItemStack> novos) {
		return new Carga(this.origem, this.destino, List.copyOf(novos), this.pendentes);
	}
}

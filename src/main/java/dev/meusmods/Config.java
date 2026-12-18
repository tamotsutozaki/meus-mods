package dev.meusmods;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/**
 * config/meusmods.json: uma seção por funcionalidade, cada uma com "enabled". Vale o arquivo de quem hospeda o
 * mundo. Lido quando o jogo abre e com /meu reload. Valor faltando ou errado volta ao padrão.
 */
public final class Config {
	/** Copper Golem organizador. Raios contados a partir do baú de cobre, em blocos pra cada lado.
	 * raioParado: até onde ele passeia sem trabalho, a partir do baú de cobre mais perto dele (0 = passeio do jogo). */
	public record Golem(boolean ligado, int raioHorizontal, int raioVertical, int pilhasPorViagem, boolean agruparParecidos,
		boolean acelerar, int raioParado) {
		static final Golem PADRAO = new Golem(true, 15, 5, 4, true, true, 5);
		static final Codec<Golem> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.optionalFieldOf("enabled", PADRAO.ligado).forGetter(Golem::ligado),
			Codec.intRange(1, 48).optionalFieldOf("horizontal_radius", PADRAO.raioHorizontal).forGetter(Golem::raioHorizontal),
			Codec.intRange(0, 32).optionalFieldOf("vertical_radius", PADRAO.raioVertical).forGetter(Golem::raioVertical),
			Codec.intRange(1, 27).optionalFieldOf("stacks_per_trip", PADRAO.pilhasPorViagem).forGetter(Golem::pilhasPorViagem),
			Codec.BOOL.optionalFieldOf("group_similar_items", PADRAO.agruparParecidos).forGetter(Golem::agruparParecidos),
			Codec.BOOL.optionalFieldOf("hurry_when_busy", PADRAO.acelerar).forGetter(Golem::acelerar),
			Codec.intRange(0, 32).optionalFieldOf("idle_radius", PADRAO.raioParado).forGetter(Golem::raioParado)
		).apply(i, Golem::new));
	}

	/** XP plano: todo nível custa os mesmos pontos (no jogo, cada nível pede mais que o anterior). */
	public record Xp(boolean ligado, int pontosPorNivel) {
		static final Xp PADRAO = new Xp(true, 7);
		static final Codec<Xp> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.optionalFieldOf("enabled", PADRAO.ligado).forGetter(Xp::ligado),
			Codec.intRange(1, 10000).optionalFieldOf("points_per_level", PADRAO.pontosPorNivel).forGetter(Xp::pontosPorNivel)
		).apply(i, Xp::new));
	}

	public record Valores(Golem golem, Xp xp) {
		static final Codec<Valores> CODEC = RecordCodecBuilder.create(i -> i.group(
			Golem.CODEC.optionalFieldOf("copper_golem", Golem.PADRAO).forGetter(Valores::golem),
			Xp.CODEC.optionalFieldOf("flat_experience", Xp.PADRAO).forGetter(Valores::xp)
		).apply(i, Valores::new));
	}

	private static final String PADRAO = """
		{
			"_help": "Meu's Mods. Each feature can be turned off with \\"enabled\\": false. Change this file and run /meu reload.",
			"copper_golem": {
				"_help": "Copper Golems take items straight to the chest where they belong. Radii are counted from the copper chest, in blocks to each side.",
				"enabled": true,
				"horizontal_radius": 15,
				"vertical_radius": 5,
				"stacks_per_trip": 4,
				"group_similar_items": true,
				"hurry_when_busy": true,
				"idle_radius": 5
			},
			"flat_experience": {
				"_help": "Every level costs the same amount of experience points. In vanilla, level 0 to 1 costs 7 points and each level costs more than the last.",
				"enabled": true,
				"points_per_level": 7
			}
		}
		""";

	private static volatile Valores atual = ler(PADRAO);

	private Config() {}

	public static Valores atual() {
		return atual;
	}

	public static Path arquivo() {
		return FabricLoader.getInstance().getConfigDir().resolve(MeusMods.MOD_ID + ".json");
	}

	/** Relê o arquivo (cria com o padrão se não existir). Devolve o erro, ou null se deu certo. */
	public static @Nullable String carregar() {
		Path arquivo = arquivo();
		try {
			if (!Files.exists(arquivo)) {
				Files.createDirectories(arquivo.getParent());
				Files.writeString(arquivo, PADRAO, StandardCharsets.UTF_8);
			}
			atual = ler(Files.readString(arquivo, StandardCharsets.UTF_8));
			return null;
		} catch (IOException | RuntimeException e) {
			atual = ler(PADRAO);
			return String.valueOf(e.getMessage());
		}
	}

	private static Valores ler(String json) {
		return Valores.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
	}
}

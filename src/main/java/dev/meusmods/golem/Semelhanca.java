package dev.meusmods.golem;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * O que faz dois itens "irem juntos" quando não são o mesmo item:
 * <ol>
 *   <li>uma tag de categoria em comum (troncos, cabeças, lã, minérios, as tags c: dos mods...), preferindo a mais
 *       específica: "troncos de carvalho" ganha de "troncos";</li>
 *   <li>o mesmo tipo no nome, que é a última palavra do id (zombie_<b>head</b> com creeper_<b>head</b>);</li>
 *   <li>uma palavra de material em comum no nome (<b>oak</b>_door com <b>oak</b>_planks).</li>
 * </ol>
 * Tags de comportamento (comida de lobo, itens que atraem cavalo, encantáveis...) não contam: juntam coisas que não
 * têm nada a ver pra quem está arrumando.
 */
public final class Semelhanca {
	/** Tags com mais itens que isso são genéricas demais pra arrumar (ex.: tudo que queima na fornalha). */
	private static final int MAIOR_TAG = 256;

	private static final List<String> TAGS_DE_COMPORTAMENTO = List.of("tempt", "preferred", "repel", "ignored", "repairs",
		"_materials", "breaks", "duplicates", "gaze", "invisibility", "furnace", "creeper", "dampens", "noteblock", "tutorial",
		"harvestable", "shearable", "sulfur_cube", "cauldron", "cloning", "lectern", "poisonous", "swallowable", "disliked",
		"igniter", "safe_armor", "payment", "enchantable", "trimmable", "_food", "villager", "piglin", "collar", "loom",
		"brewing", "fuel", "flammable", "that_burn", "completes", "clonable", "extendable", "map_", "nautilus", "happy_ghast",
		"dyeable", "hidden", "freeze_immune", "bookshelf", "decorated_pot_ingredients", "wearable", "equippable", "can_",
		"armadillo", "axolotl", "frog", "goat", "camel", "horse", "llama", "panda", "parrot", "rabbit", "sheep", "sniffer",
		"strider", "turtle", "wolf", "fox", "bee_", "hoglin", "chicken", "cow_", "pig_", "zombie_horse");

	/** Palavras que não dizem o que o item é. */
	private static final Set<String> GENERICAS = Set.of("block", "of", "the", "on", "a", "and", "with", "item", "small",
		"large", "big", "tall", "short", "minecraft");

	/** Cores (e "light"): bed vermelha não é parente de lã vermelha. */
	private static final Set<String> CORES = Set.of("white", "orange", "magenta", "light", "blue", "yellow", "lime", "pink",
		"gray", "grey", "cyan", "purple", "brown", "green", "red", "black", "dark");

	private static final Map<String, String> SINONIMOS = Map.of("skull", "head", "stem", "log", "hyphae", "wood");

	private static final Map<TagKey<Item>, Integer> TAMANHOS = new ConcurrentHashMap<>();

	private Semelhanca() {}

	public static void esquecerTags() {
		TAMANHOS.clear();
	}

	/** As tags de categoria do item, com quantos itens cada uma tem. */
	public static Map<TagKey<Item>, Integer> categorias(Item item) {
		Map<TagKey<Item>, Integer> saida = new HashMap<>();
		Holder<Item> holder = BuiltInRegistries.ITEM.wrapAsHolder(item);
		holder.tags().forEach(tag -> {
			if (!ehDeComportamento(tag)) {
				int n = tamanho(tag);
				if (n >= 2 && n <= MAIOR_TAG) {
					saida.put(tag, n);
				}
			}
		});
		return saida;
	}

	private static boolean ehDeComportamento(TagKey<Item> tag) {
		String caminho = tag.location().getPath();
		for (String ruim : TAGS_DE_COMPORTAMENTO) {
			if (caminho.contains(ruim)) {
				return true;
			}
		}
		return false;
	}

	private static int tamanho(TagKey<Item> tag) {
		return TAMANHOS.computeIfAbsent(tag, t -> {
			int n = 0;
			for (Holder<Item> ignorado : BuiltInRegistries.ITEM.getTagOrEmpty(t)) {
				n++;
			}
			return n;
		});
	}

	/** O tipo do item pelo nome: a última palavra do id que diz alguma coisa (zombie_head → head). */
	public static String tipo(Item item) {
		String[] palavras = BuiltInRegistries.ITEM.getKey(item).getPath().split("_");
		for (int i = palavras.length - 1; i >= 0; i--) {
			String p = palavras[i];
			if (!GENERICAS.contains(p) && !CORES.contains(p)) {
				return SINONIMOS.getOrDefault(p, p);
			}
		}
		return "";
	}

	/** As outras palavras do id (material, madeira, metal...), sem cores, sem palavras vazias e sem o tipo. */
	public static Set<String> materiais(Item item) {
		String[] palavras = BuiltInRegistries.ITEM.getKey(item).getPath().split("_");
		String tipo = tipo(item);
		Set<String> saida = new HashSet<>();
		for (String p : palavras) {
			String s = SINONIMOS.getOrDefault(p, p);
			if (!GENERICAS.contains(s) && !CORES.contains(s) && !s.equals(tipo) && s.length() > 2) {
				saida.add(s);
			}
		}
		return saida;
	}
}

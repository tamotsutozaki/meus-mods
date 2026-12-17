package dev.meusmods.golem;

import dev.meusmods.Config;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * O cérebro do golem. O servidor já sabe o que tem em cada baú, então o golem não precisa abrir nenhum pra conferir:
 * antes de sair do baú de cobre ele já sabe pra onde vai cada pilha e se ela cabe lá.
 *
 * <p>Ordem de escolha pra cada pilha: um baú que já tem o mesmo item; senão, um baú com itens da mesma categoria; senão,
 * um baú com itens do mesmo tipo no nome; senão, um com o mesmo material no nome. Sem nada disso, a pilha fica no baú de
 * cobre. Baú vazio nunca é escolhido. Empate: o baú com mais itens parecidos, depois o mais perto do baú de cobre.
 */
public final class Planejador {
	public enum Motivo {
		MESMO_ITEM("same_item", "already has this item"),
		MESMA_CATEGORIA("same_category", "has items of the same category"),
		MESMO_TIPO("same_kind", "has items of the same kind"),
		MESMO_MATERIAL("same_material", "has items of the same material");

		/** Chave de tradução e o texto em inglês, usado quando o cliente não tem o mod. */
		public final String chave, ingles;

		Motivo(String chave, String ingles) {
			this.chave = "meusmods.copper_golem.reason." + chave;
			this.ingles = ingles;
		}
	}

	/** Um baú comum (simples ou duplo) perto do baú de cobre, com uma cópia do conteúdo pra simular o que cabe. */
	public static final class Bau {
		public final BlockPos pos;
		final double distancia;
		final List<ItemStack> simulacao = new ArrayList<>();
		final Map<Item, Integer> quantos = new HashMap<>();
		final Map<TagKey<Item>, Integer> categorias = new HashMap<>();
		final Map<String, Integer> tipos = new HashMap<>();
		final Map<String, Integer> materiais = new HashMap<>();

		Bau(BlockPos pos, Container container, BlockPos origem) {
			this.pos = pos;
			this.distancia = pos.distSqr(origem);
			for (int i = 0; i < container.getContainerSize(); i++) {
				ItemStack pilha = container.getItem(i);
				this.simulacao.add(pilha.copy());
				if (pilha.isEmpty()) {
					continue;
				}
				Item item = pilha.getItem();
				this.quantos.merge(item, pilha.getCount(), Integer::sum);
			}
			for (Item item : this.quantos.keySet()) {
				Semelhanca.categorias(item).keySet().forEach(t -> this.categorias.merge(t, 1, Integer::sum));
				this.tipos.merge(Semelhanca.tipo(item), 1, Integer::sum);
				Semelhanca.materiais(item).forEach(m -> this.materiais.merge(m, 1, Integer::sum));
			}
		}

		/** Quantos itens dessa pilha ainda cabem, contando o que já foi planejado pra cá. */
		int cabe(ItemStack pilha) {
			int espaco = 0;
			for (ItemStack s : this.simulacao) {
				if (s.isEmpty()) {
					espaco += pilha.getMaxStackSize();
				} else if (ItemStack.isSameItemSameComponents(s, pilha)) {
					espaco += Math.max(0, s.getMaxStackSize() - s.getCount());
				}
				if (espaco >= pilha.getCount()) {
					return pilha.getCount();
				}
			}
			return espaco;
		}

		void reservar(ItemStack pilha) {
			guardar(this.simulacao, pilha.copy());
		}

		boolean vazio() {
			return this.quantos.isEmpty();
		}
	}

	public record Destino(Bau bau, Motivo motivo) {}

	/** O que o golem vai levar nesta viagem, tirado do baú de cobre. */
	public record Viagem(BlockPos destino, List<ItemStack> pilhas, int pendentes) {}

	private Planejador() {}

	/** Os baús comuns no alcance do baú de cobre, sem os que o golem não consegue alcançar. */
	public static List<Bau> baus(ServerLevel level, BlockPos origem, Set<BlockPos> excluir) {
		Config.Golem cfg = Config.atual().golem();
		int r = cfg.raioHorizontal();
		int v = cfg.raioVertical();
		List<Bau> saida = new ArrayList<>();
		Set<BlockPos> vistos = new HashSet<>();
		for (int cx = (origem.getX() - r) >> 4; cx <= (origem.getX() + r) >> 4; cx++) {
			for (int cz = (origem.getZ() - r) >> 4; cz <= (origem.getZ() + r) >> 4; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					if (!(be instanceof ChestBlockEntity bau)) {
						continue;
					}
					BlockPos pos = bau.getBlockPos();
					if (Math.abs(pos.getX() - origem.getX()) > r || Math.abs(pos.getZ() - origem.getZ()) > r
						|| Math.abs(pos.getY() - origem.getY()) > v) {
						continue;
					}
					BlockState state = bau.getBlockState();
					if (!state.is(Blocks.CHEST) || bau.isLocked() || ChestBlock.isChestBlockedAt(level, pos)) {
						continue;
					}
					BlockPos canonico = pos;
					if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
						BlockPos outro = ChestBlock.getConnectedBlockPos(pos, state);
						if (excluir.contains(outro)) {
							continue;
						}
						canonico = outro.asLong() < pos.asLong() ? outro : pos;
					}
					if (excluir.contains(pos) || !vistos.add(canonico)) {
						continue;
					}
					Container container = ChestBlock.getContainer((ChestBlock) state.getBlock(), state, level, canonico, false);
					if (container != null) {
						saida.add(new Bau(canonico, container, origem));
					}
				}
			}
		}
		saida.sort(Comparator.comparingDouble(b -> b.distancia));
		return saida;
	}

	/**
	 * Pra cada pilha, o baú dela (ou null: fica no baú de cobre). Planeja em ordem, reservando espaço, então duas pilhas
	 * não contam com o mesmo lugar.
	 */
	public static List<Destino> planejar(List<Bau> baus, List<ItemStack> pilhas) {
		List<Destino> saida = new ArrayList<>();
		for (ItemStack pilha : pilhas) {
			Destino d = pilha.isEmpty() ? null : melhor(baus, pilha);
			if (d != null) {
				d.bau.reservar(pilha);
			}
			saida.add(d);
		}
		return saida;
	}

	private static Destino melhor(List<Bau> baus, ItemStack pilha) {
		Item item = pilha.getItem();
		// 1. o mesmo item: o baú com mais dele
		Destino d = escolher(baus, pilha, Motivo.MESMO_ITEM, b -> b.quantos.getOrDefault(item, 0));
		if (d != null || !Config.atual().golem().agruparParecidos()) {
			return d;
		}
		// 2. categoria: a tag mais específica em comum ganha; empate, mais itens daquela categoria
		Map<TagKey<Item>, Integer> minhas = Semelhanca.categorias(item);
		d = escolher(baus, pilha, Motivo.MESMA_CATEGORIA, b -> {
			int melhor = 0;
			for (Map.Entry<TagKey<Item>, Integer> e : minhas.entrySet()) {
				int n = b.categorias.getOrDefault(e.getKey(), 0);
				if (n > 0) {
					melhor = Math.max(melhor, (1000 - Math.min(999, e.getValue())) * 100 + Math.min(99, n));
				}
			}
			return melhor;
		});
		if (d != null) {
			return d;
		}
		// 3. o mesmo tipo no nome (head, planks, sword...)
		String tipo = Semelhanca.tipo(item);
		d = escolher(baus, pilha, Motivo.MESMO_TIPO, b -> tipo.isEmpty() ? 0 : b.tipos.getOrDefault(tipo, 0));
		if (d != null) {
			return d;
		}
		// 4. o mesmo material no nome (oak, iron, copper...)
		Set<String> materiais = Semelhanca.materiais(item);
		return escolher(baus, pilha, Motivo.MESMO_MATERIAL, b -> {
			int n = 0;
			for (String m : materiais) {
				n += b.materiais.getOrDefault(m, 0);
			}
			return n;
		});
	}

	private interface Nota {
		int de(Bau bau);
	}

	/** O baú de nota mais alta onde a pilha cabe inteira; se nenhum cabe inteira, o de nota mais alta onde cabe alguma. */
	private static Destino escolher(List<Bau> baus, ItemStack pilha, Motivo motivo, Nota nota) {
		Bau inteiro = null;
		Bau parte = null;
		int notaInteiro = 0;
		int notaParte = 0;
		for (Bau b : baus) {
			if (b.vazio()) {
				continue;
			}
			int n = nota.de(b);
			if (n <= 0) {
				continue;
			}
			int cabe = b.cabe(pilha);
			if (cabe >= pilha.getCount() && n > notaInteiro) {
				inteiro = b;
				notaInteiro = n;
			} else if (cabe > 0 && n > notaParte) {
				parte = b;
				notaParte = n;
			}
		}
		Bau escolhido = inteiro != null ? inteiro : parte;
		return escolhido == null ? null : new Destino(escolhido, motivo);
	}

	/** Se o baú de cobre tem alguma pilha com lugar pra ir. */
	public static boolean temTrabalho(ServerLevel level, BlockPos origem, Container bauDeCobre) {
		List<ItemStack> pilhas = conteudo(bauDeCobre);
		if (pilhas.stream().allMatch(ItemStack::isEmpty)) {
			return false;
		}
		return planejar(baus(level, origem, Set.of()), pilhas).stream().anyMatch(d -> d != null);
	}

	/**
	 * Tira do baú de cobre as pilhas da próxima viagem: todas as que vão pro mesmo baú (o que recebe mais pilhas), até o
	 * limite da config. Vazio se nada tem lugar.
	 */
	public static Optional<Viagem> recolher(ServerLevel level, BlockPos origem, Container bauDeCobre) {
		List<ItemStack> pilhas = conteudo(bauDeCobre);
		List<Destino> destinos = planejar(baus(level, origem, Set.of()), pilhas);
		Map<Bau, List<Integer>> porBau = new LinkedHashMap<>();
		for (int i = 0; i < destinos.size(); i++) {
			if (destinos.get(i) != null) {
				porBau.computeIfAbsent(destinos.get(i).bau(), b -> new ArrayList<>()).add(i);
			}
		}
		if (porBau.isEmpty()) {
			return Optional.empty();
		}
		Bau alvo = porBau.entrySet().stream()
			.max(Comparator.<Map.Entry<Bau, List<Integer>>>comparingInt(e -> e.getValue().size())
				.thenComparingDouble(e -> -e.getKey().distancia))
			.orElseThrow().getKey();
		List<Integer> slots = porBau.get(alvo);
		int limite = Config.atual().golem().pilhasPorViagem();
		List<ItemStack> levar = new ArrayList<>();
		for (int i = 0; i < slots.size() && levar.size() < limite; i++) {
			ItemStack tirada = bauDeCobre.removeItemNoUpdate(slots.get(i));
			if (!tirada.isEmpty()) {
				levar.add(tirada);
			}
		}
		int pendentes = destinos.stream().mapToInt(d -> d == null ? 0 : 1).sum() - levar.size();
		bauDeCobre.setChanged();
		return levar.isEmpty() ? Optional.empty() : Optional.of(new Viagem(alvo.pos, levar, pendentes));
	}

	/** Pra onde o golem leva o que está carregando: o baú da primeira pilha que tem lugar; null se nenhuma tem. */
	public static BlockPos destinoDaCarga(ServerLevel level, BlockPos origem, List<ItemStack> carga, Set<BlockPos> excluir) {
		for (Destino d : planejar(baus(level, origem, excluir), carga)) {
			if (d != null) {
				return d.bau().pos;
			}
		}
		return null;
	}

	/** Se o bloco é um baú de cobre (de onde o golem tira). */
	public static boolean ehBauDeCobre(BlockState state) {
		return state.is(BlockTags.COPPER_CHESTS);
	}

	public static List<ItemStack> conteudo(Container container) {
		List<ItemStack> saida = new ArrayList<>();
		for (int i = 0; i < container.getContainerSize(); i++) {
			saida.add(container.getItem(i));
		}
		return saida;
	}

	/** Guarda a pilha na lista: primeiro completa pilhas iguais, depois usa espaços vazios. Devolve o que sobrou. */
	public static ItemStack guardar(List<ItemStack> slots, ItemStack pilha) {
		for (ItemStack s : slots) {
			if (pilha.isEmpty()) {
				return ItemStack.EMPTY;
			}
			if (!s.isEmpty() && ItemStack.isSameItemSameComponents(s, pilha) && s.getCount() < s.getMaxStackSize()) {
				int n = Math.min(pilha.getCount(), s.getMaxStackSize() - s.getCount());
				s.grow(n);
				pilha.shrink(n);
			}
		}
		for (int i = 0; i < slots.size() && !pilha.isEmpty(); i++) {
			if (slots.get(i).isEmpty()) {
				int n = Math.min(pilha.getCount(), pilha.getMaxStackSize());
				slots.set(i, pilha.split(n));
			}
		}
		return pilha.isEmpty() ? ItemStack.EMPTY : pilha;
	}

	/** O mesmo que {@link #guardar(List, ItemStack)}, direto no baú. */
	public static ItemStack guardar(Container container, ItemStack pilha) {
		List<ItemStack> slots = new ArrayList<>(conteudo(container));
		for (int i = 0; i < slots.size(); i++) {
			slots.set(i, slots.get(i).copy());
		}
		ItemStack sobra = guardar(slots, pilha.copy());
		for (int i = 0; i < slots.size(); i++) {
			if (!ItemStack.matches(slots.get(i), container.getItem(i))) {
				container.setItem(i, slots.get(i));
			}
		}
		container.setChanged();
		return sobra;
	}
}

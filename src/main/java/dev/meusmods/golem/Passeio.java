package dev.meusmods.golem;

import dev.meusmods.Config;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * O passeio do golem sem trabalho: fica perto do baú de cobre mais próximo, em vez de ir se afastando sem rumo. Se
 * está longe (acabou de guardar algo, por exemplo), volta primeiro. Sem baú de cobre que ele alcance, passeia do jeito
 * do jogo.
 */
public final class Passeio {
	/** Até onde o golem procura baú de cobre (o mesmo alcance do jogo). */
	private static final int BUSCA_HORIZONTAL = 32;
	private static final int BUSCA_VERTICAL = 8;
	/** Cada caminhada é curta, pra ele ficar rodando em vez de atravessar a área toda. */
	private static final int PASSO_HORIZONTAL = 4;
	private static final int PASSO_VERTICAL = 2;
	/** Quantos baús de cobre ele tenta alcançar antes de desistir de voltar. */
	private static final int TENTATIVAS = 3;

	private Passeio() {}

	public static BehaviorControl<PathfinderMob> pertoDoBau(BehaviorControl<PathfinderMob> doJogo, float velocidade) {
		return BehaviorBuilder.create(i -> i.group(i.absent(MemoryModuleType.WALK_TARGET)).apply(i, destino -> (level, golem, tempo) -> {
			Config.Golem cfg = Config.atual().golem();
			int raio = cfg.raioParado();
			if (!cfg.ligado() || raio <= 0 || golem.isLeashed()) {
				return doJogo.tryStart(level, golem, tempo);
			}
			List<BlockPos> baus = bausDeCobre(level, golem.blockPosition());
			if (baus.isEmpty()) {
				return doJogo.tryStart(level, golem, tempo);
			}
			BlockPos perto = baus.getFirst();
			if (dentro(golem.blockPosition(), perto, raio)) {
				Vec3 lugar = LandRandomPos.getPos(golem, PASSO_HORIZONTAL, PASSO_VERTICAL,
					pos -> dentro(pos, perto, raio) ? golem.getWalkTargetValue(pos) : Double.NEGATIVE_INFINITY);
				destino.setOrErase(Optional.ofNullable(lugar).map(l -> new WalkTarget(l, velocidade, 0)));
				return true;
			}
			for (BlockPos bau : baus.subList(0, Math.min(TENTATIVAS, baus.size()))) {
				Path caminho = golem.getNavigation().createPath(bau, 1);
				if (caminho != null && caminho.getEndNode() != null && dentro(caminho.getEndNode().asBlockPos(), bau, raio)) {
					destino.set(new WalkTarget(bau, velocidade, Math.min(2, raio)));
					return true;
				}
			}
			return doJogo.tryStart(level, golem, tempo);
		}));
	}

	private static boolean dentro(BlockPos pos, BlockPos bau, int raio) {
		return pos.distSqr(bau) <= raio * raio;
	}

	/** Os baús de cobre no alcance, do mais perto pro mais longe. */
	private static List<BlockPos> bausDeCobre(ServerLevel level, BlockPos centro) {
		int r = BUSCA_HORIZONTAL;
		List<BlockPos> saida = new ArrayList<>();
		for (int cx = (centro.getX() - r) >> 4; cx <= (centro.getX() + r) >> 4; cx++) {
			for (int cz = (centro.getZ() - r) >> 4; cz <= (centro.getZ() + r) >> 4; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					BlockPos pos = be.getBlockPos();
					if (be instanceof ChestBlockEntity && Planejador.ehBauDeCobre(be.getBlockState())
						&& Math.abs(pos.getX() - centro.getX()) <= r && Math.abs(pos.getZ() - centro.getZ()) <= r
						&& Math.abs(pos.getY() - centro.getY()) <= BUSCA_VERTICAL) {
						saida.add(pos);
					}
				}
			}
		}
		saida.sort(Comparator.comparingDouble(pos -> pos.distSqr(centro)));
		return saida;
	}
}

package dev.meusmods.mixin.golem;

import dev.meusmods.Config;
import dev.meusmods.golem.Carga;
import dev.meusmods.golem.GolemOrganizador;
import dev.meusmods.golem.Planejador;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * O comportamento de levar itens do Copper Golem, com as decisões trocadas pelas do {@link Planejador}:
 * <ul>
 *   <li>só vai a um baú de cobre que tem alguma pilha com lugar pra ir;</li>
 *   <li>tira de uma vez as pilhas que vão pro mesmo baú (até o limite da config);</li>
 *   <li>vai direto ao baú certo, sem visitar baús pra conferir; o que não tem lugar volta pro baú de cobre;</li>
 *   <li>com muita coisa pra guardar, anda mais rápido e demora menos em cada baú.</li>
 * </ul>
 * Golem que já estava carregando algo quando o mod foi instalado termina a viagem do jeito do jogo.
 */
@Mixin(TransportItemsBetweenContainers.class)
public abstract class TransporteDoGolemMixin {
	@Shadow
	private TransportItemsBetweenContainers.@Nullable TransportItemTarget target;

	@Shadow
	private int ticksSinceReachingTarget;

	@Shadow
	protected abstract void stopTargetingCurrentTarget(PathfinderMob body);

	@Shadow
	protected abstract void clearMemoriesAfterMatchingTargetFound(PathfinderMob body);

	private static @Nullable Carga meusmods$carga(PathfinderMob body) {
		return body instanceof CopperGolem golem && !golem.getMainHandItem().isEmpty() ? golem.getAttached(GolemOrganizador.CARGA) : null;
	}

	private static List<ItemStack> meusmods$tudo(PathfinderMob body, Carga carga) {
		List<ItemStack> tudo = new ArrayList<>();
		tudo.add(body.getMainHandItem());
		tudo.addAll(carga.extras());
		return tudo;
	}

	/** Baús que o golem já não conseguiu alcançar nesta dimensão. */
	private static Set<BlockPos> meusmods$inalcancaveis(PathfinderMob body, Level level) {
		Set<BlockPos> saida = new HashSet<>();
		for (GlobalPos g : body.getBrain().getMemory(MemoryModuleType.UNREACHABLE_TRANSPORT_BLOCK_POSITIONS).orElse(Set.of())) {
			if (g.dimension().equals(level.dimension())) {
				saida.add(g.pos());
			}
		}
		return saida;
	}

	// Carregando: o destino é o baú que o planejador escolheu; sem lugar, volta pro baú de cobre de onde saiu.
	@Inject(method = "getTransportTarget", at = @At("HEAD"), cancellable = true)
	private void meusmods$destino(ServerLevel level, PathfinderMob body,
		CallbackInfoReturnable<Optional<TransportItemsBetweenContainers.TransportItemTarget>> cir) {
		Carga carga = meusmods$carga(body);
		if (carga == null) {
			return;
		}
		Set<BlockPos> excluir = meusmods$inalcancaveis(body, level);
		BlockPos destino = Planejador.destinoDaCarga(level, carga.origem(), meusmods$tudo(body, carga), excluir);
		if (destino == null && !excluir.contains(carga.origem()) && Planejador.ehBauDeCobre(level.getBlockState(carga.origem()))) {
			destino = carga.origem();
		}
		if (destino == null) {
			// nem baú certo nem baú de cobre (quebrado ou inalcançável): larga a carga ali mesmo
			for (ItemStack pilha : meusmods$tudo(body, carga)) {
				body.spawnAtLocation(level, pilha.copy());
			}
			body.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			body.removeAttached(GolemOrganizador.CARGA);
			cir.setReturnValue(Optional.empty());
			return;
		}
		body.setAttached(GolemOrganizador.CARGA, carga.comDestino(destino));
		cir.setReturnValue(Optional.ofNullable(TransportItemsBetweenContainers.TransportItemTarget.tryCreatePossibleTarget(destino, level)));
	}

	// Procurando baú de cobre: pula os que não têm nada com lugar pra ir (o golem não fica abrindo à toa).
	@Inject(method = "isTargetValidToPick", at = @At("RETURN"), cancellable = true)
	private void meusmods$soComTrabalho(PathfinderMob body, Level level, BlockEntity blockEntity, Set<GlobalPos> visitados,
		Set<GlobalPos> inalcancaveis, AABB area, CallbackInfoReturnable<TransportItemsBetweenContainers.@Nullable TransportItemTarget> cir) {
		TransportItemsBetweenContainers.TransportItemTarget alvo = cir.getReturnValue();
		if (alvo != null && Config.atual().golem().ligado() && body instanceof CopperGolem && body.getMainHandItem().isEmpty() && level instanceof ServerLevel server
			&& !Planejador.temTrabalho(server, alvo.pos(), alvo.container())) {
			cir.setReturnValue(null);
		}
	}

	// Carregando: aceita baú comum (destino) e baú de cobre (volta); o destino exato é o do planejador.
	@Inject(method = "isWantedBlock", at = @At("HEAD"), cancellable = true)
	private void meusmods$blocos(PathfinderMob mob, BlockState state, CallbackInfoReturnable<Boolean> cir) {
		if (meusmods$carga(mob) != null) {
			cir.setReturnValue(state.is(Blocks.CHEST) || Planejador.ehBauDeCobre(state));
		}
	}

	// Chegou: decide se pega (o baú de cobre tem trabalho) ou se larga (é o baú planejado).
	@Inject(method = "doReachedTargetInteraction", at = @At("HEAD"), cancellable = true)
	private void meusmods$decidir(PathfinderMob body, Container container, BiConsumer<PathfinderMob, Container> pegou,
		BiConsumer<PathfinderMob, Container> naoPegou, BiConsumer<PathfinderMob, Container> largou,
		BiConsumer<PathfinderMob, Container> naoLargou, CallbackInfo ci) {
		if (!(body instanceof CopperGolem) || this.target == null || !(body.level() instanceof ServerLevel level)) {
			return;
		}
		if (body.getMainHandItem().isEmpty()) {
			if (!Config.atual().golem().ligado()) {
				return;
			}
			(Planejador.temTrabalho(level, this.target.pos(), container) ? pegou : naoPegou).accept(body, container);
			ci.cancel();
			return;
		}
		Carga carga = body.getAttached(GolemOrganizador.CARGA);
		if (carga != null) {
			boolean certo = carga.destino().map(d -> d.equals(this.target.pos())).orElse(false);
			(certo ? largou : naoLargou).accept(body, container);
			ci.cancel();
		}
	}

	@Inject(method = "pickUpItems", at = @At("HEAD"), cancellable = true)
	private void meusmods$pegar(PathfinderMob body, Container container, CallbackInfo ci) {
		if (!Config.atual().golem().ligado() || !(body instanceof CopperGolem) || this.target == null || !(body.level() instanceof ServerLevel level)) {
			return;
		}
		ci.cancel();
		BlockPos origem = this.target.pos();
		Optional<Planejador.Viagem> viagem = Planejador.recolher(level, origem, container);
		if (viagem.isEmpty()) {
			this.stopTargetingCurrentTarget(body);
			return;
		}
		List<ItemStack> pilhas = viagem.get().pilhas();
		body.setItemSlot(EquipmentSlot.MAINHAND, pilhas.getFirst());
		body.setGuaranteedDrop(EquipmentSlot.MAINHAND);
		body.setAttached(GolemOrganizador.CARGA,
			new Carga(origem, Optional.of(viagem.get().destino()), List.copyOf(pilhas.subList(1, pilhas.size())), viagem.get().pendentes()));
		body.setAttached(GolemOrganizador.PRESSA, viagem.get().pendentes() + pilhas.size());
		this.clearMemoriesAfterMatchingTargetFound(body);
	}

	@Inject(method = "putDownItem", at = @At("HEAD"), cancellable = true)
	private void meusmods$largar(PathfinderMob body, Container container, CallbackInfo ci) {
		Carga carga = meusmods$carga(body);
		if (carga == null || this.target == null || !(body.level() instanceof ServerLevel level)) {
			return;
		}
		ci.cancel();
		boolean devolvendo = this.target.pos().equals(carga.origem());
		List<ItemStack> tudo = meusmods$tudo(body, carga);
		// aqui fica só o que foi planejado pra este baú; o resto da carga segue pro baú dela
		List<Planejador.Destino> plano = devolvendo ? List.of()
			: Planejador.planejar(Planejador.baus(level, carga.origem(), Set.of()), tudo.stream().map(ItemStack::copy).toList());
		List<ItemStack> sobras = new ArrayList<>();
		for (int i = 0; i < tudo.size(); i++) {
			Planejador.Destino d = devolvendo ? null : plano.get(i);
			boolean aqui = devolvendo || d != null && d.bau().pos.equals(this.target.pos());
			ItemStack sobra = aqui ? Planejador.guardar(container, tudo.get(i)) : tudo.get(i).copy();
			if (!sobra.isEmpty()) {
				sobras.add(sobra);
			}
		}
		if (devolvendo && !sobras.isEmpty()) {
			// o baú de cobre encheu enquanto ele estava fora: não tem pra onde voltar, larga no chão
			sobras.forEach(s -> body.spawnAtLocation(level, s));
			sobras.clear();
		}
		if (sobras.isEmpty()) {
			body.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			body.removeAttached(GolemOrganizador.CARGA);
			body.setAttached(GolemOrganizador.PRESSA, carga.pendentes());
			this.clearMemoriesAfterMatchingTargetFound(body);
		} else {
			// não coube tudo (o baú encheu): o resto procura outro lugar
			body.setItemSlot(EquipmentSlot.MAINHAND, sobras.getFirst());
			body.setAttached(GolemOrganizador.CARGA, carga.comExtras(sobras.subList(1, sobras.size())).comDestino(null));
			this.stopTargetingCurrentTarget(body);
		}
	}

	// Com pressa (muita coisa esperando no baú de cobre), anda mais rápido.
	@ModifyArg(method = "walkTowardsTarget", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/ai/behavior/BehaviorUtils;setWalkAndLookTargetMemories(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/core/BlockPos;FI)V"),
		index = 2)
	private float meusmods$velocidade(LivingEntity quem, BlockPos onde, float velocidade, int perto) {
		return velocidade * meusmods$pressa(quem, 0.1F, 1.6F);
	}

	// Com pressa, encurta a parada no baú de 3 s para 1,5 s: pula direto pro tick em que o jogo fecha o baú.
	@Inject(method = "onReachedTarget", at = @At("HEAD"))
	private void meusmods$parada(TransportItemsBetweenContainers.TransportItemTarget alvo, Level level, PathfinderMob body, CallbackInfo ci) {
		if (this.ticksSinceReachingTarget == 29 && meusmods$pressa(body, 1.0F, 2.0F) >= 2.0F) {
			this.ticksSinceReachingTarget = 59;
		}
	}

	/** 1 + passo por pilha esperando, até o máximo; 1 se o golem não tem pressa ou a config desligou. */
	private static float meusmods$pressa(LivingEntity quem, float passo, float maximo) {
		Config.Golem cfg = Config.atual().golem();
		if (!(quem instanceof CopperGolem) || !cfg.ligado() || !cfg.acelerar()) {
			return 1.0F;
		}
		Integer pilhas = quem.getAttached(GolemOrganizador.PRESSA);
		return pilhas == null || pilhas <= 1 ? 1.0F : Math.min(maximo, 1.0F + passo * pilhas);
	}
}

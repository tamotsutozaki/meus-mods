package dev.meusmods;

import com.mojang.brigadier.CommandDispatcher;
import dev.meusmods.golem.Planejador;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * /meu reload: relê a config (só operador).
 * /meu golem plan: olha o baú de cobre mais perto e diz pra onde o golem levaria cada pilha, e por quê.
 * Os textos têm tradução, com o inglês de reserva para quem joga sem o mod no cliente.
 */
final class Comandos {
	private Comandos() {}

	static void registrar(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("meu")
			.then(Commands.literal("reload").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> {
				String erro = Config.carregar();
				String arquivo = Config.arquivo().toString();
				if (erro == null) {
					c.getSource().sendSuccess(() -> texto("meusmods.command.reload.ok", "Meu's Mods config reloaded from %s", arquivo), true);
					return 1;
				}
				c.getSource().sendFailure(texto("meusmods.command.reload.error", "Could not read %s (%s); using the defaults.", arquivo, erro));
				return 0;
			}))
			.then(Commands.literal("golem")
				.then(Commands.literal("plan").executes(c -> planoDoGolem(c.getSource())))));
	}

	static MutableComponent texto(String chave, String ingles, Object... args) {
		return Component.translatableWithFallback(chave, ingles, args);
	}

	private static int planoDoGolem(CommandSourceStack fonte) {
		Config.Golem cfg = Config.atual().golem();
		if (!cfg.ligado()) {
			fonte.sendFailure(texto("meusmods.copper_golem.plan.disabled", "The Copper Golem feature is turned off in the config."));
			return 0;
		}
		ServerLevel level = fonte.getLevel();
		BlockPos perto = BlockPos.containing(fonte.getPosition());
		BlockPos bauDeCobre = null;
		for (BlockPos pos : BlockPos.betweenClosed(perto.offset(-8, -4, -8), perto.offset(8, 4, 8))) {
			if (Planejador.ehBauDeCobre(level.getBlockState(pos)) && (bauDeCobre == null || pos.distSqr(perto) < bauDeCobre.distSqr(perto))) {
				bauDeCobre = pos.immutable();
			}
		}
		if (bauDeCobre == null) {
			fonte.sendFailure(texto("meusmods.copper_golem.plan.none", "No copper chest within 8 blocks."));
			return 0;
		}
		BlockState state = level.getBlockState(bauDeCobre);
		Container container = ChestBlock.getContainer((ChestBlock) state.getBlock(), state, level, bauDeCobre, true);
		if (container == null) {
			return 0;
		}
		List<Planejador.Bau> baus = Planejador.baus(level, bauDeCobre, Set.of());
		List<ItemStack> pilhas = Planejador.conteudo(container).stream().map(ItemStack::copy).toList();
		List<Planejador.Destino> destinos = Planejador.planejar(baus, pilhas);
		String onde = posicao(bauDeCobre);
		fonte.sendSuccess(() -> texto("meusmods.copper_golem.plan.header",
			"Copper chest at %s: %s chests in range (%s blocks to each side, %s up and down).",
			onde, baus.size(), cfg.raioHorizontal(), cfg.raioVertical()).withStyle(ChatFormatting.GOLD), false);
		boolean algum = false;
		for (int i = 0; i < pilhas.size(); i++) {
			ItemStack pilha = pilhas.get(i);
			if (pilha.isEmpty()) {
				continue;
			}
			algum = true;
			Planejador.Destino d = destinos.get(i);
			MutableComponent linha = Component.literal(pilha.getCount() + "x ").append(pilha.getHoverName()).append(" → ");
			if (d == null) {
				linha.append(texto("meusmods.copper_golem.plan.stays", "stays in the copper chest").withStyle(ChatFormatting.GRAY));
			} else {
				linha.append(texto("meusmods.copper_golem.plan.chest", "chest at %s", posicao(d.bau().pos)).withStyle(ChatFormatting.GREEN))
					.append(Component.literal(" (").append(texto(d.motivo().chave, d.motivo().ingles)).append(")").withStyle(ChatFormatting.GRAY));
			}
			fonte.sendSuccess(() -> linha, false);
		}
		if (!algum) {
			fonte.sendSuccess(() -> texto("meusmods.copper_golem.plan.empty", "The copper chest is empty."), false);
		}
		return 1;
	}

	private static String posicao(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}

package dev.meusmods.mixin.xp;

import dev.meusmods.Config;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * XP plano: todo nível pede os mesmos pontos. O jogo inteiro (ganhar XP, gastar níveis, a barra) passa por este
 * cálculo, então basta trocar ele. A barra do cliente usa o progresso que o servidor manda.
 */
@Mixin(Player.class)
public abstract class XpPlanoMixin {
	@Inject(method = "getXpNeededForNextLevel", at = @At("HEAD"), cancellable = true)
	private void meusmods$xpPlano(CallbackInfoReturnable<Integer> cir) {
		Config.Xp cfg = Config.atual().xp();
		if (cfg.ligado()) {
			cir.setReturnValue(cfg.pontosPorNivel());
		}
	}
}

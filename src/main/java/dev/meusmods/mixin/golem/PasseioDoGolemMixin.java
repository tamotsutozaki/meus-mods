package dev.meusmods.mixin.golem;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.meusmods.golem.Passeio;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.animal.golem.CopperGolemAi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Troca o passeio aleatório do Copper Golem pelo {@link Passeio}, que não se afasta do baú de cobre. */
@Mixin(CopperGolemAi.class)
public abstract class PasseioDoGolemMixin {
	@ModifyExpressionValue(method = "initIdleActivity", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/ai/behavior/RandomStroll;stroll(FII)Lnet/minecraft/world/entity/ai/behavior/BehaviorControl;"))
	private static BehaviorControl<PathfinderMob> meusmods$pertoDoBau(BehaviorControl<PathfinderMob> doJogo) {
		return Passeio.pertoDoBau(doJogo, 1.0F);
	}
}

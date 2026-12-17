package dev.meusmods.golem;

import dev.meusmods.MeusMods;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;

/**
 * Copper Golem organizador: leva cada item direto pro baú onde ele já fica (ou onde ficam os parecidos), sem abrir
 * baús pra conferir. O comportamento fica no mixin {@code TransporteDoGolemMixin}; aqui ficam os dados e os eventos.
 */
public final class GolemOrganizador {
	/** No golem: a carga que ele está levando (sobrevive a fechar o mundo). */
	public static final AttachmentType<Carga> CARGA = AttachmentRegistry.createPersistent(MeusMods.id("copper_golem_cargo"), Carga.CODEC);

	/** No golem, só na memória: quantas pilhas ainda esperavam no baú de cobre (deixa ele mais rápido). */
	public static final AttachmentType<Integer> PRESSA = AttachmentRegistry.create(MeusMods.id("copper_golem_hurry"));

	private GolemOrganizador() {}

	public static void iniciar() {
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((servidor, recursos, ok) -> Semelhanca.esquecerTags());
		// golem morto ou virado estátua: o item da mão já cai pelo jogo; as pilhas extras caem aqui
		ServerEntityEvents.ENTITY_UNLOAD.register((entidade, level) -> {
			Entity.RemovalReason motivo = entidade.getRemovalReason();
			if (entidade instanceof CopperGolem golem && motivo != null && motivo.shouldDestroy()) {
				Carga carga = golem.getAttached(CARGA);
				if (carga != null) {
					for (ItemStack pilha : carga.extras()) {
						golem.spawnAtLocation(level, pilha);
					}
					golem.removeAttached(CARGA);
				}
			}
		});
	}
}

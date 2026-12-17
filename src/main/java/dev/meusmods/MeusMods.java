package dev.meusmods;

import dev.meusmods.golem.GolemOrganizador;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Meu's Mods: vários ajustes pequenos no jogo, cada um numa pasta e com liga/desliga na config. */
public class MeusMods implements ModInitializer {
	public static final String MOD_ID = "meusmods";
	public static final Logger LOG = LoggerFactory.getLogger("Meu's Mods");

	public static Identifier id(String caminho) {
		return Identifier.fromNamespaceAndPath(MOD_ID, caminho);
	}

	@Override
	public void onInitialize() {
		String erro = Config.carregar();
		if (erro != null) {
			LOG.warn("Could not read {} ({}); using the defaults.", Config.arquivo(), erro);
		}
		GolemOrganizador.iniciar();
		CommandRegistrationCallback.EVENT.register((dispatcher, registro, ambiente) -> Comandos.registrar(dispatcher));
	}
}

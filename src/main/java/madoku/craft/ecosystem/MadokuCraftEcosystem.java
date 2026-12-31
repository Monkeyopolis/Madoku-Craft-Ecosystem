package madoku.craft.ecosystem;

import net.fabricmc.api.ModInitializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MadokuCraftEcosystem implements ModInitializer {
	public static final String MOD_ID = "madoku-craft-ecosystem";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("Madoku Craft Ecosystem initialized.");
	}
}

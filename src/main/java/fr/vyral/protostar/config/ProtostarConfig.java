package fr.vyral.protostar.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import fr.vyral.protostar.Protostar;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Settings of config/protostar.json. The file is written on first launch, with every key at its default. */
public final class ProtostarConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ProtostarConfig instance = new ProtostarConfig();

	/** Rules of the world: only the values of the server count. */
	/** "hard", as the mod was meant, or "normal": softer fights, and a better chance. */
	private String difficulty = "hard";
	private float machineSpeed = 1;
	private float energyCost = 1;
	private float generatorOutput = 1;
	/** How much hydrogen a jetpack burns, between 0.1 and 5 times the usual. */
	private float jetpackFuelUse = 1;
	/** Without them, a chamber that overheats purges itself. */
	private boolean chamberAccidents = true;
	private boolean accidentDamage = true;
	/** Without them, a star that nobody holds goes out quietly. */
	private boolean starAccidents = true;
	/** Real craters, as big as the star was. Without them, an accident only destroys what held the star. */
	private boolean starTerrainDamage = true;
	/** Without it, what an outfall releases vanishes in the water, and leaves no trace. */
	private boolean waterPollution = true;
	/** The most stars in one dimension. */
	private int starLimit = 8;
	/** The great bursts of fire that the giants have by themselves. What is thrown into a star still makes it lose a few drops. */
	private boolean starEruptions = true;
	private boolean hammerBreaksBlocks = true;
	private boolean hammerHurtsPlayers = true;
	/** A few great moments of each player are kept in their own file of the save, and shown to nobody else. */
	private boolean memories = true;

	/** Comfort of the player: only the values of the client count. */
	private float machineVolume = 1;
	private boolean statusOverlay = true;
	private boolean animations = true;
	/** The bright flash of an accident. */
	private boolean flashes = true;
	/** How bright a flash is, between 0 and 1. */
	private float flashStrength = 1;
	/** How much the picture trembles, between 0 and 1. */
	private float shakes = 1;
	/** "auto", "full" or "simple". Auto is simple when the game is set to its fast graphics. */
	private String starQuality = "auto";
	/** How much the stars light up the landscape, between 0 and 1. */
	private float starLight = 1;
	/** How much a black hole bends the picture behind it. At 0, only its shadow and its disc are drawn. */
	private float starBending = 1;
	/** The music of the mod in its great moments. It is on the slider "Music" of the game. */
	private boolean starMusic = true;
	/** "all", "first" or "none": whether the camera leaves the player for the great moments, each time, the first time only, or never. */
	private String cinematics = "first";
	/** The black bars above and below them. */
	private boolean cinematicBars = true;

	public static ProtostarConfig get() {
		return instance;
	}

	public boolean hard() {
		return !"normal".equals(difficulty);
	}

	public float machineSpeed() {
		return clamp(machineSpeed);
	}

	public float energyCost() {
		return clamp(energyCost);
	}

	public float generatorOutput() {
		return clamp(generatorOutput);
	}

	public float jetpackFuelUse() {
		return Float.isFinite(jetpackFuelUse) ? Math.max(0.1F, Math.min(5, jetpackFuelUse)) : 1;
	}

	public boolean chamberAccidents() {
		return chamberAccidents;
	}

	public boolean accidentDamage() {
		return accidentDamage;
	}

	public boolean starAccidents() {
		return starAccidents;
	}

	public boolean starTerrainDamage() {
		return starTerrainDamage;
	}

	public boolean waterPollution() {
		return waterPollution;
	}

	public int starLimit() {
		return Math.max(0, Math.min(64, starLimit));
	}

	public boolean starEruptions() {
		return starEruptions;
	}

	public boolean hammerBreaksBlocks() {
		return hammerBreaksBlocks;
	}

	public boolean hammerHurtsPlayers() {
		return hammerHurtsPlayers;
	}

	public boolean memories() {
		return memories;
	}

	public float flashStrength() {
		return portion(flashStrength);
	}

	public float shakes() {
		return portion(shakes);
	}

	public String starQuality() {
		return starQuality == null ? "auto" : starQuality;
	}

	public float starLight() {
		return portion(starLight);
	}

	public float starBending() {
		return portion(starBending);
	}

	public boolean starMusic() {
		return starMusic;
	}

	public String cinematics() {
		return cinematics == null ? "first" : cinematics;
	}

	public boolean cinematicBars() {
		return cinematicBars;
	}

	public boolean flashes() {
		return flashes;
	}

	public float machineVolume() {
		return Math.max(0, Math.min(1, machineVolume));
	}

	public boolean statusOverlay() {
		return statusOverlay;
	}

	public boolean animations() {
		return animations;
	}

	private static float portion(float value) {
		return Float.isFinite(value) ? Math.max(0, Math.min(1, value)) : 1;
	}

	private static float clamp(float value) {
		return Float.isFinite(value) ? Math.max(0.05F, Math.min(20, value)) : 1;
	}

	public static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("protostar.json");
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				ProtostarConfig loaded = GSON.fromJson(reader, ProtostarConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			} catch (IOException | JsonParseException exception) {
				// Keep the broken file as it is, so that the player can repair it.
				Protostar.LOGGER.error("Cannot read {}, using the default settings", file, exception);
				return;
			}
		}
		try {
			Files.createDirectories(file.getParent());
			try (Writer writer = Files.newBufferedWriter(file)) {
				GSON.toJson(instance, writer);
			}
		} catch (IOException exception) {
			Protostar.LOGGER.warn("Cannot write {}", file, exception);
		}
	}
}

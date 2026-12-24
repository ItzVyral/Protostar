package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.dome.DomeBlueprint;
import fr.vyral.protostar.gadget.SuitModule;
import fr.vyral.protostar.machine.UpgradeType;
import fr.vyral.protostar.progress.WholeSky;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.StarSeed;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

/**
 * The stars of the Observatory, written once: they become advancements (the progress of each player, kept by the game)
 * and the map drawn on the client. A star is lit by holding an item, or by an event of a machine.
 */
final class Stars {
	record Star(String tier, String name, int x, int y, Item icon, @Nullable String event, boolean goal, @Nullable String recipe, List<String> parents) {
		String path() {
			return tier + "/" + name;
		}
	}

	/** Together they draw a flame. */
	static final List<Star> SPARK = List.of(
			held("casing", 82, 112, ModBlocks.MACHINE_CASING, "machine_casing", "root"),
			held("coil", 138, 112, ModItems.COPPER_COIL, "copper_coil", "root"),
			held("generator", 110, 96, ModBlocks.FIREBOX_GENERATOR, "firebox_generator", "casing", "coil"),
			event("hot", 66, 88, ModBlocks.FIREBOX_GENERATOR, "firebox_hot", false, null, "generator"),
			held("cable", 154, 88, ModBlocks.ENERGY_CABLE, "energy_cable", "generator"),
			held("mill", 96, 72, ModBlocks.ROLLER_MILL, "roller_mill", "generator"),
			event("dust", 78, 52, ModItems.IRON_DUST, "ore_milled", false, null, "mill"),
			held("furnace", 130, 66, ModBlocks.COIL_FURNACE, "coil_furnace", "generator"),
			event("doubled", 110, 20, Items.IRON_INGOT, "dust_smelted", true, null, "dust", "furnace"),
			held("battery", 178, 66, ModBlocks.BATTERY, "battery", "cable"),
			event("full", 168, 40, ModBlocks.BATTERY, "battery_full", false, null, "battery"),
			event("tuned", 42, 66, ModItems.TUNING_WRENCH, "side_tuned", false, "tuning_wrench", "casing"),
			event("module", 52, 40, ModItems.MODULES.get(UpgradeType.SPEED), "module_installed", false, "speed_module", "mill"));

	static final Star ROOT = new Star("spark", "root", 110, 130, ModItems.STAR_CHART, null, false, "star_chart", List.of());

	/** Together they draw a rocket. */
	static final List<Star> PRESSURE = List.of(
			pressure("tank", 110, 126, ModBlocks.FLUID_TANK, null, false, "fluid_tank"),
			pressure("pipe", 84, 112, ModBlocks.FLUID_PIPE, null, false, "fluid_pipe", "tank"),
			pressure("pump", 136, 112, ModBlocks.HOSE_PUMP, null, false, "hose_pump", "tank"),
			pressure("pumped", 136, 88, Items.WATER_BUCKET, "first_pumped", false, null, "pump"),
			pressure("electrolyzer", 110, 90, ModBlocks.ELECTROLYZER, null, false, "electrolyzer", "pipe", "pump"),
			pressure("hydrogen", 110, 64, ModBlocks.ELECTROLYZER, "first_hydrogen", false, null, "electrolyzer"),
			pressure("centrifuge", 84, 82, ModBlocks.CENTRIFUGE, null, false, "centrifuge", "electrolyzer"),
			pressure("spun", 62, 62, ModItems.IRON_DUST, "ore_spun", false, null, "centrifuge"),
			pressure("balanced", 50, 38, ModBlocks.CENTRIFUGE, "balanced_spin", false, null, "spun"),
			pressure("jetpack", 110, 40, ModItems.JETPACK, null, false, "jetpack", "hydrogen"),
			pressure("flight", 110, 16, ModItems.JETPACK, "first_flight", true, null, "jetpack"),
			pressure("outfall", 162, 74, ModBlocks.OUTFALL, "first_release", false, "outfall", "hydrogen"),
			pressure("slam", 156, 34, Items.ZOMBIE_HEAD, "monster_slam", false, null, "jetpack"));

	private static Star pressure(String name, int x, int y, ItemLike icon, @Nullable String event, boolean goal, @Nullable String recipe, String... parents) {
		return new Star("pressure", name, x, y, icon.asItem(), event, goal, recipe, List.of(parents));
	}

	/** Together they draw a horseshoe magnet: the factory on the left arm, the glove on the right one. */
	static final List<Star> MAGNETISM = List.of(
			magnetism("magnet", 110, 128, ModItems.MAGNET, null, false, "magnet"),
			magnetism("rail", 78, 114, ModBlocks.MAGNETIC_RAIL, null, false, "magnetic_rail", "magnet"),
			magnetism("delivered", 58, 90, Items.RAW_IRON, "parcel_delivered", false, null, "rail"),
			magnetism("takes", 38, 104, ModItems.TUNING_WRENCH, "rail_takes", false, "tuning_wrench", "rail"),
			magnetism("sorter", 58, 60, ModBlocks.RESONANCE_SORTER, null, false, "resonance_sorter", "delivered"),
			magnetism("sorted", 58, 30, Items.AMETHYST_SHARD, "parcel_sorted", false, null, "sorter"),
			magnetism("tablet", 110, 92, ModItems.LINK_TABLET, null, false, "link_tablet", "magnet"),
			magnetism("remote", 110, 66, ModItems.LINK_TABLET, "remote_opened", false, null, "tablet"),
			magnetism("glove", 142, 114, ModItems.GRAVITY_GLOVE, null, false, "gravity_glove", "magnet"),
			magnetism("lifted", 162, 90, Items.CHEST, "block_lifted", false, null, "glove"),
			magnetism("thrown", 162, 60, ModItems.GRAVITY_GLOVE, "thing_hit", false, null, "lifted"),
			magnetism("creeper", 162, 30, Items.CREEPER_HEAD, "creeper_thrown", true, null, "thrown"));

	private static Star magnetism(String name, int x, int y, ItemLike icon, @Nullable String event, boolean goal, @Nullable String recipe, String... parents) {
		return new Star("magnetism", name, x, y, icon.asItem(), event, goal, recipe, List.of(parents));
	}

	/** Together they draw a ring of plasma around the sleeping star, and three flames that escape from it. */
	static final List<Star> PLASMA = List.of(
			plasma("glass", 109, 132, ModBlocks.CHAMBER_GLASS, null, false, "chamber_glass"),
			plasma("coil", 71, 116, ModBlocks.CONFINEMENT_COIL, null, false, "confinement_coil", "glass"),
			plasma("core", 54, 75, ModBlocks.PLASMA_CORE, null, false, "plasma_core", "coil"),
			plasma("port", 147, 116, ModBlocks.CHAMBER_PORT, null, false, "chamber_port", "glass"),
			plasma("cooling", 164, 75, ModBlocks.RADIATOR, null, false, "radiator", "port"),
			plasma("formed", 71, 34, ModBlocks.PLASMA_CORE, "chamber_built", false, null, "core"),
			plasma("lit", 109, 18, Items.BLAZE_POWDER, "plasma_lit", false, null, "formed"),
			plasma("helium", 109, 75, ModBlocks.PLASMA_CORE, "first_helium", true, null, "lit"),
			plasma("rescued", 147, 34, ModBlocks.WATER_JACKET, "plasma_rescued", false, "water_jacket", "lit", "cooling"),
			plasma("quadrupled", 46, 14, Items.IRON_INGOT, "ore_vaporized", false, null, "lit"),
			plasma("ampoule", 172, 14, ModItems.PLASMA_AMPOULE, null, false, "empty_ampoule", "lit"),
			plasma("lance", 196, 40, ModItems.PLASMA_LANCE, null, false, "plasma_lance", "ampoule"),
			plasma("cooked", 192, 100, Items.COOKED_BEEF, "cooked_kill", false, null, "lance"));

	private static Star plasma(String name, int x, int y, ItemLike icon, @Nullable String event, boolean goal, @Nullable String recipe, String... parents) {
		return new Star("plasma", name, x, y, icon.asItem(), event, goal, recipe, List.of(parents));
	}

	/** Together they draw the ring, and the star in its middle: the only goal that all the others look at. */
	static final List<Star> IGNITION = List.of(
			ignition("anchor", 109, 133, ModBlocks.STAR_ANCHOR, null, false, "star_anchor"),
			ignition("mast", 70, 120, ModBlocks.PYLON_MAST, null, false, "pylon_mast", "anchor"),
			ignition("head", 46, 94, ModBlocks.PYLON_HEAD, null, false, "pylon_head", "mast"),
			ignition("ring", 42, 60, ModBlocks.STAR_ANCHOR, "ring_built", false, null, "head"),
			ignition("ready", 64, 31, ModItems.PLASMA_AMPOULE, "anchor_ready", false, null, "ring"),
			ignition("lit", 109, 75, Items.FIRE_CHARGE, "star_lit", true, null, "ready"),
			ignition("fed", 109, 17, Items.COAL, "star_fed", false, null, "lit"),
			ignition("creeper", 154, 31, Items.CREEPER_HEAD, "creeper_swallowed", false, null, "fed"),
			ignition("lens", 176, 60, ModBlocks.STAR_LENS, null, false, "star_lens", "lit"),
			ignition("aimed", 172, 94, ModItems.TUNING_WRENCH, "lens_aimed", false, null, "lens"),
			ignition("rescued", 148, 120, ModItems.MAGNET, "star_rescued", false, null, "lit"),
			ignition("dwarf", 196, 18, Items.GLOWSTONE_DUST, "stage_yellow_dwarf", false, null, "creeper"));

	private static Star ignition(String name, int x, int y, ItemLike icon, @Nullable String event, boolean goal, @Nullable String recipe, String... parents) {
		return new Star("ignition", name, x, y, icon.asItem(), event, goal, recipe, List.of(parents));
	}

	/** Together they draw a bird with its wings open: the armour is its body, the giant and the pulsar carry it. */
	static final List<Star> STELLAR = List.of(
			stellar("drop", 109, 133, ModItems.STAR_AMPOULE, "drop_bottled", false, null),
			stellar("forge", 72, 120, ModBlocks.STAR_FORGE, null, false, "star_forge", "drop"),
			stellar("steel", 109, 104, ModItems.STAR_STEEL, "steel_forged", false, "star_steel", "forge"),
			stellar("suit", 109, 75, ModItems.STELLAR_CHESTPLATE, null, false, "stellar_chestplate", "steel"),
			stellar("sail", 109, 18, ModItems.SUIT_MODULES.get(SuitModule.SAIL), "sail_opened", true, "sail_module", "suit"),
			stellar("giant_seed", 40, 98, ModItems.SEEDS.get(StarSeed.GIANT), null, false, "giant_seed", "forge"),
			stellar("giant", 24, 62, Items.BLUE_ICE, "stage_blue_giant", false, null, "giant_seed"),
			stellar("harvest", 44, 26, ModItems.EMPTY_AMPOULE, "drop_harvested", false, null, "giant"),
			stellar("hammer", 146, 120, ModItems.ORBITAL_HAMMER, "hammer_struck", false, "orbital_hammer", "steel"),
			stellar("pulsar_seed", 178, 98, ModItems.SEEDS.get(StarSeed.PULSAR), null, false, "pulsar_seed", "hammer"),
			stellar("pulsar", 194, 62, Items.END_ROD, "stage_pulsar", false, null, "pulsar_seed"),
			stellar("chord", 174, 26, Items.NOTE_BLOCK, "chord", false, null, "pulsar"));

	private static Star stellar(String name, int x, int y, ItemLike icon, @Nullable String event, boolean goal, @Nullable String recipe, String... parents) {
		return new Star("stellar", name, x, y, icon.asItem(), event, goal, recipe, List.of(parents));
	}

	/** Together they draw a dome over the thing that it was built for. Not one of them asks for luck, only the last two ask to come back with some. */
	static final List<Star> CATACLYSM = List.of(
			cataclysm("feet", 37, 112, ModBlocks.DOME_CORE, "dome_feet", false, "dome_core"),
			cataclysm("dome", 51, 62, ModItems.DOME_RIB, "dome_whole", false, "dome_rib", "feet"),
			cataclysm("reserve", 87, 28, ModItems.DOME_CANNON, "dome_reserve", false, "dome_cannon", "dome"),
			cataclysm("chance", 131, 28, ModItems.SEEDS.get(StarSeed.IRON_HEART), "dome_chance", false, "iron_heart", "reserve"),
			cataclysm("bulge", 167, 62, ModItems.HELM, "bulge_pushed", false, "helm", "chance"),
			cataclysm("lock", 181, 112, Items.ENDER_PEARL, "hole_lock", false, null, "bulge"),
			cataclysm("tamed", 109, 75, Items.ENDER_EYE, "hole_tamed", true, null, "lock"));

	private static Star cataclysm(String name, int x, int y, ItemLike icon, String event, boolean goal, @Nullable String recipe, String... parents) {
		return new Star("cataclysm", name, x, y, icon.asItem(), event, goal, recipe, List.of(parents));
	}

	/** Together they draw an eye. The hole is its pupil, and it looks back. */
	static final List<Star> SINGULARITY = List.of(
			singularity("heart", 109, 128, ModItems.SEEDS.get(StarSeed.IRON_HEART), null, false, "iron_heart"),
			singularity("hole", 109, 75, Items.ENDER_EYE, "stage_black_hole", true, null, "heart"),
			singularity("fed", 66, 112, Items.ROTTEN_FLESH, "hole_fed", false, null, "heart"),
			singularity("exotic", 28, 75, ModItems.EXOTIC_MATTER, "exotic_forged", false, "exotic_matter", "fed"),
			singularity("gate", 66, 38, ModBlocks.GATE_CORE, "gate_built", false, "gate_core", "exotic"),
			singularity("crossed", 109, 22, ModItems.SPACE_THREAD, "gate_crossed", false, "space_thread", "gate"),
			singularity("freight", 152, 38, ModBlocks.MAGNETIC_RAIL, "gate_freight", false, null, "crossed"),
			singularity("plunge", 152, 112, Items.FEATHER, "hole_plunge", false, null, "heart"),
			singularity("kept", 190, 75, Items.CLOCK, "hole_kept", false, null, "plunge", "freight"));

	private static Star singularity(String name, int x, int y, ItemLike icon, @Nullable String event, boolean goal, @Nullable String recipe, String... parents) {
		return new Star("singularity", name, x, y, icon.asItem(), event, goal, recipe, List.of(parents));
	}

	/** Together they draw a jet. Not a tier: nobody is told about it, and nothing ever asks for it. */
	static final List<Star> QUASAR = List.of(
			quasar("lit", 109, 118, ModItems.HELM, "quasar_lit"),
			quasar("minute", 109, 78, ModItems.QUASAR_SHARD, "quasar_minute", "lit"),
			quasar("five", 109, 22, Items.NETHER_STAR, "quasar_five", "minute"));

	private static Star quasar(String name, int x, int y, ItemLike icon, String event, String... parents) {
		return new Star(WholeSky.SECRET, name, x, y, icon.asItem(), event, false, null, List.of(parents));
	}

	/** Every tier, in order. The first star of a tier follows the goal of the one before. */
	static List<List<Star>> tiers() {
		List<Star> spark = new ArrayList<>(List.of(ROOT));
		spark.addAll(SPARK);
		return List.of(spark, PRESSURE, MAGNETISM, PLASMA, IGNITION, STELLAR, CATACLYSM, SINGULARITY, QUASAR);
	}

	/** The stars whose page shows the plan of a multiblock, and its name. */
	static final java.util.Map<String, String> BLUEPRINTS = java.util.Map.of("plasma/formed", "plasma_chamber", "ignition/ring", "confinement_ring", "singularity/gate", "gate", "cataclysm/feet", DomeBlueprint.PLAN.id());

	private Stars() {
	}

	private static Star held(String name, int x, int y, ItemLike item, String recipe, String... parents) {
		return new Star("spark", name, x, y, item.asItem(), null, false, recipe, List.of(parents));
	}

	private static Star event(String name, int x, int y, ItemLike icon, String event, boolean goal, @Nullable String recipe, String... parents) {
		return new Star("spark", name, x, y, icon.asItem(), event, goal, recipe, List.of(parents));
	}
}

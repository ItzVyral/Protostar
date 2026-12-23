package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.machine.UpgradeType;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.StarSeed;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

/** The crafting recipes, written once: they feed both the game and the pages of the Observatory. */
final class Crafting {
	/** What a letter means: a tag if other mods may help, and the item drawn on the page. */
	record Key(@Nullable TagKey<Item> tag, Item shown) {
	}

	record Shaped(Item result, int count, List<String> pattern, Map<Character, Key> keys) {
	}

	private static final Map<Character, Key> KEYS = Map.ofEntries(
			entry('c', ConventionalItemTags.COPPER_INGOTS, Items.COPPER_INGOT),
			entry('i', ConventionalItemTags.IRON_INGOTS, Items.IRON_INGOT),
			entry('r', ConventionalItemTags.REDSTONE_DUSTS, Items.REDSTONE),
			entry('g', ConventionalItemTags.GLASS_BLOCKS, Items.GLASS),
			entry('s', null, Items.STONE),
			entry('f', null, Items.FLINT),
			entry('F', null, Items.FURNACE),
			entry('R', null, Items.REDSTONE_BLOCK),
			entry('M', null, ModBlocks.MACHINE_CASING),
			entry('o', null, ModItems.COPPER_COIL),
			entry('G', null, ModItems.GOLD_DUST),
			entry('L', null, Items.LAPIS_LAZULI),
			entry('w', ItemTags.WOOL, Items.WOOL.white()),
			entry('p', null, Items.PAPER),
			entry('P', null, Items.PISTON),
			entry('b', null, Items.BUCKET),
			entry('d', ConventionalItemTags.GOLD_INGOTS, Items.GOLD_INGOT),
			entry('l', null, Items.LEATHER),
			entry('z', null, Items.BLAZE_ROD),
			entry('T', null, ModBlocks.FLUID_TANK),
			entry('t', null, ModBlocks.FLUID_PIPE),
			entry('m', null, ModItems.MAGNET),
			entry('k', null, ModBlocks.MAGNETIC_RAIL),
			entry('A', ConventionalItemTags.AMETHYST_GEMS, Items.AMETHYST_SHARD),
			entry('E', ConventionalItemTags.ENDER_PEARLS, Items.ENDER_PEARL),
			entry('D', ConventionalItemTags.DIAMOND_GEMS, Items.DIAMOND),
			entry('q', ConventionalItemTags.QUARTZ_GEMS, Items.QUARTZ),
			entry('N', null, Items.NETHER_BRICKS),
			entry('S', null, Items.NETHERITE_SCRAP),
			entry('V', null, ModBlocks.CHAMBER_GLASS),
			entry('a', null, ModItems.PLASMA_AMPOULE),
			entry('C', null, ModBlocks.ENERGY_CABLE),
			entry('1', null, ModItems.STAR_STEEL),
			entry('2', ConventionalItemTags.STORAGE_BLOCKS_IRON, Items.IRON_BLOCK),
			entry('3', null, Items.NETHER_STAR),
			entry('x', null, ModItems.EXOTIC_MATTER),
			entry('5', null, ModBlocks.CONFINEMENT_COIL),
			entry('6', null, Items.ENDER_EYE),
			entry('7', null, ModBlocks.PYLON_MAST),
			entry('8', ConventionalItemTags.STRINGS, Items.STRING),
			entry('X', null, Items.END_CRYSTAL),
			entry('O', null, ModBlocks.PLASMA_CORE),
			entry('B', null, Items.DRAGON_BREATH),
			entry('e', null, Items.ECHO_SHARD),
			entry('9', null, Items.IRON_BARS),
			entry('n', ConventionalItemTags.NETHERITE_INGOTS, Items.NETHERITE_INGOT));

	static final Map<String, Shaped> SHAPED = new LinkedHashMap<>();

	static {
		shaped("machine_casing", ModBlocks.MACHINE_CASING, 1, "cic", "iri", "cic");
		shaped("copper_coil", ModItems.COPPER_COIL, 2, " c ", "cic", " c ");
		shaped("firebox_generator", ModBlocks.FIREBOX_GENERATOR, 1, " o ", "iMi", "iFi");
		shaped("roller_mill", ModBlocks.ROLLER_MILL, 1, "sfs", "iMi", "ror");
		shaped("coil_furnace", ModBlocks.COIL_FURNACE, 1, "ooo", "gMg", "rFr");
		shaped("energy_cable", ModBlocks.ENERGY_CABLE, 6, "gog");
		shaped("battery", ModBlocks.BATTERY, 1, "gog", "gRg", "iMi");
		shaped("fluid_tank", ModBlocks.FLUID_TANK, 1, "igi", "gMg", "igi");
		shaped("fluid_pipe", ModBlocks.FLUID_PIPE, 6, "igi");
		shaped("hose_pump", ModBlocks.HOSE_PUMP, 1, "iPi", "oMo", "rtr");
		shaped("electrolyzer", ModBlocks.ELECTROLYZER, 1, "ToT", "oMo", "rRr");
		shaped("centrifuge", ModBlocks.CENTRIFUGE, 1, "bib", "oMo", "dRd");
		shaped("outfall", ModBlocks.OUTFALL, 1, "9t9", "tMt", "9c9");
		shaped("jetpack", ModItems.JETPACK, 1, "TlT", "oMo", "z z");
		shaped("magnet", ModItems.MAGNET, 2, "r r", "i i", "oio");
		shaped("magnetic_rail", ModBlocks.MAGNETIC_RAIL, 8, "i i", "mrm", "i i");
		shaped("resonance_sorter", ModBlocks.RESONANCE_SORTER, 1, " A ", "mkm", " A ");
		shaped("link_tablet", ModItems.LINK_TABLET, 1, "igi", "mEm", "iri");
		shaped("gravity_glove", ModItems.GRAVITY_GLOVE, 1, "mDm", "lEl", "oMo");
		shaped("chamber_glass", ModBlocks.CHAMBER_GLASS, 4, "qgq", "gig", "qgq");
		shaped("confinement_coil", ModBlocks.CONFINEMENT_COIL, 2, "oNo", "mMm", "oNo");
		shaped("chamber_port", ModBlocks.CHAMBER_PORT, 2, " C ", "tMk", " C ");
		shaped("plasma_core", ModBlocks.PLASMA_CORE, 1, "mzm", "SMS", "mzm");
		shaped("radiator", ModBlocks.RADIATOR, 3, "cic", "cic", "cic");
		shaped("water_jacket", ModBlocks.WATER_JACKET, 2, "ctc", "gMg", "ctc");
		shaped("thermopile", ModBlocks.THERMOPILE, 2, "qzq", "oMo", "qdq");
		shaped("empty_ampoule", ModItems.EMPTY_AMPOULE, 2, " V ", "VmV", " i ");
		shaped("plasma_lance", ModItems.PLASMA_LANCE, 1, " mV", "oam", "Mo ");
		shaped("pylon_mast", ModBlocks.PYLON_MAST, 4, "iCi", "imi", "iCi");
		shaped("pylon_head", ModBlocks.PYLON_HEAD, 1, "VDV", "mMm", "AoA");
		shaped("star_anchor", ModBlocks.STAR_ANCHOR, 1, "aXa", "SMS", "mom");
		shaped("star_lens", ModBlocks.STAR_LENS, 2, "VAV", "dmd", "iMi");
		shaped("star_forge", ModBlocks.STAR_FORGE, 1, "mVm", "DSD", "MoM");
		shaped("giant_seed", ModItems.SEEDS.get(StarSeed.GIANT), 1, "aBa", "BXB", "aBa");
		shaped("pulsar_seed", ModItems.SEEDS.get(StarSeed.PULSAR), 1, "mem", "ene", "mem");
		shaped("iron_heart", ModItems.SEEDS.get(StarSeed.IRON_HEART), 1, "121", "232", "121");
		shaped("dome_core", ModBlocks.DOME_CORE, 1, "1X1", "VOV", "1M1");
		shaped("dome_socket", ModBlocks.DOME_SOCKET, 2, " A ", "5M5", " o ");
		shaped("dome_rib", ModItems.DOME_RIB, 1, "717", "5M5", " 1 ");
		shaped("dome_cannon", ModItems.DOME_CANNON, 1, " V ", "ADA", "V1 ");
		shaped("helm", ModItems.HELM, 1, "dmd", "m1m", "dmd");
		shaped("gate_core", ModBlocks.GATE_CORE, 1, "x5x", "161", "x5x");
		shaped("gate_claw", ModBlocks.GATE_CLAW, 4, "A A", "7m7", " 7 ");
		shaped("space_thread", ModItems.SPACE_THREAD, 1, "xEx", "E8E", "xEx");
		shaped("tuning_wrench", ModItems.TUNING_WRENCH, 1, " i ", " ci", "c  ");
		shaped("star_chart", ModItems.STAR_CHART, 1, "ccc", "ppp", "ccc");
		shaped("speed_module", ModItems.MODULES.get(UpgradeType.SPEED), 1, "rcr", "cGc", "rcr");
		shaped("efficiency_module", ModItems.MODULES.get(UpgradeType.EFFICIENCY), 1, "rcr", "cLc", "rcr");
		shaped("capacity_module", ModItems.MODULES.get(UpgradeType.CAPACITY), 1, "rcr", "cRc", "rcr");
		shaped("silence_module", ModItems.MODULES.get(UpgradeType.SILENCE), 1, "rcr", "cwc", "rcr");
	}

	private Crafting() {
	}

	private static Map.Entry<Character, Key> entry(char letter, @Nullable TagKey<Item> tag, ItemLike shown) {
		return Map.entry(letter, new Key(tag, shown.asItem()));
	}

	private static void shaped(String name, ItemLike result, int count, String... pattern) {
		SHAPED.put(name, new Shaped(result.asItem(), count, List.of(pattern), KEYS));
	}
}

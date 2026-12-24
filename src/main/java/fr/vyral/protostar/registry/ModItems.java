package fr.vyral.protostar.registry;

import fr.vyral.protostar.dome.DomePartItem;
import fr.vyral.protostar.dome.HelmItem;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.GravityGloveItem;
import fr.vyral.protostar.gadget.JetpackItem;
import fr.vyral.protostar.gadget.OrbitalHammerItem;
import fr.vyral.protostar.gadget.PlasmaLanceItem;
import fr.vyral.protostar.gadget.StellarArmorItem;
import fr.vyral.protostar.gadget.StellarSuit;
import fr.vyral.protostar.gadget.SuitModule;
import fr.vyral.protostar.gadget.SuitModuleItem;
import fr.vyral.protostar.item.MagnetItem;
import fr.vyral.protostar.item.ModuleItem;
import fr.vyral.protostar.item.StarChartItem;
import fr.vyral.protostar.item.TuningWrenchItem;
import fr.vyral.protostar.machine.UpgradeType;
import fr.vyral.protostar.remote.LinkTabletItem;
import fr.vyral.protostar.gate.SpaceThreadItem;
import fr.vyral.protostar.star.StarSeed;
import fr.vyral.protostar.star.StarSeedItem;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

public final class ModItems {
	private static final ArmorMaterial STELLAR = new ArmorMaterial(0, Map.of(ArmorType.HELMET, 3, ArmorType.CHESTPLATE, 8, ArmorType.LEGGINGS, 6, ArmorType.BOOTS, 3), 12, SoundEvents.ARMOR_EQUIP_NETHERITE, 2, 0,
			ModTags.STAR_STEEL, EquipmentAssets.NETHERITE);

	public static final Item STAR_CHART = register("star_chart", StarChartItem::new, new Item.Properties().stacksTo(1));
	public static final Item TUNING_WRENCH = register("tuning_wrench", TuningWrenchItem::new, new Item.Properties().stacksTo(1));
	public static final Item JETPACK = register("jetpack", JetpackItem::new, new Item.Properties().stacksTo(1).equippable(EquipmentSlot.CHEST));
	public static final Item LINK_TABLET = register("link_tablet", LinkTabletItem::new, new Item.Properties().stacksTo(1));
	public static final Item GRAVITY_GLOVE = register("gravity_glove", GravityGloveItem::new, new Item.Properties().stacksTo(1).component(DataComponents.USE_EFFECTS, new UseEffects(true, false, 0.9F)));
	public static final Item CONTAMINATED_WATER_BUCKET = register("contaminated_water_bucket", properties -> new BucketItem(ModFluids.CONTAMINATED_WATER, properties), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1));
	public static final Item MAGNET = register("magnet", MagnetItem::new, new Item.Properties());
	public static final Item COPPER_COIL = register("copper_coil", Item::new, new Item.Properties());
	public static final Item IRON_DUST = register("iron_dust", Item::new, new Item.Properties());
	public static final Item COPPER_DUST = register("copper_dust", Item::new, new Item.Properties());
	public static final Item GOLD_DUST = register("gold_dust", Item::new, new Item.Properties());
	public static final Item EMPTY_AMPOULE = register("empty_ampoule", Item::new, new Item.Properties());
	/** A spark of plasma, kept for later. */
	public static final Item PLASMA_AMPOULE = register("plasma_ampoule", Item::new, new Item.Properties().stacksTo(16));
	public static final Item PLASMA_LANCE = register("plasma_lance", PlasmaLanceItem::new, new Item.Properties().stacksTo(1).component(DataComponents.USE_EFFECTS, new UseEffects(true, false, 0.9F)));
	public static final Map<UpgradeType, Item> MODULES = new EnumMap<>(UpgradeType.class);

	static {
		for (UpgradeType type : UpgradeType.values()) {
			MODULES.put(type, register(type.id(), properties -> new ModuleItem(type, properties), new Item.Properties().stacksTo(16)));
		}
	}

	// The light of the stars
	/** A drop of a star, kept for good. */
	public static final Item STAR_AMPOULE = register("star_ampoule", MagnetItem::new, new Item.Properties().stacksTo(16).fireResistant());
	public static final Item STAR_STEEL = register("star_steel", MagnetItem::new, new Item.Properties().fireResistant());
	public static final Map<SuitModule, Item> SUIT_MODULES = new EnumMap<>(SuitModule.class);
	public static final Item STELLAR_HELMET = armor("stellar_helmet", ArmorType.HELMET, properties -> new StellarArmorItem(ArmorType.HELMET, properties));
	public static final Item STELLAR_CHESTPLATE = armor("stellar_chestplate", ArmorType.CHESTPLATE, StellarArmorItem.Chestplate::new);
	public static final Item STELLAR_LEGGINGS = armor("stellar_leggings", ArmorType.LEGGINGS, properties -> new StellarArmorItem(ArmorType.LEGGINGS, properties));
	public static final Item STELLAR_BOOTS = armor("stellar_boots", ArmorType.BOOTS, properties -> new StellarArmorItem(ArmorType.BOOTS, properties));
	public static final Item ORBITAL_HAMMER = register("orbital_hammer", OrbitalHammerItem::new, new Item.Properties().stacksTo(1).fireResistant().component(DataComponents.USE_EFFECTS, new UseEffects(true, false, 0.7F)));
	public static final Map<StarSeed, Item> SEEDS = new EnumMap<>(StarSeed.class);
	/** Ties two gates together. */
	public static final Item SPACE_THREAD = register("space_thread", SpaceThreadItem::new, new Item.Properties().stacksTo(16).fireResistant());
	/** Folded: each one unfolds from its socket into an arch of a hundred blocks, or into a cannon of seventeen. */
	public static final Item DOME_RIB = register("dome_rib", DomePartItem::new, new Item.Properties().stacksTo(16).fireResistant());
	public static final Item DOME_CANNON = register("dome_cannon", DomePartItem::new, new Item.Properties().stacksTo(16).fireResistant());
	public static final Item HELM = register("helm", HelmItem::new, new Item.Properties().stacksTo(1).component(DataComponents.USE_EFFECTS, new UseEffects(true, false, 0.7F)));
	/** Torn from the edge of a black hole. */
	public static final Item EXOTIC_MATTER = register("exotic_matter", MagnetItem::new, new Item.Properties().fireResistant());
	/** One for each minute that a quasar was held. Nothing else makes any. */
	public static final Item QUASAR_SHARD = register("quasar_shard", MagnetItem::new, new Item.Properties().fireResistant().component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true));

	static {
		for (SuitModule module : SuitModule.values()) {
			SUIT_MODULES.put(module, register(module.id(), properties -> new SuitModuleItem(module, properties), new Item.Properties().stacksTo(1).fireResistant()));
		}
		for (StarSeed seed : StarSeed.values()) {
			SEEDS.put(seed, register(seed.id(), properties -> new StarSeedItem(seed, properties), new Item.Properties().stacksTo(1).fireResistant()));
		}
	}

	private ModItems() {
	}

	public static void initialize() {
	}

	/** As strong as diamond, and it never wears out: there is no durability to repair. */
	private static Item armor(String name, ArmorType type, Function<Item.Properties, Item> factory) {
		ItemAttributeModifiers attributes = STELLAR.createAttributes(type);
		if (type == ArmorType.CHESTPLATE) {
			attributes = attributes.withModifierAdded(Attributes.MAX_ABSORPTION, new AttributeModifier(Protostar.id("stellar_shield"), StellarSuit.SHIELD, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.CHEST);
		}
		return register(name, factory, new Item.Properties().stacksTo(1).fireResistant().enchantable(12).attributes(attributes)
				.component(DataComponents.EQUIPPABLE, Equippable.builder(type.getSlot()).setEquipSound(SoundEvents.ARMOR_EQUIP_NETHERITE).build()));
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Protostar.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}

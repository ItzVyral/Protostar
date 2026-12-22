package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.GravityGloveItem;
import fr.vyral.protostar.gadget.JetpackItem;
import fr.vyral.protostar.gadget.PlasmaLanceItem;
import fr.vyral.protostar.item.MagnetItem;
import fr.vyral.protostar.item.ModuleItem;
import fr.vyral.protostar.item.StarChartItem;
import fr.vyral.protostar.item.TuningWrenchItem;
import fr.vyral.protostar.machine.UpgradeType;
import fr.vyral.protostar.remote.LinkTabletItem;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.UseEffects;

public final class ModItems {
	public static final Item STAR_CHART = register("star_chart", StarChartItem::new, new Item.Properties().stacksTo(1));
	public static final Item TUNING_WRENCH = register("tuning_wrench", TuningWrenchItem::new, new Item.Properties().stacksTo(1));
	public static final Item JETPACK = register("jetpack", JetpackItem::new, new Item.Properties().stacksTo(1).equippable(EquipmentSlot.CHEST));
	public static final Item LINK_TABLET = register("link_tablet", LinkTabletItem::new, new Item.Properties().stacksTo(1));
	public static final Item GRAVITY_GLOVE = register("gravity_glove", GravityGloveItem::new, new Item.Properties().stacksTo(1).component(DataComponents.USE_EFFECTS, new UseEffects(true, false, 0.9F)));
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

	private ModItems() {
	}

	public static void initialize() {
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Protostar.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}

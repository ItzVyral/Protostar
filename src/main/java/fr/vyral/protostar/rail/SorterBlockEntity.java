package fr.vyral.protostar.rail;

import fr.vyral.protostar.registry.ModBlockEntities;
import it.unimi.dsi.fastutil.objects.Reference2BooleanMap;
import it.unimi.dsi.fastutil.objects.Reference2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Like attracts like: without any setting, each chest around the sorter only receives what it already contains.
 * Examples can be given instead, and a whole family can answer to a single one.
 */
public final class SorterBlockEntity extends RailBlockEntity implements MenuProvider {
	public static final int SAMPLES = 5;

	/** What the crystal hears around it, for the interface. */
	record Resonance(int containers, int kinds) {
	}

	/** How long the sorter trusts what it has heard in a chest, in ticks. Reading a big chest for each parcel would be slow. */
	private static final int MEMORY = 20;

	/** What a side attracts, until the sorter listens again. The same items come by all the time: each answer is found once. */
	private record Taste(Set<Item> items, Set<ItemFamily> families, long until, Reference2BooleanMap<Item> answers) {
		private boolean includes(Item item) {
			return answers.computeIfAbsent(item, asked -> items.contains(asked) || !families.isEmpty() && families.contains(ItemFamily.of((Item) asked)));
		}
	}

	private final Taste[] tastes = new Taste[6];
	private final NonNullList<ItemStack> samples = NonNullList.withSize(SAMPLES, ItemStack.EMPTY);
	private boolean families;

	public SorterBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.RESONANCE_SORTER, pos, state);
	}

	public NonNullList<ItemStack> samples() {
		return samples;
	}

	public boolean families() {
		return families;
	}

	/** Only the kind of item counts, not what a box or a book holds: that could be too big to be sent to the players. */
	private static ItemStack image(ItemStack stack) {
		return stack.isEmpty() ? ItemStack.EMPTY : new ItemStack(stack.getItem());
	}

	/** An example is only an image: nothing is taken from the player. */
	public void setSample(int slot, ItemStack stack) {
		samples.set(slot, image(stack));
		changed();
	}

	public void setFamilies(boolean enabled) {
		families = enabled;
		changed();
	}

	private void changed() {
		Arrays.fill(tastes, null);
		setChanged();
		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	private boolean hasSamples() {
		return samples.stream().anyMatch(stack -> !stack.isEmpty());
	}

	/** The family that an item stands for, once and for all the comparisons that follow. */
	private @Nullable ItemFamily familyOf(Item item) {
		return families ? ItemFamily.of(item) : null;
	}

	private static boolean alike(Item example, Item item, @Nullable ItemFamily family) {
		return example == item || family != null && family.isThatOf(example);
	}

	private boolean matchesSample(Item item) {
		ItemFamily family = familyOf(item);
		for (ItemStack sample : samples) {
			if (!sample.isEmpty() && alike(sample.getItem(), item, family)) {
				return true;
			}
		}
		return false;
	}

	/** From memory, for the choice between many chests. {@link #accepts} has the last word when a parcel arrives. */
	@Override
	boolean seemsToAccept(ItemVariant variant, RailPort port, long clock) {
		Taste taste = tastes[port.side.ordinal()];
		if (taste == null || clock >= taste.until) {
			Storage<ItemVariant> container = port.storage();
			if (container == null) {
				return false;
			}
			tastes[port.side.ordinal()] = taste = listenTo(container, clock + MEMORY);
		}
		return taste.includes(variant.getItem());
	}

	private Taste listenTo(Storage<ItemVariant> container, long until) {
		Set<Item> items = new ReferenceOpenHashSet<>();
		Set<ItemFamily> known = EnumSet.noneOf(ItemFamily.class);
		if (hasSamples()) {
			samples.stream().filter(sample -> !sample.isEmpty()).forEach(sample -> items.add(sample.getItem()));
		} else {
			container.nonEmptyViews().forEach(view -> items.add(view.getResource().getItem()));
		}
		for (Item item : items) {
			ItemFamily family = familyOf(item);
			if (family != null) {
				known.add(family);
			}
		}
		return new Taste(items, known, until, new Reference2BooleanOpenHashMap<>());
	}

	/** A parcel was refused on arrival: what the sorter remembers of this side is out of date. */
	@Override
	void listenAgain(Direction side) {
		tastes[side.ordinal()] = null;
	}

	@Override
	public boolean accepts(ItemVariant variant, Storage<ItemVariant> container) {
		Item item = variant.getItem();
		if (hasSamples()) {
			return matchesSample(item);
		}
		ItemFamily family = familyOf(item);
		Item last = null;
		for (StorageView<ItemVariant> view : container.nonEmptyViews()) {
			Item known = view.getResource().getItem();
			if (known != last && alike(known, item, family)) {
				return true;
			}
			last = known;
		}
		return false;
	}

	@Override
	public boolean mayTake(ItemVariant item) {
		return !hasSamples() || matchesSample(item.getItem());
	}

	Resonance listen() {
		int containers = 0;
		Set<Item> kinds = new HashSet<>();
		for (Direction side : Direction.values()) {
			RailSide mode = side(side);
			if (level == null || mode != RailSide.DELIVER && mode != RailSide.TAKE) {
				continue;
			}
			Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, worldPosition.relative(side), side.getOpposite());
			if (storage != null) {
				containers++;
				for (StorageView<ItemVariant> view : storage.nonEmptyViews()) {
					kinds.add(view.getResource().getItem());
				}
			}
		}
		return new Resonance(containers, kinds.size());
	}

	@Override
	public Component getDisplayName() {
		return getBlockState().getBlock().getName();
	}

	@Override
	public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
		return new SorterMenu(containerId, inventory, this);
	}

	boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	// ---- Saving

	private void saveSamples(ValueOutput output) {
		output.store("samples", ItemStack.OPTIONAL_CODEC.listOf(), samples);
		output.putBoolean("families", families);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		saveSamples(output);
	}

	@Override
	protected void saveShown(ValueOutput output) {
		super.saveShown(output);
		saveSamples(output);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		samples.clear();
		input.read("samples", ItemStack.OPTIONAL_CODEC.listOf()).ifPresent(saved -> {
			for (int slot = 0; slot < Math.min(SAMPLES, saved.size()); slot++) {
				samples.set(slot, image(saved.get(slot)));
			}
		});
		families = input.getBooleanOr("families", false);
		Arrays.fill(tastes, null);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}

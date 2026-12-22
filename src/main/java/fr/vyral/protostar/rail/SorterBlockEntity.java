package fr.vyral.protostar.rail;

import fr.vyral.protostar.registry.ModBlockEntities;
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

/**
 * Like attracts like: without any setting, each chest around the sorter only receives what it already contains.
 * Examples can be given instead, and a whole family can answer to a single one.
 */
public final class SorterBlockEntity extends RailBlockEntity implements MenuProvider {
	public static final int SAMPLES = 5;

	/** What the crystal hears around it, for the interface. */
	record Resonance(int containers, int kinds) {
	}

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

	/** An example is only an image: nothing is taken from the player. */
	public void setSample(int slot, ItemStack stack) {
		samples.set(slot, stack.copyWithCount(1));
		changed();
	}

	public void setFamilies(boolean enabled) {
		families = enabled;
		changed();
	}

	private void changed() {
		setChanged();
		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	private boolean hasSamples() {
		return samples.stream().anyMatch(stack -> !stack.isEmpty());
	}

	private boolean alike(ItemStack example, Item item) {
		if (example.is(item)) {
			return true;
		}
		ItemFamily family = families ? ItemFamily.of(example) : null;
		return family != null && family == ItemFamily.of(new ItemStack(item));
	}

	private boolean matchesSample(Item item) {
		return samples.stream().anyMatch(sample -> !sample.isEmpty() && alike(sample, item));
	}

	@Override
	public boolean accepts(ItemVariant item, Storage<ItemVariant> container) {
		if (hasSamples()) {
			return matchesSample(item.getItem());
		}
		for (StorageView<ItemVariant> view : container.nonEmptyViews()) {
			if (alike(view.getResource().toStack(), item.getItem())) {
				return true;
			}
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
				samples.set(slot, saved.get(slot));
			}
		});
		families = input.getBooleanOr("families", false);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}

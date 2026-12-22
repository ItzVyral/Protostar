package fr.vyral.protostar.remote;

import fr.vyral.protostar.cable.CableNetworks;
import fr.vyral.protostar.machine.MachineAccess;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.pipe.PipeNetworks;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.rail.RailNetworks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Click a machine to link it, or a cable to link everything it feeds. Then see and set them all from afar. */
public final class LinkTabletItem extends Item {
	public static final int MAX_LINKS = 32;

	public LinkTabletItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		MachineBlockEntity machine = MachineAccess.at(level, pos);
		if (!(context.getPlayer() instanceof ServerPlayer player)) {
			return machine != null ? InteractionResult.SUCCESS : InteractionResult.PASS;
		}
		ItemStack tablet = context.getItemInHand();
		if (machine != null) {
			toggle(player, tablet, link(player.level(), machine.getBlockPos()));
			return InteractionResult.SUCCESS;
		}
		Cluster network = networkAt(player.level(), pos);
		if (network == null) {
			return InteractionResult.PASS;
		}
		int before = RemoteAccess.links(tablet).size();
		for (BlockPos touched : network.touched()) {
			MachineBlockEntity fed = MachineAccess.at(player.level(), touched);
			if (fed != null) {
				add(tablet, link(player.level(), fed.getBlockPos()));
			}
		}
		int added = RemoteAccess.links(tablet).size() - before;
		say(player, Component.translatable(added == 0 ? "message.protostar.tablet_nothing_new" : "message.protostar.tablet_network", added), added > 0);
		return InteractionResult.SUCCESS_SERVER;
	}

	private static @Nullable Cluster networkAt(ServerLevel level, BlockPos pos) {
		Cluster network = CableNetworks.of(level).networkAt(pos);
		if (network == null) {
			network = PipeNetworks.of(level).networkAt(pos);
		}
		return network == null ? RailNetworks.of(level).networkAt(pos) : network;
	}

	private static MachineLink link(ServerLevel level, BlockPos pos) {
		return new MachineLink(GlobalPos.of(level.dimension(), pos.immutable()), level.getBlockState(pos).getBlock());
	}

	private static void toggle(ServerPlayer player, ItemStack tablet, MachineLink link) {
		List<MachineLink> links = RemoteAccess.links(tablet);
		if (links.contains(link)) {
			tablet.set(ModComponents.MACHINE_LINKS, links.stream().filter(other -> !other.equals(link)).toList());
			say(player, Component.translatable("message.protostar.tablet_forgotten", link.block().getName()), false);
		} else if (add(tablet, link)) {
			say(player, Component.translatable("message.protostar.tablet_linked", link.block().getName()), true);
		} else {
			say(player, Component.translatable("message.protostar.tablet_full", MAX_LINKS), false);
		}
	}

	private static boolean add(ItemStack tablet, MachineLink link) {
		List<MachineLink> links = new ArrayList<>(RemoteAccess.links(tablet));
		// Another machine may stand where a former one was.
		links.removeIf(other -> other.place().equals(link.place()));
		if (links.size() >= MAX_LINKS) {
			return false;
		}
		links.add(link);
		tablet.set(ModComponents.MACHINE_LINKS, List.copyOf(links));
		return true;
	}

	private static void say(ServerPlayer player, Component message, boolean linked) {
		player.sendOverlayMessage(message);
		player.level().playSound(null, player.blockPosition(), ModSounds.TABLET, SoundSource.PLAYERS, 0.6F, linked ? 1.3F : 0.8F);
		if (linked) {
			ModCriteria.MACHINE_EVENT.trigger(player, "machine_linked");
		}
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			TabletMenu.open(serverPlayer);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable(getDescriptionId() + ".count", RemoteAccess.links(stack).size(), MAX_LINKS).withStyle(ChatFormatting.AQUA));
		for (String line : new String[] {"link", "network", "open"}) {
			lines.accept(Component.translatable(getDescriptionId() + ".tooltip." + line).withStyle(ChatFormatting.GRAY));
		}
	}
}

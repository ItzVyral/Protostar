package fr.vyral.protostar.gadget;

import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.registry.ModSounds;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import team.reborn.energy.api.EnergyStorage;

/** Fills a gadget from a battery or a generator, in one click. */
public final class GloveCharging {
	private GloveCharging() {
	}

	/** Returns the energy that went from the machine to the item in hand. */
	public static long charge(ServerPlayer player, InteractionHand hand, MachineBlockEntity machine) {
		EnergyStorage item = ContainerItemContext.ofPlayerHand(player, hand).find(EnergyStorage.ITEM);
		if (item == null) {
			return 0;
		}
		long total = 0;
		for (MachineBlockEntity source : machine.sharing()) {
			while (source.energy().amount() > 0) {
				long moved;
				try (Transaction transaction = Transaction.openOuter()) {
					moved = item.insert(source.energy().amount(), transaction);
					transaction.commit();
				}
				if (moved == 0) {
					break;
				}
				source.energy().consume(moved);
				total += moved;
			}
		}
		if (total > 0) {
			player.level().playSound(null, player.blockPosition(), ModSounds.CHARGE, SoundSource.PLAYERS, 0.8F, 1);
		}
		player.sendOverlayMessage(Component.translatable(item.getAmount() == item.getCapacity() ? "message.protostar.charge_full" : "message.protostar.charge",
				Math.round(100F * item.getAmount() / item.getCapacity())));
		return total;
	}
}

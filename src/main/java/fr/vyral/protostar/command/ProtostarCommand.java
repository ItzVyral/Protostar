package fr.vyral.protostar.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.machine.MachineBlockEntity;
import java.util.Collection;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Shortcuts for testing, reserved to operators: fill a machine, or light and put out the stars of a tier. */
public final class ProtostarCommand {
	private static final SimpleCommandExceptionType NOT_A_MACHINE = new SimpleCommandExceptionType(Component.translatable("commands.protostar.not_a_machine"));
	private static final String[] TIERS = {"spark", "pressure", "magnetism", "plasma"};

	private ProtostarCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("protostar")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal("energy").then(Commands.argument("pos", BlockPosArgument.blockPos())
						.then(Commands.argument("percent", IntegerArgument.integer(0, 100)).executes(ProtostarCommand::setEnergy))))
				.then(Commands.literal("tier").then(Commands.argument("tier", IntegerArgument.integer(0, TIERS.length)).executes(ProtostarCommand::setTier)))));
	}

	private static int setEnergy(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		if (!(context.getSource().getLevel().getBlockEntity(BlockPosArgument.getLoadedBlockPos(context, "pos")) instanceof MachineBlockEntity machine)) {
			throw NOT_A_MACHINE.create();
		}
		machine.energy().setAmount(machine.energy().capacity() * IntegerArgument.getInteger(context, "percent") / 100);
		machine.setChanged();
		context.getSource().sendSuccess(() -> Component.translatable("commands.protostar.energy", machine.energy().amount()), true);
		return Command.SINGLE_SUCCESS;
	}

	/** Lights every star up to a tier for the player, and puts out the others. */
	private static int setTier(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		int tier = IntegerArgument.getInteger(context, "tier");
		Collection<AdvancementHolder> stars = context.getSource().getServer().getAdvancements().getAllAdvancements();
		for (AdvancementHolder star : stars) {
			if (!star.id().getNamespace().equals(Protostar.MOD_ID) || star.id().getPath().startsWith("recipes/")) {
				continue;
			}
			boolean lit = false;
			for (int index = 0; index < tier; index++) {
				lit |= star.id().getPath().startsWith(TIERS[index] + "/");
			}
			AdvancementProgress progress = player.getAdvancements().getOrStartProgress(star);
			if (lit) {
				for (String criterion : progress.getRemainingCriteria()) {
					player.getAdvancements().award(star, criterion);
				}
			} else {
				for (String criterion : progress.getCompletedCriteria()) {
					player.getAdvancements().revoke(star, criterion);
				}
			}
		}
		context.getSource().sendSuccess(() -> Component.translatable("commands.protostar.tier", tier), true);
		return Command.SINGLE_SUCCESS;
	}
}

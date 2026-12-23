package fr.vyral.protostar.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.machine.MachineAccess;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.plasma.HeatBalance;
import fr.vyral.protostar.progress.WholeSky;
import java.util.Collection;
import java.util.List;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Shortcuts for testing, reserved to operators: fill a machine, or light and put out the stars of a tier. */
public final class ProtostarCommand {
	private static final SimpleCommandExceptionType NOT_A_MACHINE = new SimpleCommandExceptionType(Component.translatable("commands.protostar.not_a_machine"));
	private static final SimpleCommandExceptionType NOT_A_CHAMBER = new SimpleCommandExceptionType(Component.translatable("commands.protostar.not_a_chamber"));
	private static final List<String> TIERS = WholeSky.TIERS;

	private ProtostarCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("protostar")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal("energy").then(Commands.argument("pos", BlockPosArgument.blockPos())
						.then(Commands.argument("percent", IntegerArgument.integer(0, 100)).executes(ProtostarCommand::setEnergy))))
				.then(Commands.literal("heat").then(Commands.argument("pos", BlockPosArgument.blockPos())
						.then(Commands.argument("kelvin", IntegerArgument.integer((int) HeatBalance.COLD, (int) HeatBalance.HOTTEST)).executes(ProtostarCommand::setHeat))))
				.then(Commands.literal("accident").then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ProtostarCommand::startAccident)))
				.then(StarCommand.create())
				.then(GateCommand.create())
				.then(DomeCommand.create())
				.then(ApheliaCommand.create())
				.then(Commands.literal("sky").executes(ProtostarCommand::showSky))
				.then(Commands.literal("tier").then(Commands.argument("tier", IntegerArgument.integer(0, TIERS.size())).executes(ProtostarCommand::setTier)))));
	}

	private static int setEnergy(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		if (!(context.getSource().getLevel().getBlockEntity(BlockPosArgument.getLoadedBlockPos(context, "pos")) instanceof MachineBlockEntity machine)) {
			throw NOT_A_MACHINE.create();
		}
		long total = 0;
		// A battery fills those that it is joined to.
		for (MachineBlockEntity one : machine.sharing()) {
			one.energy().setAmount(one.energy().capacity() * IntegerArgument.getInteger(context, "percent") / 100);
			one.setChanged();
			total += one.energy().amount();
		}
		long given = total;
		context.getSource().sendSuccess(() -> Component.translatable("commands.protostar.energy", given), true);
		return Command.SINGLE_SUCCESS;
	}

	private static PlasmaChamberBlockEntity chamber(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
		if (MachineAccess.at(context.getSource().getLevel(), pos) instanceof PlasmaChamberBlockEntity chamber && chamber.isWhole()) {
			return chamber;
		}
		throw NOT_A_CHAMBER.create();
	}

	private static int setHeat(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		int kelvin = IntegerArgument.getInteger(context, "kelvin");
		chamber(context).setKelvin(kelvin);
		context.getSource().sendSuccess(() -> Component.translatable("commands.protostar.heat", kelvin), true);
		return Command.SINGLE_SUCCESS;
	}

	/** Pushes a chamber into the red, with the whole minute of warning. */
	private static int startAccident(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		PlasmaChamberBlockEntity chamber = chamber(context);
		chamber.setKelvin(HeatBalance.HOTTEST);
		chamber.setLever(HeatBalance.NOTCHES);
		context.getSource().sendSuccess(() -> Component.translatable("commands.protostar.accident"), true);
		return Command.SINGLE_SUCCESS;
	}

	/** Lights every star up to a tier for the player, and puts out the others. */
	/** The last show, for whoever asks. */
	private static int showSky(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		WholeSky.start(context.getSource().getPlayerOrException());
		context.getSource().sendSuccess(() -> Component.translatable("commands.protostar.sky"), true);
		return Command.SINGLE_SUCCESS;
	}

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
				lit |= star.id().getPath().startsWith(TIERS.get(index) + "/");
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

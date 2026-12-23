package fr.vyral.protostar.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import fr.vyral.protostar.hole.Aphelia;
import fr.vyral.protostar.hole.WhiteHoles;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** For the operators: where Aphélie is, and a white hole that gives back a piece of the world. */
final class ApheliaCommand {
	private static final SimpleCommandExceptionType TOO_BIG = new SimpleCommandExceptionType(Component.translatable("commands.protostar.aphelia_too_big"));

	private ApheliaCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> create() {
		return Commands.literal("aphelia").executes(ApheliaCommand::where).then(Commands.literal("swallow")
				.then(Commands.argument("from", BlockPosArgument.blockPos()).then(Commands.argument("to", BlockPosArgument.blockPos()).executes(ApheliaCommand::swallow))));
	}

	private static int where(CommandContext<CommandSourceStack> context) {
		BlockPos middle = Aphelia.of(context.getSource().getServer()).settle(context.getSource().getServer());
		WhiteHoles.tell(context.getSource().getServer(), context.getSource().getServer().getPlayerList().getPlayers());
		context.getSource().sendSuccess(() -> Component.translatable("commands.protostar.aphelia", middle.getX(), middle.getY(), middle.getZ()), true);
		return Command.SINGLE_SUCCESS;
	}

	private static int swallow(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		BlockPos from = BlockPosArgument.getLoadedBlockPos(context, "from");
		BlockPos to = BlockPosArgument.getLoadedBlockPos(context, "to");
		long eaten = WhiteHoles.swallow(context.getSource().getLevel(), from, to);
		if (eaten < 0) {
			throw TOO_BIG.create();
		}
		context.getSource().sendSuccess(() -> Component.translatable("commands.protostar.aphelia_open", eaten), true);
		return Command.SINGLE_SUCCESS;
	}
}

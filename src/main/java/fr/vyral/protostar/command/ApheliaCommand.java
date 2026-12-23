package fr.vyral.protostar.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.aphelia.DebrisRain;
import fr.vyral.protostar.aphelia.Rift;
import fr.vyral.protostar.hole.WhiteHoles;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;

/** For the operators: a trip to Aphélie or to its Rift, a piece of it that falls, and a white hole that gives back a piece of the world. */
final class ApheliaCommand {
	private static final SimpleCommandExceptionType TOO_BIG = new SimpleCommandExceptionType(Component.translatable("commands.protostar.aphelia_too_big"));

	private static final SimpleCommandExceptionType MISSING = new SimpleCommandExceptionType(Component.translatable("commands.protostar.aphelia_missing"));

	private ApheliaCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> create() {
		return Commands.literal("aphelia").executes(context -> visit(context, false)).then(Commands.literal("rift").executes(context -> visit(context, true))).then(Commands.literal("debris").executes(ApheliaCommand::debris)).then(Commands.literal("swallow")
				.then(Commands.argument("from", BlockPosArgument.blockPos()).then(Commands.argument("to", BlockPosArgument.blockPos()).executes(ApheliaCommand::swallow))));
	}

	private static ServerLevel world(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerLevel level = Aphelion.level(context.getSource().getServer());
		if (level == null) {
			throw MISSING.create();
		}
		return level;
	}

	private static int visit(CommandContext<CommandSourceStack> context, boolean rift) throws CommandSyntaxException {
		ServerLevel level = world(context);
		Vec3 way = Vec3.atBottomCenterOf(Rift.foot(level));
		Vec3 place = rift ? way.add(way.multiply(-1, 0, -1).normalize().scale(24)) : Vec3.atBottomCenterOf(Aphelion.MIDDLE.above(2));
		float turn = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		context.getSource().getPlayerOrException().teleport(new TeleportTransition(level, place, Vec3.ZERO, turn, rift ? -20 : 0, TeleportTransition.DO_NOTHING));
		return Command.SINGLE_SUCCESS;
	}

	private static int debris(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		return DebrisRain.drop(world(context), context.getSource().getPosition()) == null ? 0 : Command.SINGLE_SUCCESS;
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

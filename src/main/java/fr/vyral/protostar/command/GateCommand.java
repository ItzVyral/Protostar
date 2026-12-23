package fr.vyral.protostar.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import fr.vyral.protostar.gate.GateBlueprint;
import fr.vyral.protostar.gate.GateCoreBlockEntity;
import fr.vyral.protostar.gate.GateIndex;
import fr.vyral.protostar.multiblock.Blueprint;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** For the operators: a whole gate at once, and the thread between two of them. */
public final class GateCommand {
	private static final SimpleCommandExceptionType NOT_A_GATE = new SimpleCommandExceptionType(Component.translatable("commands.protostar.not_a_gate"));
	private static final SimpleCommandExceptionType TIED = new SimpleCommandExceptionType(Component.translatable("message.protostar.gate_tied"));

	private GateCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> create() {
		return Commands.literal("gate").then(Commands.argument("pos", BlockPosArgument.blockPos())
				.then(Commands.literal("build").executes(context -> {
					build(context.getSource().getLevel(), BlockPosArgument.getLoadedBlockPos(context, "pos"));
					return done(context, "commands.protostar.gate_build");
				}))
				.then(Commands.literal("tie").then(Commands.argument("other", BlockPosArgument.blockPos()).executes(context -> tie(context, context.getSource().getLevel()))
						.then(Commands.argument("dimension", DimensionArgument.dimension()).executes(context -> tie(context, DimensionArgument.getDimension(context, "dimension")))))));
	}

	private static int done(CommandContext<CommandSourceStack> context, String message) {
		context.getSource().sendSuccess(() -> Component.translatable(message), true);
		return Command.SINGLE_SUCCESS;
	}

	private static int tie(CommandContext<CommandSourceStack> context, ServerLevel there) throws CommandSyntaxException {
		BlockPos one = BlockPosArgument.getLoadedBlockPos(context, "pos");
		BlockPos other = BlockPosArgument.getBlockPos(context, "other");
		if (!(context.getSource().getLevel().getBlockEntity(one) instanceof GateCoreBlockEntity first) || !(there.getBlockEntity(other) instanceof GateCoreBlockEntity second) || first.id() == null || second.id() == null) {
			throw NOT_A_GATE.create();
		}
		if (!GateIndex.of(there.getServer()).tie(first.id(), second.id())) {
			throw TIED.create();
		}
		return done(context, "commands.protostar.gate_tie");
	}

	/** Everything in its place, and full of energy. What stood there is replaced. */
	public static @Nullable GateCoreBlockEntity build(ServerLevel level, BlockPos core) {
		for (Blueprint.Cell cell : GateBlueprint.PLAN.cells()) {
			level.setBlock(core.offset(cell.offset()), cell.part().options().isEmpty() ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : cell.part().options().getFirst().defaultBlockState(), Block.UPDATE_ALL);
		}
		GateCoreBlockEntity gate = level.getBlockEntity(core) instanceof GateCoreBlockEntity found ? found : null;
		if (gate != null) {
			gate.energy().setAmount(gate.energy().capacity());
			gate.setChanged();
		}
		return gate;
	}
}

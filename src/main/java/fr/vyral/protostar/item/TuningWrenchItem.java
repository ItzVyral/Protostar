package fr.vyral.protostar.item;

import fr.vyral.protostar.gate.GateCoreBlockEntity;
import fr.vyral.protostar.machine.BankBlock;
import fr.vyral.protostar.machine.ElectrolyzerBlockEntity;
import fr.vyral.protostar.machine.FaceLayout;
import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.MachineAccess;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.machine.StarLensBlockEntity;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.rail.RailBlock;
import fr.vyral.protostar.rail.RailBlockEntity;
import fr.vyral.protostar.rail.RailSide;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** Click a side to change it. Sneak and click to copy all the sides of a machine, then to paste them on others. */
public final class TuningWrenchItem extends Item {
	public TuningWrenchItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		if (level.getBlockEntity(context.getClickedPos()) instanceof RailBlockEntity rail) {
			return tuneRail(context, rail);
		}
		MachineBlockEntity machine = MachineAccess.at(level, context.getClickedPos());
		if (machine == null) {
			return InteractionResult.PASS;
		}
		if (!(context.getPlayer() instanceof ServerPlayer player)) {
			return InteractionResult.SUCCESS;
		}
		if (!player.level().mayInteract(player, machine.getBlockPos())) {
			// The wall may stand outside of a protected place, and its machine inside.
			player.sendOverlayMessage(Component.translatable("message.protostar.glove_protected"));
			return InteractionResult.SUCCESS;
		}
		if (machine instanceof ElectrolyzerBlockEntity electrolyzer && electrolyzer.isChoked()) {
			repair(player, electrolyzer);
			return InteractionResult.SUCCESS;
		}
		ItemStack wrench = context.getItemInHand();
		if (aimLens(player, wrench, context.getClickedPos(), machine)) {
			return InteractionResult.SUCCESS;
		}
		if (player.isShiftKeyDown() && machine instanceof GateCoreBlockEntity gate && gate.cut(player.level())) {
			player.getInventory().placeItemBackInInventory(new ItemStack(ModItems.SPACE_THREAD), Prediction.SERVER_ONLY);
			player.sendOverlayMessage(Component.translatable("message.protostar.gate_cut"));
			return InteractionResult.SUCCESS;
		}
		if (!player.isShiftKeyDown() && tuneLink(context, player, machine)) {
			return InteractionResult.SUCCESS;
		}
		if (player.isShiftKeyDown()) {
			FaceLayout copied = wrench.get(ModComponents.COPIED_FACES);
			if (copied == null) {
				wrench.set(ModComponents.COPIED_FACES, machine.faces());
				player.sendOverlayMessage(Component.translatable("message.protostar.sides_copied"));
			} else {
				machine.setFaces(copied);
				player.sendOverlayMessage(Component.translatable("message.protostar.sides_pasted"));
				ModCriteria.MACHINE_EVENT.trigger(player, "side_tuned");
			}
		} else {
			RelativeSide side = RelativeSide.of(machine.getBlockState().getValue(MachineBlock.FACING), context.getClickedFace());
			FaceMode next = machine.kind().nextMode(machine.faces().get(side), false);
			machine.setFaces(machine.faces().with(side, next));
			player.sendOverlayMessage(describe(side, next));
			ModCriteria.MACHINE_EVENT.trigger(player, "side_tuned");
		}
		level.playSound(null, context.getClickedPos(), ModSounds.WRENCH, SoundSource.BLOCKS, 0.7F, 0.9F + level.getRandom().nextFloat() * 0.2F);
		return InteractionResult.SUCCESS;
	}

	/** Near the edge of a tank or a battery, the wrench ties it to the neighbour behind that edge, or keeps them apart. */
	private static boolean tuneLink(UseOnContext context, ServerPlayer player, MachineBlockEntity machine) {
		ServerLevel level = player.level();
		if (!(machine.getBlockState().getBlock() instanceof BankBlock)) {
			return false;
		}
		Direction side = BankBlock.pointedSide(level, machine.getBlockPos(), new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), false));
		if (!(level.getBlockEntity(machine.getBlockPos().relative(side)) instanceof MachineBlockEntity beside) || beside.kind() != machine.kind()) {
			return false;
		}
		if (!level.mayInteract(player, beside.getBlockPos())) {
			player.sendOverlayMessage(Component.translatable("message.protostar.glove_protected"));
			return true;
		}
		boolean apart = machine.face(side) != FaceMode.OPEN || beside.face(side.getOpposite()) != FaceMode.OPEN;
		boolean mixed = !machine.mayShareWith(beside);
		open(machine, side, apart);
		open(beside, side.getOpposite(), apart);
		player.sendOverlayMessage(Component.translatable(!apart ? "message.protostar.bank_apart" : mixed ? "message.protostar.bank_mixed" : "message.protostar.bank_joined"));
		level.playSound(null, machine.getBlockPos(), apart && !mixed ? ModSounds.BANK_JOINED : ModSounds.BANK_LEFT, SoundSource.BLOCKS, 0.8F, 1);
		ModCriteria.MACHINE_EVENT.trigger(player, "side_tuned");
		return true;
	}

	private static void open(MachineBlockEntity machine, Direction side, boolean open) {
		RelativeSide own = RelativeSide.of(machine.getBlockState().getValue(MachineBlock.FACING), side);
		machine.setFaces(machine.faces().with(own, open ? FaceMode.OPEN : FaceMode.CLOSED));
		if (open) {
			machine.meetAgain();
		}
	}

	/** Two copper ingots from the pockets of the player, and a choked electrolyzer breathes again. */
	private static void repair(ServerPlayer player, ElectrolyzerBlockEntity electrolyzer) {
		if (!player.hasInfiniteMaterials()) {
			if (player.getInventory().countItem(Items.COPPER_INGOT) < ElectrolyzerBlockEntity.REPAIR) {
				player.sendOverlayMessage(Component.translatable("message.protostar.repair_needs", ElectrolyzerBlockEntity.REPAIR));
				return;
			}
			ContainerHelper.clearOrCountMatchingItems(player.getInventory(), stack -> stack.is(Items.COPPER_INGOT), ElectrolyzerBlockEntity.REPAIR, false);
			player.containerMenu.broadcastChanges();
		}
		electrolyzer.repair();
		player.sendOverlayMessage(Component.translatable("message.protostar.repaired"));
		player.level().playSound(null, electrolyzer.getBlockPos(), ModSounds.WRENCH, SoundSource.BLOCKS, 1, 0.7F);
	}

	/** A click on a lens takes it in charge, and the next click says what it must shine on. The same lens again lets go of its target. */
	private static boolean aimLens(ServerPlayer player, ItemStack wrench, BlockPos clicked, MachineBlockEntity machine) {
		ServerLevel level = player.level();
		BlockPos aimed = wrench.get(ModComponents.AIMED_LENS);
		if (aimed == null) {
			if (player.isShiftKeyDown() || !(machine instanceof StarLensBlockEntity)) {
				return false;
			}
			wrench.set(ModComponents.AIMED_LENS, clicked.immutable());
			player.sendOverlayMessage(Component.translatable("message.protostar.lens_chosen"));
		} else {
			wrench.remove(ModComponents.AIMED_LENS);
			BlockPos target = machine instanceof StarLensBlockEntity || machine instanceof StarAnchorBlockEntity ? machine.getBlockPos() : clicked;
			player.sendOverlayMessage(aim(level, player, aimed, target.immutable()));
		}
		level.playSound(null, clicked, ModSounds.WRENCH, SoundSource.BLOCKS, 0.7F, 1.2F);
		return true;
	}

	private static Component aim(ServerLevel level, ServerPlayer player, BlockPos aimed, BlockPos target) {
		if (!aimed.closerThan(target, StarLensBlockEntity.BEAM_RANGE)) {
			return Component.translatable("message.protostar.lens_far", (int) StarLensBlockEntity.BEAM_RANGE);
		}
		if (!level.isLoaded(aimed) || !(level.getBlockEntity(aimed) instanceof StarLensBlockEntity lens)) {
			return Component.translatable("message.protostar.lens_gone");
		}
		if (!level.mayInteract(player, aimed) || !level.mayInteract(player, target)) {
			return Component.translatable("message.protostar.glove_protected");
		}
		if (aimed.equals(target)) {
			lens.aimAt(null);
			return Component.translatable("message.protostar.lens_released");
		}
		if (!StarLensBlockEntity.canFeed(level, target)) {
			return Component.translatable("message.protostar.lens_useless");
		}
		lens.aimAt(target);
		ModCriteria.MACHINE_EVENT.trigger(player, "lens_aimed");
		return Component.translatable(StarLensBlockEntity.sees(level, aimed, target) ? "message.protostar.lens_aimed" : "message.protostar.lens_hidden");
	}

	/** Points at one end of a rail to change what it does there. */
	private static InteractionResult tuneRail(UseOnContext context, RailBlockEntity rail) {
		if (!(context.getPlayer() instanceof ServerPlayer player)) {
			return InteractionResult.SUCCESS;
		}
		Direction side = RailBlock.pointedSide(rail.getBlockState(), rail.getBlockPos(), context.getClickLocation(), context.getClickedFace());
		if (!player.level().mayInteract(player, rail.getBlockPos().relative(side))) {
			// What is behind this side may belong to someone, even when the rail does not.
			player.sendOverlayMessage(Component.translatable("message.protostar.glove_protected"));
			return InteractionResult.SUCCESS;
		}
		RailSide now = RailBlock.tune(player.level(), rail.getBlockPos(), side);
		if (now == null) {
			player.sendOverlayMessage(Component.translatable("message.protostar.rail_nothing"));
			return InteractionResult.SUCCESS;
		}
		player.sendOverlayMessage(Component.translatable("message.protostar.rail_side", Component.translatable(now.translationKey()).withColor(now == RailSide.NONE ? 0x8FA3BD : now == RailSide.LINK ? 0xA58BFF : now.asFaceMode().color() & 0xFFFFFF)));
		if (now == RailSide.TAKE) {
			ModCriteria.MACHINE_EVENT.trigger(player, "rail_takes");
		}
		player.level().playSound(null, rail.getBlockPos(), ModSounds.WRENCH, SoundSource.BLOCKS, 0.7F, 1.1F);
		return InteractionResult.SUCCESS;
	}

	public static MutableComponent describe(RelativeSide side, FaceMode mode) {
		return Component.translatable("message.protostar.side", Component.translatable(side.translationKey()),
				Component.translatable(mode.translationKey()).withColor(mode.color() & 0xFFFFFF));
	}

	/** Sneaking and clicking in the air forgets the copied sides. */
	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack wrench = player.getItemInHand(hand);
		if (player.isShiftKeyDown() && wrench.has(ModComponents.AIMED_LENS)) {
			wrench.remove(ModComponents.AIMED_LENS);
			if (player instanceof ServerPlayer serverPlayer) {
				serverPlayer.sendOverlayMessage(Component.translatable("message.protostar.lens_forgotten"));
			}
			return InteractionResult.SUCCESS;
		}
		if (!player.isShiftKeyDown() || !wrench.has(ModComponents.COPIED_FACES)) {
			return InteractionResult.PASS;
		}
		wrench.remove(ModComponents.COPIED_FACES);
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.sendOverlayMessage(Component.translatable("message.protostar.sides_forgotten"));
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return stack.has(ModComponents.COPIED_FACES) || stack.has(ModComponents.AIMED_LENS) || super.isFoil(stack);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable(getDescriptionId() + (stack.has(ModComponents.COPIED_FACES) ? ".tooltip.paste" : ".tooltip.copy")).withStyle(ChatFormatting.GRAY));
	}
}

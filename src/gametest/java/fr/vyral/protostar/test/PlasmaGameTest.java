package fr.vyral.protostar.test;

import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.machine.FaceLayout;
import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.PartPlacer;
import fr.vyral.protostar.plasma.ChamberBlueprint;
import fr.vyral.protostar.plasma.ChamberPortBlock;
import fr.vyral.protostar.plasma.HeatBalance;
import fr.vyral.protostar.plasma.HeatBalance.Load;
import fr.vyral.protostar.plasma.PlasmaCoreBlock;
import fr.vyral.protostar.rail.RailBlock;
import fr.vyral.protostar.rail.RailSide;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModRecipes;
import fr.vyral.protostar.remote.RemoteAccess;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import team.reborn.energy.api.EnergyStorage;

/** The plasma chamber: its walls, its heat, its dangers, and everything it must never lose. */
public class PlasmaGameTest {
	private static final BlockPos CORE = new BlockPos(3, 2, 3);
	private static final float COLD = HeatBalance.COLD;

	private static PlasmaChamberBlockEntity chamber(GameTestHelper helper, Block... crown) {
		PlasmaChamberBlockEntity chamber = ChamberKit.build(helper.getLevel(), helper.absolutePos(CORE), crown);
		ChamberKit.fill(chamber);
		return chamber;
	}

	private static float settle(float from, int notch, int radiators, int jackets, int thermopiles, float... ores) {
		return HeatBalance.settle(from, new Load(notch, 1, radiators, jackets, thermopiles, 1, ores));
	}

	private static void between(GameTestHelper helper, float low, float value, float high, String what) {
		helper.assertTrue(value >= low && value <= high, what + ": " + value + " should be between " + low + " and " + high);
	}

	// ---- Heat

	private static final float[] FOUR_ORES = {7_000, 7_000, 7_000, 7_000};

	/** The table of the choices, as promised to the players. */
	@GameTest
	public void everyCrownKeepsItsPromise(GameTestHelper helper) {
		between(helper, 7_000, settle(COLD, 1, 0, 0, 0), 7_800, "no cooling, notch 1");
		between(helper, 7_000, settle(HeatBalance.HOTTEST, 1, 0, 0, 0), 7_800, "no cooling, notch 1, coming back from the hottest");
		helper.assertTrue(settle(COLD, 2, 0, 0, 0) > HeatBalance.LIMIT, "notch 2 without cooling nor ore must run away");
		between(helper, 8_900, settle(COLD, 2, 0, 0, 0, FOUR_ORES), 9_200, "no cooling, notch 2, fed");
		between(helper, 8_800, settle(COLD, 2, 12, 0, 0), 9_500, "12 radiators, notch 2");
		between(helper, 8_900, settle(COLD, 3, 12, 0, 0, FOUR_ORES), 9_200, "12 radiators, notch 3, fed");
		helper.assertTrue(settle(COLD, 3, 12, 0, 0) > HeatBalance.LIMIT, "12 radiators, notch 3, must run away without ore");
		helper.assertTrue(settle(COLD, 3, 0, 0, 12) < HeatBalance.LIMIT, "12 thermopiles, notch 3");
		helper.assertTrue(settle(COLD, 4, 0, 0, 12) > HeatBalance.LIMIT, "12 thermopiles, notch 4, is risky");
		between(helper, 9_400, settle(COLD, 4, 0, 9, 0, FOUR_ORES), 9_700, "9 jackets, notch 4, fed");
		helper.assertTrue(settle(COLD, 4, 0, 9, 0) < HeatBalance.LIMIT, "9 jackets, notch 4");
		helper.assertTrue(settle(COLD, 4, 0, 0, 0) > HeatBalance.LIMIT, "9 dry jackets, notch 4");
		helper.succeed();
	}

	/** Whatever the crown and the lever, even swapping the cheapest modules for the greediest at the worst moment. */
	@GameTest
	public void thermopilesNeverMakeEnergy(GameTestHelper helper) {
		float[] prices = {(float) Math.pow(0.8, 4), 1, 1 + 0.8F * 4};
		for (int thermopiles = 1; thermopiles <= 12; thermopiles++) {
			for (int notch = 1; notch <= HeatBalance.NOTCHES; notch++) {
				for (float heating : prices) {
					for (float cooling : prices) {
						float kelvin = COLD;
						double paid = 0;
						double back = 0;
						for (int tick = 0; tick < 9_000; tick++) {
							boolean on = tick < 6_000;
							back += HeatBalance.recovered(kelvin, thermopiles) * Math.min(1, on ? heating : cooling);
							paid += on ? HeatBalance.energyUse(notch) * heating : 0;
							kelvin = Math.clamp(kelvin + HeatBalance.change(kelvin, new Load(on ? notch : 0, on ? 1 : 0, 0, 0, thermopiles, 1)), COLD, HeatBalance.HOTTEST);
						}
						helper.assertTrue(back < paid, thermopiles + " thermopiles at notch " + notch + " gave " + back + " for " + paid);
					}
				}
			}
		}
		helper.succeed();
	}

	@GameTest
	public void theAlarmLastsAtLeastOneMinute(GameTestHelper helper) {
		float strain = 0;
		int ticks = 0;
		while (strain < 1) {
			strain += HeatBalance.strain(HeatBalance.HOTTEST);
			ticks++;
		}
		helper.assertTrue(ticks >= 1_199, "the alarm only lasted " + ticks + " ticks");
		helper.succeed();
	}

	// ---- Structure

	@GameTest(maxTicks = 60)
	public void formsWithEveryCrown(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.RADIATOR, ModBlocks.WATER_JACKET, ModBlocks.THERMOPILE, ModBlocks.MACHINE_CASING);
		helper.runAfterDelay(12, () -> {
			helper.assertTrue(chamber.isWhole(), "the chamber should be whole, " + chamber.missingParts() + " parts are missing");
			helper.assertValueEqual(MachineStatus.LEVER_DOWN, chamber.status(), "status");
			for (Direction side : Direction.values()) {
				BlockPos port = portPos(helper, side);
				helper.assertValueEqual(side, helper.getLevel().getBlockState(port).getValue(ChamberPortBlock.FACING), "side of a port");
			}
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 200)
	public void anyWrongCellBreaksIt(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.RADIATOR);
		ServerLevel level = helper.getLevel();
		helper.runAfterDelay(2, () -> {
			helper.assertTrue(chamber.isWhole(), "whole at first");
			for (Blueprint.Cell cell : ChamberBlueprint.PLAN.cells()) {
				if (cell.part() == ChamberBlueprint.CORE) {
					continue;
				}
				BlockPos pos = chamber.getBlockPos().offset(cell.offset());
				var before = level.getBlockState(pos);
				// Ordinary changes are noticed at once by the parts themselves. In the cavity, nobody speaks: see below.
				if (!cell.part().empty()) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
					helper.assertFalse(chamber.isWhole(), "a missing " + cell.part().id() + " should open the chamber");
					helper.assertValueEqual(1, chamber.missingParts(), "missing parts");
					level.setBlock(pos, before, Block.UPDATE_ALL);
					helper.assertTrue(chamber.isWhole(), "the chamber should be whole again");
				}
			}
			// Without a word, and in the cavity.
			level.setBlock(chamber.getBlockPos().east(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		});
		helper.runAfterDelay(30, () -> {
			helper.assertFalse(chamber.isWhole(), "a stone in the cavity should be noticed");
			level.setBlock(chamber.getBlockPos().east(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		});
		helper.runAfterDelay(60, () -> {
			helper.assertTrue(chamber.isWhole(), "the chamber should be whole once cleared");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void partsFlyToTheirPlace(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos core = helper.absolutePos(CORE);
		level.setBlock(core, ModBlocks.PLASMA_CORE.defaultBlockState(), Block.UPDATE_ALL);
		PlasmaChamberBlockEntity chamber = (PlasmaChamberBlockEntity) level.getBlockEntity(core);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		// Out of the way: a block is never placed on somebody.
		player.snapTo(core.getX() + 0.5, core.getY() + 3, core.getZ() + 0.5, 0, 90);
		player.setNoGravity(true);
		int placed = 0;
		for (Block part : List.of(ModBlocks.RADIATOR, ModBlocks.CHAMBER_GLASS, ModBlocks.MACHINE_CASING, ModBlocks.CONFINEMENT_COIL, ModBlocks.CHAMBER_PORT)) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part, 64));
			while (PartPlacer.place(chamber, level, player, InteractionHand.MAIN_HAND) instanceof net.minecraft.world.InteractionResult result && result.consumesAction()) {
				placed++;
			}
		}
		helper.assertValueEqual(54, placed, "parts placed");
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(chamber.isWhole(), "the chamber should be whole, " + chamber.missingParts() + " parts are missing");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModBlocks.RADIATOR, 1));
			helper.assertTrue(PartPlacer.place(chamber, level, player, InteractionHand.MAIN_HAND) == null, "nothing more to place");
			level.getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	// ---- Work

	@GameTest(maxTicks = 700)
	public void vaporizesOneRawOreIntoFourIngots(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.WATER_JACKET);
		chamber.setItem(0, new ItemStack(Items.RAW_IRON, 8));
		chamber.setKelvin(9_400);
		chamber.setLever(4);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(32, chamber.countItem(Items.RAW_IRON) * 4 + chamber.countItem(Items.IRON_INGOT), "iron, at every moment");
			helper.assertValueEqual(32, chamber.countItem(Items.IRON_INGOT), "ingots");
		});
	}

	@GameTest(maxTicks = 200)
	public void refusesDustAndColdWork(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.RADIATOR);
		helper.assertFalse(chamber.canPlaceItem(0, new ItemStack(ModItems.IRON_DUST)), "dust would be multiplied twice");
		helper.assertTrue(chamber.canPlaceItem(0, new ItemStack(Items.ANCIENT_DEBRIS)), "ancient debris");
		chamber.setItem(0, new ItemStack(Items.ANCIENT_DEBRIS, 2));
		chamber.setLever(1);
		chamber.setKelvin(7_000);
		helper.runAfterDelay(120, () -> {
			helper.assertValueEqual(2, chamber.countItem(Items.ANCIENT_DEBRIS), "debris");
			helper.assertValueEqual(MachineStatus.TOO_COLD, chamber.status(), "status");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 200)
	public void stopsWhenItsOutputsAreFull(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.WATER_JACKET);
		for (int lane = 0; lane < 4; lane++) {
			chamber.setItem(lane, new ItemStack(Items.RAW_GOLD, 4));
			chamber.setItem(lane + 4, new ItemStack(Items.GOLD_INGOT, 62));
		}
		chamber.setKelvin(9_000);
		chamber.setLever(3);
		helper.runAfterDelay(150, () -> {
			helper.assertValueEqual(16, chamber.countItem(Items.RAW_GOLD), "raw gold");
			helper.assertValueEqual(62 * 4, chamber.countItem(Items.GOLD_INGOT), "ingots");
			helper.assertValueEqual(MachineStatus.OUTPUT_FULL, chamber.status(), "status");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void statusSaysWhatIsMissing(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = ChamberKit.build(helper.getLevel(), helper.absolutePos(CORE), ModBlocks.WATER_JACKET);
		chamber.setLever(2);
		helper.runAfterDelay(15, () -> {
			helper.assertValueEqual(MachineStatus.WAITING_HYDROGEN, chamber.status(), "status without hydrogen");
			ChamberKit.fill(chamber);
			chamber.energy().setAmount(0);
		});
		helper.runAfterDelay(30, () -> {
			helper.assertValueEqual(MachineStatus.NO_ENERGY, chamber.status(), "status without energy");
			chamber.energy().setAmount(100_000);
		});
		helper.runAfterDelay(45, () -> {
			helper.assertValueEqual(MachineStatus.PREHEATING, chamber.status(), "status while it heats");
			chamber.setKelvin(9_500);
			chamber.tanks().get(PlasmaChamberBlockEntity.WATER).consume(Long.MAX_VALUE);
		});
		helper.runAfterDelay(60, () -> {
			helper.assertValueEqual(MachineStatus.DRY_JACKETS, chamber.status(), "status without water");
			helper.getLevel().setBlock(portPos(helper, Direction.NORTH).north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
		});
		helper.runAfterDelay(75, () -> {
			helper.assertValueEqual(MachineStatus.REDSTONE_STOP, chamber.status(), "status with a redstone signal");
			helper.assertValueEqual(2, chamber.lever(), "the lever does not move by itself");
			helper.succeed();
		});
	}

	// ---- Ports

	private static BlockPos portPos(GameTestHelper helper, Direction side) {
		BlockPos core = helper.absolutePos(CORE);
		return side.getAxis() == Direction.Axis.Y ? core.relative(side) : core.below().relative(side, 2);
	}

	private static void setFace(MachineBlockEntity machine, Direction side, FaceMode mode) {
		machine.setFaces(machine.faces().with(RelativeSide.of(machine.getBlockState().getValue(MachineBlock.FACING), side), mode));
	}

	@GameTest(maxTicks = 60)
	public void portsFollowTheFaces(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.RADIATOR);
		ServerLevel level = helper.getLevel();
		helper.runAfterDelay(3, () -> {
			for (Direction side : Direction.values()) {
				BlockPos port = portPos(helper, side);
				for (FaceMode mode : FaceMode.values()) {
					setFace(chamber, side, mode);
					helper.assertValueEqual(mode.energy(), EnergyStorage.SIDED.find(level, port, side) != null, "energy through " + mode + " on " + side);
					helper.assertValueEqual(mode.insertsFluids() || mode.extractsFluids(), FluidStorage.SIDED.find(level, port, side) != null, "fluids through " + mode + " on " + side);
					var items = ItemStorage.SIDED.find(level, port, side);
					try (var transaction = net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()) {
						long inserted = items == null ? 0 : items.insert(net.fabricmc.fabric.api.transfer.v1.item.ItemVariant.of(Items.RAW_COPPER), 5, transaction);
						helper.assertValueEqual(mode.insertsItems() ? 5L : 0L, inserted, "raw copper through " + mode + " on " + side);
					}
				}
				helper.assertTrue(EnergyStorage.SIDED.find(level, port, side.getOpposite()) == null, "a port only answers on its outer side");
			}
			// A cable beside a port reaches out for it, and lets go when its side closes.
			BlockPos cable = portPos(helper, Direction.WEST).west();
			chamber.setFaces(FaceLayout.OPEN);
			level.setBlock(cable, ModBlocks.ENERGY_CABLE.defaultBlockState(), Block.UPDATE_ALL);
			level.updateNeighborsAt(portPos(helper, Direction.WEST), ModBlocks.CHAMBER_PORT);
			helper.assertTrue(level.getBlockState(cable).getValue(net.minecraft.world.level.block.PipeBlock.EAST), "the cable should be plugged in");
			setFace(chamber, Direction.WEST, FaceMode.CLOSED);
			helper.assertFalse(level.getBlockState(cable).getValue(net.minecraft.world.level.block.PipeBlock.EAST), "the cable should have let go");
			chamber.setFaces(FaceLayout.OPEN);
			EnergyStorage kept = EnergyStorage.SIDED.find(level, portPos(helper, Direction.WEST), Direction.WEST);
			helper.assertTrue(kept.supportsInsertion(), "open port");
			level.setBlock(portPos(helper, Direction.UP), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			helper.assertFalse(kept.supportsInsertion(), "what a cable remembers must close with the chamber");
			helper.assertTrue(EnergyStorage.SIDED.find(level, portPos(helper, Direction.WEST), Direction.WEST) == null, "no energy without the chamber");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 700)
	public void feedsAndEmptiesThroughItsPorts(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		PlasmaChamberBlockEntity chamber = ChamberKit.build(level, helper.absolutePos(CORE), ModBlocks.WATER_JACKET);
		setFace(chamber, Direction.EAST, FaceMode.OUTPUT);
		// Energy from the west, hydrogen from the north, ore from above, and the ingots leave to the east.
		BlockPos west = portPos(helper, Direction.WEST).west();
		level.setBlock(west, ModBlocks.BATTERY.defaultBlockState(), Block.UPDATE_ALL);
		((MachineBlockEntity) level.getBlockEntity(west)).energy().setAmount(200_000);
		BlockPos north = portPos(helper, Direction.NORTH).north();
		level.setBlock(north, ModBlocks.FLUID_PIPE.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(north.west(), ModBlocks.FLUID_TANK.defaultBlockState(), Block.UPDATE_ALL);
		((MachineBlockEntity) level.getBlockEntity(north.west())).tanks().getFirst().produce(net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant.of(fr.vyral.protostar.registry.ModFluids.HYDROGEN), 81_000 * 8);
		BlockPos up = portPos(helper, Direction.UP).above();
		level.setBlock(up, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN), Block.UPDATE_ALL);
		((BaseContainerBlockEntity) level.getBlockEntity(up)).setItem(0, new ItemStack(Items.RAW_GOLD, 6));
		BlockPos east = portPos(helper, Direction.EAST).east();
		level.setBlock(east, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
		BaseContainerBlockEntity barrel = (BaseContainerBlockEntity) level.getBlockEntity(east);
		chamber.setKelvin(9_000);
		chamber.setLever(3);
		helper.succeedWhen(() -> {
			int raw = chamber.countItem(Items.RAW_GOLD) + ((BaseContainerBlockEntity) level.getBlockEntity(up)).countItem(Items.RAW_GOLD);
			int ingots = chamber.countItem(Items.GOLD_INGOT) + barrel.countItem(Items.GOLD_INGOT);
			helper.assertValueEqual(24, raw * 4 + ingots, "gold, at every moment");
			helper.assertValueEqual(24, barrel.countItem(Items.GOLD_INGOT), "ingots delivered");
			helper.assertTrue(chamber.tanks().get(PlasmaChamberBlockEntity.HYDROGEN).amount > 0, "hydrogen should have come");
		});
	}

	// ---- Nothing is lost

	private record Held(long energy, long hydrogen, long water, int items) {
		static Held of(MachineBlockEntity machine) {
			return new Held(machine.energy().amount(), machine.tanks().get(0).amount, machine.tanks().get(1).amount, machine.countItem(Items.RAW_IRON));
		}
	}

	@GameTest(maxTicks = 200)
	public void aBrokenWallOnlyCoolsThePlasma(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.RADIATOR);
		ServerLevel level = helper.getLevel();
		chamber.setItem(0, new ItemStack(Items.RAW_IRON, 40));
		helper.runAfterDelay(3, () -> {
			chamber.setKelvin(9_000);
			Held before = Held.of(chamber);
			for (Blueprint.Cell cell : ChamberBlueprint.PLAN.cells()) {
				if (!cell.part().empty() && cell.part() != ChamberBlueprint.CORE) {
					level.destroyBlock(chamber.getBlockPos().offset(cell.offset()), true);
				}
			}
			helper.assertValueEqual(before, Held.of(chamber), "content once every wall is gone");
		});
		helper.runAfterDelay(110, () -> {
			helper.assertValueEqual(COLD, chamber.kelvin(), "temperature");
			helper.assertValueEqual(40, chamber.countItem(Items.RAW_IRON), "raw iron");
			helper.assertValueEqual(MachineStatus.INCOMPLETE, chamber.status(), "status");
			int parts = 0;
			for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(chamber.getBlockPos()).inflate(7))) {
				parts += entity.getItem().getCount();
			}
			helper.assertValueEqual(54, parts, "parts on the ground");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void aBrokenCoreKeepsEverything(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.RADIATOR);
		ServerLevel level = helper.getLevel();
		BlockPos core = chamber.getBlockPos();
		chamber.setItem(0, new ItemStack(Items.RAW_IRON, 40));
		helper.runAfterDelay(3, () -> {
			chamber.setKelvin(8_000);
			chamber.setStrain(0.25F);
			chamber.setLever(3);
			Held before = Held.of(chamber);
			var drops = Block.getDrops(level.getBlockState(core), level, core, chamber, null, ItemStack.EMPTY);
			helper.assertValueEqual(1, drops.size(), "drops of the core");
			level.setBlock(core, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			for (Direction side : Direction.values()) {
				helper.assertValueEqual(Signal.OFF, level.getBlockState(portPos(helper, side)).getValue(ChamberPortBlock.SIGNAL), "lamp of a port without a core");
				helper.assertTrue(EnergyStorage.SIDED.find(level, portPos(helper, side), side) == null, "a port without a core gives nothing");
			}
			level.setBlock(core, ModBlocks.PLASMA_CORE.defaultBlockState(), Block.UPDATE_ALL);
			PlasmaChamberBlockEntity again = (PlasmaChamberBlockEntity) level.getBlockEntity(core);
			again.applyComponentsFromItemStack(drops.getFirst());
			helper.assertValueEqual(before, Held.of(again), "content of the core once placed again");
			helper.assertValueEqual(3, again.lever(), "lever");
			between(helper, 7_990, again.kelvin(), 8_010, "temperature");
			between(helper, 0.24F, again.strain(), 0.26F, "strain");
			helper.succeed();
		});
	}

	/** Saved and read again, hot, then with nothing at all to remember. */
	@GameTest(maxTicks = 60)
	public void survivesSavingAndLoading(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.RADIATOR);
		ServerLevel level = helper.getLevel();
		helper.runAfterDelay(3, () -> {
			chamber.setKelvin(9_000);
			chamber.setStrain(0.5F);
			chamber.setLever(2);
			chamber.setItem(1, new ItemStack(Items.RAW_COPPER, 3));
			var saved = chamber.saveWithFullMetadata(level.registryAccess());
			PlasmaChamberBlockEntity read = (PlasmaChamberBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(chamber.getBlockPos(), chamber.getBlockState(), saved, level.registryAccess());
			helper.assertValueEqual(9_000F, read.kelvin(), "temperature");
			helper.assertValueEqual(0.5F, read.strain(), "strain");
			helper.assertValueEqual(2, read.lever(), "lever");
			helper.assertValueEqual(3, read.countItem(Items.RAW_COPPER), "raw copper");
			helper.assertValueEqual(chamber.energy().amount(), read.energy().amount(), "energy");
			chamber.setKelvin(COLD);
			chamber.setStrain(0);
			chamber.setLever(0);
			saved = chamber.saveWithFullMetadata(level.registryAccess());
			read = (PlasmaChamberBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(chamber.getBlockPos(), chamber.getBlockState(), saved, level.registryAccess());
			helper.assertValueEqual(COLD, read.kelvin(), "temperature of a cold chamber");
			helper.assertValueEqual(0F, read.strain(), "strain of a cold chamber");
			helper.assertValueEqual(0, read.lever(), "lever of a cold chamber");
			helper.succeed();
		});
	}

	// ---- Danger

	private static PlasmaChamberBlockEntity inDanger(GameTestHelper helper, float strain, Block... crown) {
		PlasmaChamberBlockEntity chamber = chamber(helper, crown);
		chamber.setLever(4);
		chamber.setKelvin(11_600);
		chamber.setStrain(strain);
		return chamber;
	}

	private static ServerPlayer witness(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		BlockPos spot = helper.absolutePos(CORE).offset(5, 0, 0);
		player.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
		player.setNoGravity(true);
		return player;
	}

	@GameTest(maxTicks = 100)
	public void loweringTheLeverSavesIt(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = inDanger(helper, 0.4F, ModBlocks.RADIATOR);
		helper.runAfterDelay(15, () -> {
			helper.assertValueEqual(MachineStatus.OVERHEATING, chamber.status(), "status");
			helper.assertValueEqual(Signal.BLOCKED, helper.getLevel().getBlockState(portPos(helper, Direction.SOUTH)).getValue(ChamberPortBlock.SIGNAL), "lamp of a port");
			chamber.setLever(0);
		});
		helper.runAfterDelay(95, () -> {
			helper.assertTrue(chamber.kelvin() < 11_000, "it should cool down, " + chamber.kelvin());
			helper.assertTrue(chamber.strain() < 0.6F, "strain " + chamber.strain());
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void purgingSavesIt(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = inDanger(helper, 0.9F, ModBlocks.RADIATOR);
		chamber.setItem(0, new ItemStack(Items.RAW_IRON, 10));
		helper.runAfterDelay(3, () -> {
			Held before = Held.of(chamber);
			chamber.purge(helper.getLevel());
			helper.assertValueEqual(before, Held.of(chamber), "content after a purge");
			helper.assertValueEqual(0F, chamber.strain(), "strain");
			helper.assertValueEqual(0, chamber.lever(), "lever");
			helper.assertTrue(chamber.kelvin() <= 2_000, "temperature " + chamber.kelvin());
			helper.assertTrue(chamber.isWhole(), "a purge breaks nothing");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void purgesItselfWhenNobodyCanHelp(GameTestHelper helper) {
		// Far above the other tests, whose players could be taken for witnesses.
		BlockPos core = helper.absolutePos(CORE).above(100);
		PlasmaChamberBlockEntity chamber = ChamberKit.build(helper.getLevel(), core, ModBlocks.RADIATOR);
		ChamberKit.fill(chamber);
		chamber.setLever(4);
		chamber.setKelvin(11_900);
		chamber.setStrain(0.495F);
		helper.runAfterDelay(30, () -> {
			helper.assertTrue(chamber.isWhole(), "the chamber should still be whole");
			helper.assertValueEqual(0, chamber.lever(), "lever");
			helper.assertTrue(chamber.kelvin() <= 2_000, "temperature " + chamber.kelvin());
			for (Blueprint.Cell cell : ChamberBlueprint.PLAN.cells()) {
				helper.getLevel().setBlock(core.offset(cell.offset()), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
			helper.succeed();
		});
	}

	/** Its light follows its heat, never its lamp. */
	@GameTest(maxTicks = 60)
	public void shinesOnlyWhenHot(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.RADIATOR);
		chamber.setLever(1);
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(0, chamber.getBlockState().getValue(PlasmaCoreBlock.GLOW), "light of a cold plasma");
			chamber.setKelvin(9_000);
		});
		helper.runAfterDelay(25, () -> {
			helper.assertValueEqual(PlasmaCoreBlock.BRIGHTEST, chamber.getBlockState().getValue(PlasmaCoreBlock.GLOW), "light of a hot plasma");
			helper.assertTrue(ModRecipes.canVaporize(helper.getLevel(), new ItemStack(Items.RAW_COPPER)), "raw copper");
			helper.succeed();
		});
	}

	private static int remaining(ServerLevel level, BlockPos core) {
		int parts = 0;
		for (BlockPos pos : BlockPos.betweenClosed(core.offset(-14, -6, -14), core.offset(14, 14, 14))) {
			Block block = level.getBlockState(pos).getBlock();
			parts += block == ModBlocks.CHAMBER_GLASS ? 1 : 0;
		}
		AABB area = new AABB(core).inflate(14);
		for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, area)) {
			parts += entity.getItem().is(ModBlocks.CHAMBER_GLASS.asItem()) ? entity.getItem().getCount() : 0;
		}
		return parts + (int) level.getEntitiesOfClass(LiftedBlockEntity.class, area).stream().filter(pane -> pane.state().is(ModBlocks.CHAMBER_GLASS)).count();
	}

	/** Far above the other tests, so that nothing but its own panes is counted. */
	@GameTest(maxTicks = 400)
	public void theAccidentLosesNothing(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos core = helper.absolutePos(CORE).above(60);
		for (BlockPos pos : BlockPos.betweenClosed(core.offset(-12, -2, -12), core.offset(12, -2, 12))) {
			level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		PlasmaChamberBlockEntity chamber = ChamberKit.build(level, core, ModBlocks.RADIATOR);
		ChamberKit.fill(chamber);
		chamber.setItem(0, new ItemStack(Items.RAW_IRON, 20));
		chamber.setLever(4);
		chamber.setKelvin(11_900);
		chamber.setStrain(0.99F);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.snapTo(core.getX() + 4.5, core.getY() - 1, core.getZ() + 0.5);
		helper.assertValueEqual(remaining(level, core), 20, "panes before the accident");
		helper.runAfterDelay(2, () -> {
			Held before = Held.of(chamber);
			helper.startSequence().thenWaitUntil(() -> helper.assertValueEqual(chamber.status(), MachineStatus.RECOVERING, "status")).thenExecute(() -> {
				helper.assertFalse(chamber.isWhole(), "the lid should be open");
				helper.assertValueEqual(chamber.missingParts(), 4, "panes that flew off");
				helper.assertValueEqual(chamber.countItem(Items.RAW_IRON), before.items(), "raw iron");
				helper.assertTrue(chamber.energy().amount() > before.energy() - 20 * 160, "the energy should still be there");
				helper.assertTrue(player.getHealth() >= 14 && player.isAlive(), "the wave should not take more than three hearts, health " + player.getHealth());
				helper.assertValueEqual(remaining(level, core), 20, "panes during the accident");
			}).thenExecuteAfter(200, () -> {
				helper.assertValueEqual(level.getEntitiesOfClass(LiftedBlockEntity.class, new AABB(core).inflate(20)).size(), 0, "panes still in the air");
				helper.assertValueEqual(remaining(level, core), 20, "panes after the accident");
				helper.assertValueEqual(chamber.kelvin(), COLD, "temperature");
				helper.assertValueEqual(chamber.lever(), 0, "lever");
				level.getServer().getPlayerList().remove(player);
				for (BlockPos pos : BlockPos.betweenClosed(core.offset(-14, -4, -14), core.offset(14, 6, 14))) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}).thenSucceed();
		});
	}

	/** At the very worst heat, from the first alarm. */
	@GameTest(maxTicks = 1_300)
	public void theAlarmReallyLastsOneMinute(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.MACHINE_CASING);
		ServerPlayer player = witness(helper);
		player.setGameMode(GameType.CREATIVE);
		int[] alarm = {0};
		chamber.setLever(4);
		helper.onEachTick(() -> {
			ChamberKit.fill(chamber);
			if (chamber.isWhole()) {
				chamber.setKelvin(HeatBalance.HOTTEST);
				alarm[0]++;
			}
		});
		helper.runAfterDelay(1_190, () -> {
			helper.assertTrue(chamber.isWhole() && alarm[0] >= 1_180, "the chamber should hold for a minute, it held " + alarm[0] + " ticks");
			chamber.purge(helper.getLevel());
			chamber.setLever(0);
			level(helper).getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	private static ServerLevel level(GameTestHelper helper) {
		return helper.getLevel();
	}

	// ---- Rails and sleeping chunks

	@GameTest(maxTicks = 500)
	public void railsNoticeTheChamber(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.WATER_JACKET);
		setFace(chamber, Direction.SOUTH, FaceMode.OUTPUT);
		BlockPos in = portPos(helper, Direction.NORTH).north();
		BlockPos out = portPos(helper, Direction.SOUTH).south();
		level.setBlock(in, ModBlocks.MAGNETIC_RAIL.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(in.east(), Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(out, ModBlocks.MAGNETIC_RAIL.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(out.east(), Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
		BaseContainerBlockEntity from = (BaseContainerBlockEntity) level.getBlockEntity(in.east());
		BaseContainerBlockEntity to = (BaseContainerBlockEntity) level.getBlockEntity(out.east());
		BlockPos wall = chamber.getBlockPos().offset(1, -1, -2);
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(level.getBlockState(in).getValue(RailBlock.SIDES.get(Direction.SOUTH)), RailSide.DELIVER, "rail before the chamber");
			helper.assertValueEqual(level.getBlockState(out).getValue(RailBlock.SIDES.get(Direction.NORTH)), RailSide.TAKE, "rail after the chamber");
			level.setBlock(wall, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			helper.assertValueEqual(level.getBlockState(in).getValue(RailBlock.SIDES.get(Direction.SOUTH)), RailSide.NONE, "rail beside an open chamber");
			from.setItem(0, new ItemStack(Items.RAW_GOLD, 6));
			RailBlock.tune(level, in, Direction.EAST);
		});
		helper.runAfterDelay(40, () -> {
			helper.assertValueEqual(from.countItem(Items.RAW_GOLD), 6, "raw gold that has nowhere to go");
			level.setBlock(wall, ModBlocks.MACHINE_CASING.defaultBlockState(), Block.UPDATE_ALL);
			chamber.setKelvin(9_400);
			chamber.setLever(4);
			helper.succeedWhen(() -> helper.assertValueEqual(to.countItem(Items.GOLD_INGOT), 24, "ingots delivered by rail"));
		});
	}

	/** The core is awake, and its eastern port sleeps: nothing moves, then everything goes on. */
	@GameTest(maxTicks = 300)
	public void waitsForItsSleepingHalf(GameTestHelper helper) {
		ChunkEdgeGameTest.Row row = ChunkEdgeGameTest.Row.create(helper, 3);
		PlasmaChamberBlockEntity chamber = ChamberKit.build(row.level(), row.at(-2), ModBlocks.RADIATOR);
		ChamberKit.fill(chamber);
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(chamber.isWhole(), "whole at first");
			chamber.setLever(2);
			row.far(false);
		});
		long[] energy = {0};
		float[] kelvin = {0};
		helper.runAfterDelay(40, () -> {
			helper.assertFalse(row.level().isLoaded(row.at(0)), "the last chunk should be asleep");
			energy[0] = chamber.energy().amount();
			kelvin[0] = chamber.kelvin();
		});
		helper.runAfterDelay(70, () -> {
			helper.assertValueEqual(chamber.energy().amount(), energy[0], "energy of a chamber that waits");
			helper.assertValueEqual(chamber.kelvin(), kelvin[0], "temperature of a chamber that waits");
			row.far(true);
		});
		helper.runAfterDelay(110, () -> {
			helper.assertTrue(chamber.isWhole() && chamber.energy().amount() < energy[0], "it should have gone on");
			helper.assertTrue(EnergyStorage.SIDED.find(row.level(), row.at(0).below(), Direction.EAST) != null, "the port that slept should answer again");
			row.far(false);
			row.near(false);
			helper.succeed();
		});
	}

	/** The port is awake, and the core sleeps: what enters now might come back with the next loading. */
	@GameTest(maxTicks = 200)
	public void aPortRefusesEverythingWhileItsCoreSleeps(GameTestHelper helper) {
		ChunkEdgeGameTest.Row row = ChunkEdgeGameTest.Row.create(helper, 4);
		PlasmaChamberBlockEntity chamber = ChamberKit.build(row.level(), row.at(1), ModBlocks.RADIATOR);
		EnergyStorage[] kept = {null};
		helper.runAfterDelay(5, () -> {
			kept[0] = EnergyStorage.SIDED.find(row.level(), row.at(-1).below(), Direction.WEST);
			helper.assertTrue(kept[0] != null && kept[0].supportsInsertion(), "the port should accept energy");
			row.far(false);
		});
		helper.runAfterDelay(45, () -> {
			helper.assertFalse(row.level().isLoaded(row.at(1)), "the core should be asleep");
			helper.assertFalse(kept[0].supportsInsertion(), "a port without its core");
			try (var transaction = net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()) {
				helper.assertValueEqual(kept[0].insert(100, transaction), 0L, "energy accepted");
				transaction.commit();
			}
			helper.assertTrue(ItemStorage.SIDED.find(row.level(), row.at(-1).below(), Direction.WEST) == null, "items through a port without its core");
			helper.assertValueEqual(chamber.energy().amount(), 0L, "energy of the core");
			row.far(true);
		});
		helper.runAfterDelay(80, () -> {
			EnergyStorage again = EnergyStorage.SIDED.find(row.level(), row.at(-1).below(), Direction.WEST);
			helper.assertTrue(again != null && again.supportsInsertion(), "the port should work again");
			row.far(false);
			row.near(false);
			helper.succeed();
		});
	}

	// ---- From afar

	@GameTest(maxTicks = 60)
	public void theLeverMovesFromTheTabletAndForgedButtonsAreRefused(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.RADIATOR);
		ServerPlayer player = witness(helper);
		helper.runAfterDelay(3, () -> {
			ItemStack tablet = new ItemStack(ModItems.LINK_TABLET);
			player.setItemInHand(InteractionHand.MAIN_HAND, tablet);
			// Any wall links the whole chamber, and always the same one.
			for (BlockPos wall : List.of(portPos(helper, Direction.EAST), chamber.getBlockPos().offset(2, 1, 0))) {
				helper.assertValueEqual(0, RemoteAccess.links(tablet).size(), "links before the click");
				tablet.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(wall), Direction.EAST, wall, false)));
				helper.assertValueEqual(1, RemoteAccess.links(tablet).size(), "links after a click on a wall");
				helper.assertValueEqual(chamber.getBlockPos(), RemoteAccess.links(tablet).getFirst().place().pos(), "the linked place");
				if (wall.getY() < chamber.getBlockPos().getY()) {
					tablet.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(wall), Direction.EAST, wall, false)));
				}
			}
			var link = RemoteAccess.links(tablet).getFirst();
			helper.assertTrue(RemoteAccess.find(player, link) == chamber, "the tablet should find the chamber");
			MachineMenu menu = new MachineMenu(1, player.getInventory(), chamber, link);
			helper.assertTrue(menu.clickMenuButton(player, MachineMenu.OWN_BUTTONS + 3), "the lever should answer from afar");
			helper.assertValueEqual(3, chamber.lever(), "lever");
			for (int button : new int[] {-1, 14, 31, MachineMenu.OWN_BUTTONS + PlasmaChamberBlockEntity.PURGE_BUTTON + 1, 5_000, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
				helper.assertFalse(menu.clickMenuButton(player, button), "the button " + button + " does not exist");
			}
			helper.assertValueEqual(3, chamber.lever(), "lever after the forged buttons");
			helper.assertFalse(menu.getSlot(0).mayPickup(player), "items stay out of reach");
			level(helper).getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	/** Twenty busy chambers, ticked by hand. */
	@GameTest(maxTicks = 100)
	public void twentyChambersAreCheap(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos corner = helper.absolutePos(CORE).above(140);
		List<PlasmaChamberBlockEntity> chambers = new java.util.ArrayList<>();
		for (int index = 0; index < 20; index++) {
			PlasmaChamberBlockEntity chamber = ChamberKit.build(level, corner.offset(index % 5 * 6, 0, index / 5 * 6), ModBlocks.RADIATOR, ModBlocks.WATER_JACKET, ModBlocks.THERMOPILE);
			chamber.setLever(4);
			chamber.setKelvin(9_000);
			chambers.add(chamber);
		}
		long time = 0;
		for (int tick = 0; tick < 400; tick++) {
			for (PlasmaChamberBlockEntity chamber : chambers) {
				ChamberKit.fill(chamber);
				for (int lane = 0; lane < 4; lane++) {
					chamber.setItem(lane, new ItemStack(Items.RAW_IRON, 64));
					chamber.setItem(lane + 4, ItemStack.EMPTY);
				}
			}
			long begin = System.nanoTime();
			chambers.forEach(chamber -> chamber.serverTick(level));
			time += tick >= 200 ? System.nanoTime() - begin : 0;
		}
		double perTick = time / 1e6 / 200;
		fr.vyral.protostar.Protostar.LOGGER.info("Benchmark: {} busy plasma chambers {} ms per tick", chambers.size(), String.format("%.3f", perTick));
		for (PlasmaChamberBlockEntity chamber : chambers) {
			helper.assertTrue(chamber.isWhole() && chamber.kelvin() > 7_000, "every chamber should be at work");
			for (Blueprint.Cell cell : ChamberBlueprint.PLAN.cells()) {
				level.setBlock(chamber.getBlockPos().offset(cell.offset()), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		helper.assertTrue(perTick < 1.5, "twenty chambers took " + perTick + " ms");
		helper.succeed();
	}

	/** Fusion fills the third tank, and an ampoule takes a spark away. */
	@GameTest(maxTicks = 900)
	public void makesHeliumAndSparks(GameTestHelper helper) {
		PlasmaChamberBlockEntity chamber = chamber(helper, ModBlocks.WATER_JACKET);
		chamber.setItem(0, new ItemStack(ModItems.EMPTY_AMPOULE, 1));
		chamber.setKelvin(9_400);
		chamber.setLever(4);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(1, chamber.countItem(ModItems.EMPTY_AMPOULE) + chamber.countItem(ModItems.PLASMA_AMPOULE), "ampoules, at every moment");
			helper.assertValueEqual(1, chamber.countItem(ModItems.PLASMA_AMPOULE), "sparks");
			var helium = chamber.tanks().get(PlasmaChamberBlockEntity.HELIUM);
			helper.assertTrue(helium.variant.isOf(fr.vyral.protostar.registry.ModFluids.HELIUM) && helium.amount > 81_000 / 10, "helium: " + helium.amount);
		});
	}
}

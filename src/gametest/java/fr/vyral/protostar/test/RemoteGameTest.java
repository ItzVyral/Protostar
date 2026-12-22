package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.machine.RollerMillBlockEntity;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.remote.MachineLink;
import fr.vyral.protostar.remote.RemoteAccess;
import fr.vyral.protostar.remote.TabletMenu;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The tablet from the side of the server: a client can ask for anything, and only gets what the player may reach. */
public class RemoteGameTest {
	private static final BlockPos MILL = new BlockPos(3, 1, 3);

	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		BlockPos feet = helper.absolutePos(new BlockPos(1, 1, 1));
		player.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
		player.setNoGravity(true);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.LINK_TABLET));
		return player;
	}

	private static RollerMillBlockEntity mill(GameTestHelper helper) {
		helper.setBlock(MILL, ModBlocks.ROLLER_MILL);
		return helper.getBlockEntity(MILL, RollerMillBlockEntity.class);
	}

	private static void click(ServerPlayer player, BlockPos pos) {
		player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
	}

	private static MachineLink link(GameTestHelper helper, BlockPos absolute) {
		return new MachineLink(GlobalPos.of(helper.getLevel().dimension(), absolute), ModBlocks.ROLLER_MILL);
	}

	private static void leave(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().getServer().getPlayerList().remove(player);
	}

	@GameTest
	public void aLinkedMachineCanBeSetFromAfar(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		RollerMillBlockEntity mill = mill(helper);
		mill.setItem(0, new ItemStack(Items.RAW_IRON, 9));
		click(player, mill.getBlockPos());
		helper.assertValueEqual(1, RemoteAccess.links(player.getMainHandItem()).size(), "links");
		player.snapTo(player.getX() + 60, player.getY(), player.getZ());
		TabletMenu.open(player);
		helper.assertTrue(player.containerMenu instanceof TabletMenu, "the tablet should be open");
		helper.assertTrue(player.containerMenu.clickMenuButton(player, 0), "the machine should answer");
		helper.assertTrue(player.containerMenu instanceof MachineMenu menu && menu.remote(), "the machine should be open");
		helper.assertTrue(player.containerMenu.stillValid(player), "the machine should stay open from afar");

		player.containerMenu.clickMenuButton(player, MachineMenu.buttonFor(RelativeSide.TOP, false));
		helper.assertValueEqual(FaceMode.INPUT, mill.faces().get(RelativeSide.TOP), "side set from afar");
		// Settings only: no item may travel without a rail.
		for (ContainerInput input : new ContainerInput[] {ContainerInput.PICKUP, ContainerInput.QUICK_MOVE, ContainerInput.THROW, ContainerInput.SWAP}) {
			player.containerMenu.clicked(0, input == ContainerInput.SWAP ? 4 : 0, input, player);
		}
		player.containerMenu.setCarried(new ItemStack(Items.RAW_IRON, 5));
		player.containerMenu.clicked(0, 0, ContainerInput.PICKUP, player);
		helper.assertValueEqual(5, player.containerMenu.getCarried().getCount(), "raw iron in the hand of the player");
		helper.assertValueEqual(9, mill.countItem(Items.RAW_IRON), "raw iron in the machine");
		player.containerMenu.setCarried(ItemStack.EMPTY);

		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		helper.assertFalse(player.containerMenu.stillValid(player), "without the tablet, the link is lost");
		leave(helper, player);
		helper.succeed();
	}

	@GameTest
	public void forgedRequestsAreRefused(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		RollerMillBlockEntity mill = mill(helper);
		TabletMenu.open(player);
		for (int button : new int[] {0, 1, -1, 99, 100, 131, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
			helper.assertFalse(player.containerMenu.clickMenuButton(player, button), "button " + button + " on an empty tablet");
		}
		helper.assertValueEqual(RemoteAccess.Answer.NOT_LINKED, RemoteAccess.ask(player, link(helper, mill.getBlockPos())), "a machine that was never linked");

		BlockPos here = mill.getBlockPos();
		BlockPos nothing = helper.absolutePos(new BlockPos(6, 1, 6));
		BlockPos asleep = here.offset(0, 0, 100);
		BlockPos far = here.offset(300, 0, 0);
		MachineLink elsewhere = new MachineLink(GlobalPos.of(Level.NETHER, here), ModBlocks.ROLLER_MILL);
		List<MachineLink> links = List.of(link(helper, here), link(helper, nothing), link(helper, far), elsewhere);
		player.getMainHandItem().set(ModComponents.MACHINE_LINKS, links);
		RemoteAccess.Answer[] expected = {RemoteAccess.Answer.OK, RemoteAccess.Answer.GONE, RemoteAccess.Answer.TOO_FAR, RemoteAccess.Answer.OTHER_DIMENSION};
		for (int index = 0; index < links.size(); index++) {
			helper.assertValueEqual(expected[index], RemoteAccess.ask(player, links.get(index)), "answer for link " + index);
			helper.assertValueEqual(index == 0, RemoteAccess.find(player, links.get(index)) != null, "machine given for link " + index);
		}
		// Within range, but in a chunk that nobody keeps awake. Looking must not wake it.
		for (int distance = 40; distance < 120 && helper.getLevel().isLoaded(asleep); distance += 16) {
			asleep = here.offset(0, 0, -distance);
		}
		if (!helper.getLevel().isLoaded(asleep)) {
			player.getMainHandItem().set(ModComponents.MACHINE_LINKS, List.of(link(helper, asleep)));
			helper.assertValueEqual(RemoteAccess.Answer.NOT_LOADED, RemoteAccess.ask(player, link(helper, asleep)), "answer for a sleeping chunk");
			helper.assertFalse(helper.getLevel().isLoaded(asleep), "asking must not load the chunk");
		}
		leave(helper, player);
		helper.succeed();
	}

	/** One click on a cable links the whole factory, and a broken machine closes its interface. */
	@GameTest(maxTicks = 40)
	public void aCableLinksTheWholeNetwork(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		RollerMillBlockEntity mill = mill(helper);
		helper.setBlock(3, 1, 4, ModBlocks.ENERGY_CABLE);
		helper.setBlock(4, 1, 4, ModBlocks.ENERGY_CABLE);
		helper.setBlock(5, 1, 4, ModBlocks.BATTERY);
		helper.setBlock(4, 1, 5, ModBlocks.COIL_FURNACE);
		helper.runAfterDelay(5, () -> {
			click(player, helper.absolutePos(new BlockPos(4, 1, 4)));
			helper.assertValueEqual(3, RemoteAccess.links(player.getMainHandItem()).size(), "machines linked at once");
			click(player, helper.absolutePos(new BlockPos(4, 1, 4)));
			helper.assertValueEqual(3, RemoteAccess.links(player.getMainHandItem()).size(), "machines after a second click");
			MachineLink link = RemoteAccess.links(player.getMainHandItem()).stream().filter(each -> each.block() == ModBlocks.ROLLER_MILL).findFirst().orElseThrow();
			mill.openFromAfar(player, link);
			helper.assertTrue(player.containerMenu.stillValid(player), "the mill should be open");
			helper.setBlock(MILL, Blocks.AIR);
			helper.assertFalse(player.containerMenu.stillValid(player), "a broken mill must close");
			leave(helper, player);
			helper.succeed();
		});
	}
}

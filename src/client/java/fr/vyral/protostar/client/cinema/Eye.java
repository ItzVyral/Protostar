package fr.vyral.protostar.client.cinema;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.phys.Vec3;

/**
 * What the game believes to be the eyes of the player during a cinematic. It is in no world, only the camera knows it, and the
 * real player does not move. It has to be a player: only the eyes of a player may choose how wide they see.
 */
final class Eye extends RemotePlayer {
	private float fov = 70;

	Eye(ClientLevel level) {
		super(level, new GameProfile(UUID.nameUUIDFromBytes("protostar:eye".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "eye"));
	}

	/** Where it is and what it sees, now. */
	void put(Vec3 place, Vec3 towards, float fov) {
		this.fov = fov;
		Vec3 feet = place.subtract(0, getEyeHeight(), 0);
		setPosRaw(feet.x, feet.y, feet.z);
		xo = xOld = feet.x;
		yo = yOld = feet.y;
		zo = zOld = feet.z;
		double flat = Math.sqrt(towards.x * towards.x + towards.z * towards.z);
		setYRot((float) (Math.toDegrees(Math.atan2(towards.z, towards.x)) - 90));
		setXRot((float) -Math.toDegrees(Math.atan2(towards.y, flat)));
		yRotO = getYRot();
		xRotO = getXRot();
	}

	/** Asked by the camera for each picture, before it takes the place: the only moment when both can be exact. */
	@Override
	public float getViewYRot(float partialTick) {
		Cinema.aim(partialTick);
		return getYRot();
	}

	@Override
	public float getViewXRot(float partialTick) {
		return getXRot();
	}

	@Override
	public float getFieldOfViewModifier(boolean firstPerson, float effectScale) {
		return fov / Minecraft.getInstance().options.fov().get();
	}

	@Override
	public boolean isSpectator() {
		return true;
	}
}

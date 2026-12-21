package fr.vyral.protostar.client.datagen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.data.models.model.ModelInstance;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

/**
 * Builds block models out of boxes, in pixels from 0 to 16.
 * A face without explicit UV shows the part of the texture found at its own position,
 * so one 16x16 drawing can cover a whole set of boxes without stretching.
 */
final class BoxModel implements ModelInstance {
	private final Map<String, Identifier> textures = new LinkedHashMap<>();
	private final List<Box> boxes = new ArrayList<>();

	BoxModel texture(String key, Identifier texture) {
		textures.put(key, texture);
		return this;
	}

	/** Adds a box with the same texture on its six faces. */
	BoxModel box(double x1, double y1, double z1, double x2, double y2, double z2, String texture) {
		return box(x1, y1, z1, x2, y2, z2, box -> box.all(texture));
	}

	BoxModel box(double x1, double y1, double z1, double x2, double y2, double z2, Consumer<Box> faces) {
		return box(new double[] {x1, y1, z1}, new double[] {x2, y2, z2}, faces);
	}

	BoxModel box(double[] from, double[] to, Consumer<Box> faces) {
		Box box = new Box(from, to);
		faces.accept(box);
		boxes.add(box);
		return this;
	}

	@Override
	public JsonElement get() {
		JsonObject model = new JsonObject();
		model.addProperty("parent", "minecraft:block/block");
		JsonObject textureJson = new JsonObject();
		textures.forEach((key, id) -> textureJson.addProperty(key, id.toString()));
		model.add("textures", textureJson);
		JsonArray elements = new JsonArray();
		boxes.forEach(box -> elements.add(box.toJson()));
		model.add("elements", elements);
		return model;
	}

	static final class Box {
		private final double[] from;
		private final double[] to;
		private final Map<Direction, JsonObject> faces = new LinkedHashMap<>();

		private Box(double[] from, double[] to) {
			this.from = from;
			this.to = to;
		}

		Box all(String texture) {
			for (Direction direction : Direction.values()) {
				face(direction, texture);
			}
			return this;
		}

		Box face(Direction direction, String texture) {
			JsonObject face = new JsonObject();
			face.addProperty("texture", "#" + texture);
			if (touchesBlockEdge(direction)) {
				face.addProperty("cullface", direction.getSerializedName());
			}
			faces.put(direction, face);
			return this;
		}

		/** A face showing a chosen part of the texture instead of the one found at its position. */
		Box face(Direction direction, String texture, double u1, double v1, double u2, double v2) {
			face(direction, texture);
			faces.get(direction).add("uv", array(u1, v1, u2, v2));
			return this;
		}

		/** Leaves out faces that can never be seen. */
		Box without(Direction... directions) {
			for (Direction direction : directions) {
				faces.remove(direction);
			}
			return this;
		}

		private boolean touchesBlockEdge(Direction direction) {
			int axis = direction.getAxis().ordinal();
			return direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? to[axis] == 16 : from[axis] == 0;
		}

		private JsonObject toJson() {
			JsonObject json = new JsonObject();
			json.add("from", array(from));
			json.add("to", array(to));
			JsonObject facesJson = new JsonObject();
			faces.forEach((direction, face) -> facesJson.add(direction.getSerializedName(), face));
			json.add("faces", facesJson);
			return json;
		}

		private static JsonArray array(double... values) {
			JsonArray array = new JsonArray();
			for (double value : values) {
				array.add(value);
			}
			return array;
		}
	}
}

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
	private boolean ambientOcclusion = true;
	private final JsonObject displays = new JsonObject();

	BoxModel texture(String key, Identifier texture) {
		textures.put(key, texture);
		return this;
	}

	/** Without it, a machine looks the same whether it gives light or not, and what glows is never dimmed. */
	BoxModel ambientOcclusion(boolean enabled) {
		ambientOcclusion = enabled;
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

	/** How an item is held or shown in one situation: rotation in degrees, translation in pixels, and size. */
	BoxModel display(String situation, double[] rotation, double[] translation, double scale) {
		return display(situation, rotation, translation, new double[] {scale, scale, scale});
	}

	/** The same, stretched differently along each axis. */
	BoxModel display(String situation, double[] rotation, double[] translation, double[] scale) {
		JsonObject transform = new JsonObject();
		transform.add("rotation", Box.array(rotation));
		transform.add("translation", Box.array(translation));
		transform.add("scale", Box.array(scale));
		displays.add(situation, transform);
		return this;
	}

	@Override
	public JsonElement get() {
		JsonObject model = new JsonObject();
		model.addProperty("parent", "minecraft:block/block");
		if (!ambientOcclusion) {
			model.addProperty("ambientocclusion", false);
		}
		JsonObject textureJson = new JsonObject();
		textures.forEach((key, id) -> textureJson.addProperty(key, id.toString()));
		model.add("textures", textureJson);
		JsonArray elements = new JsonArray();
		boxes.forEach(box -> elements.add(box.toJson()));
		model.add("elements", elements);
		if (!displays.isEmpty()) {
			model.add("display", displays);
		}
		return model;
	}

	static final class Box {
		private final double[] from;
		private final double[] to;
		private final double[] shift = new double[3];
		private final Map<Direction, JsonObject> faces = new LinkedHashMap<>();
		private int emission;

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
			return face(direction, texture, u1, v1, u2, v2, 0);
		}

		Box face(Direction direction, String texture, double u1, double v1, double u2, double v2, int rotation) {
			face(direction, texture);
			JsonObject face = faces.get(direction);
			face.add("uv", array(u1, v1, u2, v2));
			if (rotation != 0) {
				face.addProperty("rotation", rotation);
			}
			return this;
		}

		/** The first colour of the item is painted over these faces. */
		Box tinted() {
			faces.values().forEach(face -> face.addProperty("tintindex", 0));
			return this;
		}

		/** Leaves out faces that can never be seen. */
		Box without(Direction... directions) {
			for (Direction direction : directions) {
				faces.remove(direction);
			}
			return this;
		}

		/** Takes the texture as if the box were moved by this much. */
		Box drawnAt(double x, double y, double z) {
			shift[0] = x;
			shift[1] = y;
			shift[2] = z;
			return this;
		}

		/** Glows in the dark, from 0 to 15. */
		Box glowing(int level) {
			emission = level;
			return this;
		}

		private boolean touchesBlockEdge(Direction direction) {
			int axis = direction.getAxis().ordinal();
			return direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? to[axis] == 16 : from[axis] == 0;
		}

		private JsonArray projectedUv(Direction direction) {
			double x1 = from[0] + shift[0];
			double y1 = from[1] + shift[1];
			double z1 = from[2] + shift[2];
			double x2 = to[0] + shift[0];
			double y2 = to[1] + shift[1];
			double z2 = to[2] + shift[2];
			return switch (direction) {
				case NORTH -> array(16 - x2, 16 - y2, 16 - x1, 16 - y1);
				case SOUTH -> array(x1, 16 - y2, x2, 16 - y1);
				case WEST -> array(z1, 16 - y2, z2, 16 - y1);
				case EAST -> array(16 - z2, 16 - y2, 16 - z1, 16 - y1);
				case UP -> array(x1, z1, x2, z2);
				case DOWN -> array(x1, 16 - z2, x2, 16 - z1);
			};
		}

		private JsonObject toJson() {
			JsonObject json = new JsonObject();
			json.add("from", array(from));
			json.add("to", array(to));
			if (emission > 0) {
				json.addProperty("light_emission", emission);
				// Light has no dark side: every face is as bright as the top one.
				json.addProperty("shade_direction_override", "up");
			}
			JsonObject facesJson = new JsonObject();
			faces.forEach((direction, face) -> {
				if (!face.has("uv")) {
					face.add("uv", projectedUv(direction));
				}
				facesJson.add(direction.getSerializedName(), face);
			});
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

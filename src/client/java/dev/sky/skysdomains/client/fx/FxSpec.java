package dev.sky.skysdomains.client.fx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;

/**
 * How a kind of fx particle looks and moves. Parsed from the JSON of an {@code fx} action or an
 * object's {@code fx_trail}; shared by every particle it spawns (immutable).
 */
public final class FxSpec {
	public FxSprite sprite = FxSprite.SOFT;
	/** Lifetime in ticks, random between the two. */
	public int lifeMin = 30;
	public int lifeMax = 50;
	/** Size in blocks at birth / death (quad edge). */
	public float size0 = 0.3F;
	public float size1 = 0.1F;
	public int color0 = 0xFFFFFF;
	public int color1 = 0xFFFFFF;
	public float alpha0 = 1.0F;
	public float alpha1 = 0.0F;
	/** Additive (light) or alpha blended (smoke, debris). */
	public boolean additive = true;
	/** Blocks per tick squared, positive = falls, negative = rises. */
	public float gravity;
	/** Velocity kept per tick (1 = none lost). */
	public float drag = 0.97F;
	/** Pseudo-random wobble strength. */
	public float turbulence;
	/** Degrees per tick; 0 = none, random sign. */
	public float spin;
	/** Stretch the quad along the velocity (0 = round sprite, 1 = streak). */
	public float stretch;
	/** Extra soft halo behind the sprite (multiple of size, 0 = none). */
	public float glow;
	/** Ribbon trail length in ticks (0 = none). */
	public int trail;
	public float trailWidth = 0.6F;
	/** Ticks to fade in (0 = pops in). */
	public int fadeIn = 2;
	/** Spawn velocity scale and random extra spread for trails emitted by scene objects. */
	public float velocityScale = 1.0F;

	public static FxSpec parse(JsonObject json) {
		FxSpec spec = new FxSpec();
		spec.sprite = FxSprite.parse(str(json, "sprite", "soft"), FxSprite.SOFT);
		float[] life = range(json, "life", 30, 50);
		spec.lifeMin = Math.max(1, (int) life[0]);
		spec.lifeMax = Math.max(spec.lifeMin, (int) life[1]);
		float[] size = range(json, "size", 0.3F, 0.1F);
		spec.size0 = size[0];
		spec.size1 = size[1];
		spec.color0 = color(json, "color", 0xFFFFFF);
		spec.color1 = color(json, "color_to", spec.color0);
		float[] alpha = range(json, "alpha", 1.0F, 0.0F);
		spec.alpha0 = alpha[0];
		spec.alpha1 = alpha[1];
		spec.additive = !json.has("additive") || json.get("additive").getAsBoolean();
		spec.gravity = number(json, "gravity", 0.0F);
		spec.drag = number(json, "drag", 0.97F);
		spec.turbulence = number(json, "turbulence", 0.0F);
		spec.spin = number(json, "spin", 0.0F);
		spec.stretch = number(json, "stretch", 0.0F);
		spec.glow = number(json, "glow", 0.0F);
		spec.trail = (int) number(json, "trail", 0);
		spec.trailWidth = number(json, "trail_width", 0.6F);
		spec.fadeIn = (int) number(json, "fade_in", 2);
		spec.velocityScale = number(json, "velocity_scale", 1.0F);
		return spec;
	}

	/** Accepts {@code key: x} (both ends) or {@code key: [a, b]}. */
	private static float[] range(JsonObject json, String key, float a, float b) {
		JsonElement element = json.get(key);
		if (element == null || element.isJsonNull()) return new float[]{a, b};
		if (element.isJsonArray()) {
			JsonArray array = element.getAsJsonArray();
			if (array.size() >= 2) return new float[]{array.get(0).getAsFloat(), array.get(1).getAsFloat()};
			if (array.size() == 1) return new float[]{array.get(0).getAsFloat(), array.get(0).getAsFloat()};
			return new float[]{a, b};
		}
		float value = element.getAsFloat();
		return new float[]{value, value};
	}

	private static String str(JsonObject json, String key, String fallback) {
		JsonElement element = json.get(key);
		return element == null || element.isJsonNull() ? fallback : element.getAsString();
	}

	private static float number(JsonObject json, String key, float fallback) {
		JsonElement element = json.get(key);
		return element == null || element.isJsonNull() ? fallback : element.getAsFloat();
	}

	private static int color(JsonObject json, String key, int fallback) {
		JsonElement element = json.get(key);
		if (element == null || element.isJsonNull()) return fallback;
		if (element.getAsJsonPrimitive().isNumber()) return element.getAsInt();
		String text = element.getAsString().trim().toLowerCase(Locale.ROOT);
		if (text.startsWith("#")) text = text.substring(1);
		if (text.startsWith("0x")) text = text.substring(2);
		try {
			return (int) Long.parseLong(text, 16) & 0xFFFFFF;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}
}

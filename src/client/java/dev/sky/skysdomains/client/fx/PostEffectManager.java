package dev.sky.skysdomains.client.fx;

import dev.sky.skysdomains.SkysDomains;
import dev.sky.skysdomains.config.ConfigManager;
import dev.sky.skysdomains.config.SkysDomainsConfig;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Post-processing via the vanilla data-driven post-effect pipeline (requested each frame through
 * {@code GameRendererPostEffectMixin}; {@code assets/skysdomains/post_effect/<name>.json} + GLSL
 * under {@code shaders/post}). Several chains can run per frame, in this order:
 *
 * <ol>
 *   <li>the colour grade of the domain the camera is inside ({@code grade_*}),</li>
 *   <li>bloom while any domain is visible ({@code bloom_soft}, {@code bloom}, {@code bloom_strong}),</li>
 *   <li>the effects requested by sequences: {@code invert}, {@code desaturate}, {@code chromatic},
 *       {@code radial_blur}, {@code heat}, {@code impact_*}. Timed ones expire on their own, untimed
 *       ones end with their domain.</li>
 * </ol>
 *
 * <p>Falls back to overlay-only behaviour (a soft flash for {@code invert}) when the accessibility
 * option "reduced flashes" is on. Bloom and grading can be switched off in {@code visuals}.
 */
public final class PostEffectManager {
	private static final PostEffectManager INSTANCE = new PostEffectManager();

	private record Active(String name, int remaining) {
	}

	private record Base(@Nullable String grade, @Nullable String bloom) {
	}

	private final Map<UUID, Active> active = new LinkedHashMap<>();
	private final Map<UUID, Base> bases = new LinkedHashMap<>();
	private final Set<UUID> cameraInside = new HashSet<>();

	private PostEffectManager() {
	}

	public static PostEffectManager get() {
		return INSTANCE;
	}

	public void invert(int ticks) {
		if (ConfigManager.get().accessibility.reducedFlashes) {
			OverlayManager.get().flash(0xFFFFFF, 1, Math.max(4, ticks * 2));
			return;
		}
		apply(new UUID(0L, 0L), "invert", Math.max(1, ticks));
	}

	/** {@code ticks} 0 = until {@link #clearDomain(UUID)}. */
	public void apply(UUID domain, String name, int ticks) {
		active.remove(domain);
		active.put(domain, new Active(name, ticks));
	}

	/** Grade / bloom of a domain, kept until {@link #removeDomain(UUID)} (after the close animation). */
	public void setBase(UUID domain, @Nullable String grade, @Nullable String bloom) {
		if (grade == null && bloom == null) {
			bases.remove(domain);
		} else {
			bases.put(domain, new Base(grade, bloom));
		}
	}

	/** Whether the camera is inside that domain's sphere (decides if its grade applies). */
	public void setCameraInside(UUID domain, boolean inside) {
		if (inside) cameraInside.add(domain);
		else cameraInside.remove(domain);
	}

	/** Ends the sequence-requested effect of a domain (called when the domain starts closing). */
	public void clearDomain(UUID domain) {
		active.remove(domain);
	}

	/** Forgets everything about a domain (called when its close animation is over). */
	public void removeDomain(UUID domain) {
		active.remove(domain);
		bases.remove(domain);
		cameraInside.remove(domain);
	}

	public void clearAll() {
		active.clear();
		bases.clear();
		cameraInside.clear();
	}

	public void tick() {
		for (Map.Entry<UUID, Active> entry : active.entrySet().toArray(new Map.Entry[0])) {
			Active value = entry.getValue();
			if (value.remaining() > 0) {
				if (value.remaining() - 1 <= 0) {
					active.remove(entry.getKey());
				} else {
					active.put(entry.getKey(), new Active(value.name(), value.remaining() - 1));
				}
			}
		}
	}

	/** Called every frame by the GameRenderer mixin: appends the domain post effects in order. */
	public void collectRequested(List<Identifier> requested) {
		if (active.isEmpty() && bases.isEmpty()) return;
		SkysDomainsConfig.Visuals visuals = ConfigManager.get().visuals;
		Set<String> names = new LinkedHashSet<>();
		if (visuals.colorGrading) {
			for (Map.Entry<UUID, Base> entry : bases.entrySet()) {
				if (entry.getValue().grade() != null && cameraInside.contains(entry.getKey())) {
					names.clear();
					names.add(entry.getValue().grade()); // the innermost (last) domain wins
				}
			}
		}
		if (visuals.bloom) {
			String bloom = null;
			for (Base base : bases.values()) {
				if (base.bloom() != null) bloom = strongest(bloom, base.bloom());
			}
			if (bloom != null) names.add(bloom);
		}
		for (Active value : active.values()) names.add(value.name());
		for (String name : names) requested.add(SkysDomains.id(name));
	}

	private static String strongest(@Nullable String a, String b) {
		if (a == null) return b;
		return rank(b) > rank(a) ? b : a;
	}

	private static int rank(String bloom) {
		return switch (bloom) {
			case "bloom_strong" -> 3;
			case "bloom" -> 2;
			case "bloom_soft" -> 1;
			default -> 0;
		};
	}
}

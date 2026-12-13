package dev.sky.skysdomains.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.sky.skysdomains.SkysDomains;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The mod's own particle renderer: soft additive sprites from one sheet, size/colour/alpha over
 * lifetime, gravity, drag, turbulence, spin, velocity streaks, halos and ribbon trails. Thousands
 * of particles are emitted as plain quads through the vanilla submit collector, one draw per blend
 * mode. One instance per domain; simulated at 20 TPS, interpolated at render time.
 */
public final class FxSystem {
	public static final Identifier SHEET = SkysDomains.id("textures/fx/sheet.png");
	private static final int MAX_PARTICLES = 6000;
	private static final int FULL_BRIGHT = 0xF000F0;

	private final List<FxParticle> particles = new ArrayList<>();
	private final Random random = new Random();
	private int age;

	public int count() {
		return particles.size();
	}

	public void clear() {
		particles.clear();
	}

	public void emit(FxSpec spec, double x, double y, double z, double vx, double vy, double vz) {
		if (particles.size() >= MAX_PARTICLES) return;
		int life = spec.lifeMin + (spec.lifeMax > spec.lifeMin ? random.nextInt(spec.lifeMax - spec.lifeMin + 1) : 0);
		FxParticle p = new FxParticle(spec, x, y, z, vx * spec.velocityScale, vy * spec.velocityScale, vz * spec.velocityScale, life, random.nextFloat());
		p.pushTrail();
		particles.add(p);
	}

	// --- simulation ---------------------------------------------------------------------------

	public void tick() {
		age++;
		for (int i = particles.size() - 1; i >= 0; i--) {
			FxParticle p = particles.get(i);
			if (++p.age >= p.life) {
				particles.remove(i);
				continue;
			}
			FxSpec s = p.spec;
			p.px = p.x;
			p.py = p.y;
			p.pz = p.z;
			if (s.turbulence > 0) {
				double t = (age + p.seed * 97.0) * 0.21;
				double k = s.turbulence * 0.02;
				p.vx += Math.sin(t * 1.7 + p.y * 1.3 + p.seed * 6.28) * k;
				p.vy += Math.sin(t * 1.3 + p.x * 1.1 + p.seed * 3.1) * k * 0.6;
				p.vz += Math.cos(t * 1.9 + p.x * 0.9 + p.z * 0.7 + p.seed * 1.7) * k;
			}
			p.vy -= s.gravity;
			p.vx *= s.drag;
			p.vy *= s.drag;
			p.vz *= s.drag;
			p.x += p.vx;
			p.y += p.vy;
			p.z += p.vz;
			p.angle += p.spinSpeed;
			p.pushTrail();
		}
	}

	// --- rendering ----------------------------------------------------------------------------

	public void render(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camera, float partialTick) {
		if (particles.isEmpty()) return;
		boolean anyAdditive = false;
		boolean anyAlpha = false;
		for (FxParticle p : particles) {
			if (p.spec.additive) anyAdditive = true;
			else anyAlpha = true;
		}
		poseStack.pushPose();
		poseStack.translate(-camera.x, -camera.y, -camera.z);
		if (anyAlpha) {
			RenderType type = RenderTypes.entityTranslucentEmissive(SHEET);
			collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> emitAll(pose, buffer, camera, partialTick, false));
		}
		if (anyAdditive) {
			// "eyes": additive blend, no depth write, no lightmap: the classic glow-sprite setup.
			RenderType type = RenderTypes.eyes(SHEET);
			collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> emitAll(pose, buffer, camera, partialTick, true));
		}
		poseStack.popPose();
	}

	private void emitAll(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, float partialTick, boolean additive) {
		for (FxParticle p : particles) {
			if (p.spec.additive != additive) continue;
			emitParticle(pose, buffer, p, camera, partialTick, additive);
		}
	}

	private static void emitParticle(PoseStack.Pose pose, VertexConsumer buffer, FxParticle p, Vec3 camera, float partialTick, boolean additive) {
		FxSpec s = p.spec;
		float t = p.progress(partialTick);
		double x = p.px + (p.x - p.px) * partialTick;
		double y = p.py + (p.y - p.py) * partialTick;
		double z = p.pz + (p.z - p.pz) * partialTick;

		float size = (s.size0 + (s.size1 - s.size0) * t) * (0.8F + p.seed * 0.4F);
		float alpha = s.alpha0 + (s.alpha1 - s.alpha0) * t;
		if (s.fadeIn > 0) alpha *= Math.min(1.0F, (p.age + partialTick) / s.fadeIn);
		alpha *= 1.0F - smooth(Math.max(0.0F, (t - 0.75F) / 0.25F)); // always fade the last quarter
		if (alpha <= 0.002F || size <= 0.001F) return;
		int color = lerpColor(s.color0, s.color1, t);

		// Camera-facing basis.
		double dx = camera.x - x;
		double dy = camera.y - y;
		double dz = camera.z - z;
		double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (dist < 1.0E-4) return;
		Vec3 forward = new Vec3(dx / dist, dy / dist, dz / dist);
		Vec3 right;
		Vec3 up;
		if (s.stretch > 0) {
			// Streak: the quad's long axis follows the velocity.
			double speed = Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz);
			if (speed > 1.0E-4) {
				Vec3 axis = new Vec3(p.vx / speed, p.vy / speed, p.vz / speed);
				Vec3 side = forward.cross(axis);
				if (side.lengthSqr() < 1.0E-6) side = new Vec3(0, 1, 0).cross(forward);
				side = side.normalize();
				float length = (float) (size * (1.0 + s.stretch * speed * 20.0));
				right = axis.scale(length);
				up = side.scale(size * 0.5F);
				emitQuad(pose, buffer, x, y, z, right, up, forward, s.sprite, color, alpha, additive, 0.0F);
				return;
			}
		}
		Vec3 worldUp = Math.abs(forward.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
		right = worldUp.cross(forward).normalize();
		up = forward.cross(right).normalize();
		float angle = p.angle + p.spinSpeed * partialTick;
		if (s.glow > 0) {
			float glowSize = size * s.glow;
			emitQuad(pose, buffer, x, y, z, right.scale(glowSize), up.scale(glowSize), forward, FxSprite.SOFT, color, alpha * 0.45F, additive, 0.0F);
		}
		emitQuad(pose, buffer, x, y, z, right.scale(size), up.scale(size), forward, s.sprite, color, alpha, additive, angle);

		if (p.trail != null && p.trailCount > 1) {
			emitTrail(pose, buffer, p, camera, color, alpha, size, additive);
		}
	}

	private static void emitQuad(PoseStack.Pose pose, VertexConsumer buffer, double x, double y, double z, Vec3 right, Vec3 up, Vec3 normal,
								 FxSprite sprite, int color, float alpha, boolean additive, float angleDeg) {
		if (angleDeg != 0.0F) {
			double rad = Math.toRadians(angleDeg);
			double c = Math.cos(rad);
			double sn = Math.sin(rad);
			Vec3 r = right.scale(c).add(up.scale(sn));
			Vec3 u = up.scale(c).subtract(right.scale(sn));
			right = r;
			up = u;
		}
		int[] rgba = rgba(color, alpha, additive);
		float u0 = sprite.u0();
		float v0 = sprite.v0();
		float u1 = sprite.u1();
		float v1 = sprite.v1();
		vertex(pose, buffer, x - right.x + up.x, y - right.y + up.y, z - right.z + up.z, u0, v0, rgba, normal);
		vertex(pose, buffer, x - right.x - up.x, y - right.y - up.y, z - right.z - up.z, u0, v1, rgba, normal);
		vertex(pose, buffer, x + right.x - up.x, y + right.y - up.y, z + right.z - up.z, u1, v1, rgba, normal);
		vertex(pose, buffer, x + right.x + up.x, y + right.y + up.y, z + right.z + up.z, u1, v0, rgba, normal);
	}

	/** Ribbon through the stored past positions, tapering in width and alpha towards the tail. */
	private static void emitTrail(PoseStack.Pose pose, VertexConsumer buffer, FxParticle p, Vec3 camera, int color, float alpha, float size, boolean additive) {
		FxSpec s = p.spec;
		int n = p.trailCount;
		// Flat colour from the centre of the soft sprite so the ribbon has no visible texture seams.
		float uc = (FxSprite.SOFT.u0() + FxSprite.SOFT.u1()) * 0.5F;
		float vc = (FxSprite.SOFT.v0() + FxSprite.SOFT.v1()) * 0.5F;
		float du = (FxSprite.SOFT.u1() - FxSprite.SOFT.u0()) * 0.04F;
		double ax = p.x, ay = p.y, az = p.z;
		for (int i = 0; i < n - 1; i++) {
			double bx = p.trailX(i + 1), by = p.trailY(i + 1), bz = p.trailZ(i + 1);
			double sx = bx - ax, sy = by - ay, sz = bz - az;
			double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
			if (len < 1.0E-5) continue;
			Vec3 toCam = new Vec3(camera.x - ax, camera.y - ay, camera.z - az).normalize();
			Vec3 side = toCam.cross(new Vec3(sx / len, sy / len, sz / len));
			if (side.lengthSqr() < 1.0E-8) continue;
			side = side.normalize();
			float fa = 1.0F - (float) i / n;
			float fb = 1.0F - (float) (i + 1) / n;
			float wa = size * s.trailWidth * fa;
			float wb = size * s.trailWidth * fb;
			int[] ca = rgba(color, alpha * fa * 0.8F, additive);
			int[] cb = rgba(color, alpha * fb * 0.8F, additive);
			Vec3 normal = toCam;
			vertex(pose, buffer, ax + side.x * wa, ay + side.y * wa, az + side.z * wa, uc - du, vc - du, ca, normal);
			vertex(pose, buffer, ax - side.x * wa, ay - side.y * wa, az - side.z * wa, uc - du, vc + du, ca, normal);
			vertex(pose, buffer, bx - side.x * wb, by - side.y * wb, bz - side.z * wb, uc + du, vc + du, cb, normal);
			vertex(pose, buffer, bx + side.x * wb, by + side.y * wb, bz + side.z * wb, uc + du, vc - du, cb, normal);
			ax = bx;
			ay = by;
			az = bz;
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, double x, double y, double z, float u, float v, int[] rgba, Vec3 normal) {
		buffer.addVertex(pose, (float) x, (float) y, (float) z).setColor(rgba[0], rgba[1], rgba[2], rgba[3]).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
	}

	/** Additive blending ignores alpha, so the fade is baked into the colour (premultiplied). */
	private static int[] rgba(int color, float alpha, boolean additive) {
		float a = Math.min(1.0F, alpha);
		int r = (color >> 16) & 0xFF;
		int g = (color >> 8) & 0xFF;
		int b = color & 0xFF;
		if (additive) {
			return new int[]{(int) (r * a), (int) (g * a), (int) (b * a), 255};
		}
		return new int[]{r, g, b, (int) (a * 255.0F)};
	}

	private static int lerpColor(int a, int b, float t) {
		if (a == b) return a;
		int r = (int) (((a >> 16) & 0xFF) + ((((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t));
		int g = (int) (((a >> 8) & 0xFF) + ((((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t));
		int bl = (int) ((a & 0xFF) + (((b & 0xFF) - (a & 0xFF)) * t));
		return (r << 16) | (g << 8) | bl;
	}

	private static float smooth(float t) {
		t = Math.max(0.0F, Math.min(1.0F, t));
		return t * t * (3.0F - 2.0F * t);
	}
}

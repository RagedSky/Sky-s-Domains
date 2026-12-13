package dev.sky.skysdomains.client.fx;

import dev.sky.skysdomains.client.animation.Easing;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The cast camera: for a short while the camera leaves the player's eyes and flies along a path of
 * shots (pull back, orbit, swing back into the eyes). Shot positions are given in the player's
 * frame at the start of the cinematic (x right, y up, z forward, in blocks, relative to the eyes),
 * so the move looks the same whichever way the player faces. The path is applied by
 * {@code CameraCinematicMixin} after vanilla has computed the camera; the camera is switched to a
 * third-person type meanwhile so the player model is visible and no first-person hand floats around.
 */
public final class CinematicCamera {
	private static final CinematicCamera INSTANCE = new CinematicCamera();

	/** One keyframe. {@code pos} null = the player's eyes with the player's own view direction. */
	public record Shot(int tick, @Nullable Vec3 pos, String look, float fov, Easing easing) {
	}

	public record Pose(Vec3 pos, float yaw, float pitch) {
	}

	private List<Shot> shots = List.of();
	private int duration;
	private int age;
	private boolean active;
	private float frameYaw;
	private Vec3 center = Vec3.ZERO;
	@Nullable
	private CameraType restoreType;
	private float fovOffset;

	private CinematicCamera() {
	}

	public static CinematicCamera get() {
		return INSTANCE;
	}

	public boolean isActive() {
		return active;
	}

	/** Extra FOV (degrees) requested by the current shot, read by {@link CameraEffects}. */
	public float fovOffset() {
		return active ? fovOffset : 0.0F;
	}

	public void start(List<Shot> shots, int duration, Vec3 center) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || shots.isEmpty()) return;
		stop();
		this.shots = shots;
		this.duration = Math.max(1, duration);
		this.age = 0;
		this.center = center;
		this.frameYaw = client.player.getYRot();
		this.restoreType = client.options.getCameraType();
		client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		this.active = true;
	}

	public void stop() {
		if (!active) return;
		active = false;
		fovOffset = 0.0F;
		if (restoreType != null) {
			Minecraft.getInstance().options.setCameraType(restoreType);
			restoreType = null;
		}
	}

	public void tick() {
		if (!active) return;
		if (++age >= duration) stop();
	}

	/** Camera pose for this frame, or null to keep vanilla's camera. */
	@Nullable
	public Pose compute(Entity entity, float partialTick) {
		if (!active || shots.isEmpty()) return null;
		float time = Math.min(duration, age + partialTick);
		Shot a = shots.get(0);
		Shot b = shots.get(shots.size() - 1);
		for (int i = 0; i < shots.size() - 1; i++) {
			if (time >= shots.get(i).tick() && time <= shots.get(i + 1).tick()) {
				a = shots.get(i);
				b = shots.get(i + 1);
				break;
			}
		}
		float span = Math.max(1, b.tick() - a.tick());
		float u = b == a ? 1.0F : Mth.clamp((time - a.tick()) / span, 0.0F, 1.0F);
		float t = b.easing().apply(u);

		Pose pa = poseOf(a, entity, partialTick);
		Pose pb = poseOf(b, entity, partialTick);
		Vec3 pos = pa.pos().lerp(pb.pos(), t);
		float yaw = Mth.rotLerp(t, pa.yaw(), pb.yaw());
		float pitch = Mth.lerp(t, pa.pitch(), pb.pitch());
		fovOffset = Mth.lerp(t, a.fov(), b.fov());
		pos = clip(entity, entity.getEyePosition(partialTick), pos);
		return new Pose(pos, yaw, pitch);
	}

	private Pose poseOf(Shot shot, Entity entity, float partialTick) {
		Vec3 eye = entity.getEyePosition(partialTick);
		if (shot.pos() == null) {
			return new Pose(eye, entity.getViewYRot(partialTick), entity.getViewXRot(partialTick));
		}
		// Player frame: x right, y up, z forward (Minecraft yaw: 0 = +Z, 90 = -X).
		double yawRad = Math.toRadians(frameYaw);
		double fx = -Math.sin(yawRad);
		double fz = Math.cos(yawRad);
		double rx = -fz;
		double rz = fx;
		Vec3 pos = new Vec3(eye.x + rx * shot.pos().x + fx * shot.pos().z, eye.y + shot.pos().y, eye.z + rz * shot.pos().x + fz * shot.pos().z);
		Vec3 target = switch (shot.look()) {
			case "center" -> center;
			case "forward" -> pos.add(fx, 0.0, fz);
			default -> eye.subtract(0.0, 0.35, 0.0); // the player's chest
		};
		Vec3 dir = target.subtract(pos);
		double horizontal = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
		float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
		float pitch = (float) -Math.toDegrees(Math.atan2(dir.y, horizontal));
		return new Pose(pos, yaw, pitch);
	}

	/** Keeps the camera out of walls: stop just before the first block between the eyes and the wanted position. */
	private static Vec3 clip(Entity entity, Vec3 from, Vec3 to) {
		if (entity.level() == null) return to;
		BlockHitResult hit = entity.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
		if (hit.getType() != HitResult.Type.BLOCK) return to;
		Vec3 back = from.subtract(to);
		double len = back.length();
		if (len < 1.0E-4) return to;
		return hit.getLocation().add(back.scale(Math.min(0.35, len) / len));
	}
}

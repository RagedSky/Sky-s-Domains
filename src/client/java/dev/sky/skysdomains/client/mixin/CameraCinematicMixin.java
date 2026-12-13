package dev.sky.skysdomains.client.mixin;

import dev.sky.skysdomains.client.fx.CinematicCamera;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * After vanilla has placed the camera for this frame, the cast cinematic (if one runs) moves it
 * along its path and marks it detached so the local player is rendered.
 */
@Mixin(Camera.class)
abstract class CameraCinematicMixin {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setPosition(Vec3 pos);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	public abstract Entity entity();

	@Shadow
	public abstract float getCameraEntityPartialTicks(DeltaTracker deltaTracker);

	@Inject(method = "update", at = @At("TAIL"))
	private void skysdomains$cinematic(DeltaTracker deltaTracker, CallbackInfo ci) {
		CinematicCamera cinematic = CinematicCamera.get();
		if (!cinematic.isActive()) return;
		Entity entity = entity();
		if (entity == null) return;
		CinematicCamera.Pose pose = cinematic.compute(entity, getCameraEntityPartialTicks(deltaTracker));
		if (pose == null) return;
		setPosition(pose.pos());
		setRotation(pose.yaw(), pose.pitch());
		this.detached = true;
	}
}

package dev.sky.skysdomains.client.fx;

/** One live fx particle. Positions are absolute world coordinates. */
final class FxParticle {
	final FxSpec spec;
	double x, y, z;
	double px, py, pz;
	double vx, vy, vz;
	int age;
	final int life;
	/** Per-particle random 0..1 for size/turbulence variation. */
	final float seed;
	float angle;
	final float spinSpeed;
	/** Ring buffer of past positions (x, y, z per entry) for ribbon trails. */
	final double[] trail;
	int trailCount;
	int trailHead;

	FxParticle(FxSpec spec, double x, double y, double z, double vx, double vy, double vz, int life, float seed) {
		this.spec = spec;
		this.x = this.px = x;
		this.y = this.py = y;
		this.z = this.pz = z;
		this.vx = vx;
		this.vy = vy;
		this.vz = vz;
		this.life = life;
		this.seed = seed;
		this.angle = seed * 360.0F;
		this.spinSpeed = spec.spin == 0 ? 0 : spec.spin * (seed < 0.5F ? -1 : 1) * (0.6F + seed * 0.8F);
		this.trail = spec.trail > 0 ? new double[spec.trail * 3] : null;
	}

	/** Life fraction 0..1 at render time. */
	float progress(float partialTick) {
		return Math.min(1.0F, (age + partialTick) / life);
	}

	void pushTrail() {
		if (trail == null) return;
		int n = trail.length / 3;
		trail[trailHead * 3] = x;
		trail[trailHead * 3 + 1] = y;
		trail[trailHead * 3 + 2] = z;
		trailHead = (trailHead + 1) % n;
		if (trailCount < n) trailCount++;
	}

	/** i = 0 is the newest stored point. */
	double trailX(int i) {
		return trail[index(i) * 3];
	}

	double trailY(int i) {
		return trail[index(i) * 3 + 1];
	}

	double trailZ(int i) {
		return trail[index(i) * 3 + 2];
	}

	private int index(int i) {
		int n = trail.length / 3;
		return ((trailHead - 1 - i) % n + n) % n;
	}
}

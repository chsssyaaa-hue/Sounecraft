package dev.sounecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;

/** Particles around the player on the beat. Client side only: nothing in the world changes. */
final class Concert {
	private static float lastPosition;
	private static long lastFirework;

	private Concert() {
	}

	static void tick(Minecraft client, LocalPlayer player) {
		float position = player.position();
		float from = lastPosition;
		lastPosition = position;
		ClientLevel level = client.level;
		if (!Settings.on(Settings.Key.CONCERT) || level == null || client.player == null || client.isPaused()
				|| !player.isPlaying() || position <= from || position - from > 0.5f) {
			return;
		}
		float beat = player.beats().between(from, position);
		if (beat <= 0) {
			return;
		}
		int amount = switch (Settings.get(Settings.Key.CONCERT_POWER)) {
			case "Low" -> 4;
			case "High" -> 20;
			default -> 10;
		};
		ThreadLocalRandom random = ThreadLocalRandom.current();
		Vec3 centre = client.player.position();
		for (int i = 0; i < Math.round(amount * beat); i++) {
			double angle = random.nextDouble(Math.PI * 2);
			double radius = 2.5 + random.nextDouble(4);
			double x = centre.x + Math.cos(angle) * radius;
			double y = centre.y + 0.3 + random.nextDouble(2.5);
			double z = centre.z + Math.sin(angle) * radius;
			level.addParticle(new DustParticleOptions(colour(random), 1.2f + beat), x, y, z, 0, 0, 0);
			if (i % 4 == 0) {
				// For note particles the x speed picks the colour.
				level.addParticle(ParticleTypes.NOTE, x, y + 0.5, z, random.nextDouble(), 0, 0);
			}
		}

		long now = System.nanoTime();
		if (beat >= 0.99f && now - lastFirework > 4_000_000_000L) {
			lastFirework = now;
			firework(level, client, random, amount * 4);
		}
	}

	private static void firework(ClientLevel level, Minecraft client, ThreadLocalRandom random, int sparks) {
		// Somewhere in the sky ahead of the player.
		double yaw = client.player.getYRot() + random.nextDouble(-50, 50);
		Vec3 ahead = Vec3.directionFromRotation(0, (float) yaw).scale(14);
		Vec3 centre = client.player.position().add(ahead).add(0, 9 + random.nextDouble(5), 0);
		int colour = colour(random);
		for (int i = 0; i < sparks; i++) {
			Vec3 way = Vec3.directionFromRotation((float) random.nextDouble(-90, 90), (float) random.nextDouble(360));
			level.addParticle(ParticleTypes.END_ROD, centre.x, centre.y, centre.z,
					way.x * 0.22, way.y * 0.22, way.z * 0.22);
			double reach = 1 + random.nextDouble(2);
			level.addParticle(new DustParticleOptions(colour, 2.5f), centre.x + way.x * reach,
					centre.y + way.y * reach, centre.z + way.z * reach, 0, 0, 0);
		}
	}

	/** The cover's colour when there is one, otherwise any bright colour. */
	private static int colour(ThreadLocalRandom random) {
		int cover = CoverArt.accent();
		return (cover != 0 && random.nextInt(4) != 0 ? cover : BeatMap.bright(random.nextFloat(), 0.7f)) & 0xFFFFFF;
	}
}

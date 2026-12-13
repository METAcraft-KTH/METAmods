package se.metacraft.winter_dungeons.mc.minion;

import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.mc.boss.KrampusEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Cursed Reindeer: heavy; Antler Gore (charge, impale, throw), Stampede (ghosts run across a straight path). */
final class MinionReindeer extends KrampusMinion {
	private static final double GORE_SPEED = 0.75;

	private Vec3 chargeFrom = Vec3.ZERO;
	private Vec3 last = Vec3.ZERO;
	private ServerPlayer impaled;

	MinionReindeer(ServerLevel level, MinionHost host, boolean strong) {
		super(level, host, MinionKind.REINDEER, strong);
	}

	@Override
	boolean tryAct(ServerLevel level, double distance) {
		boolean sees = hasLineOfSight(prey);
		if (distance > 5 && distance < 22 && sees && ready("stampede", 260)) {
			begin("stampede", "stampede");
			sound(level, "entity.horse.angry", 2f, 0.5f);
		} else if (distance > 4 && distance < 15 && sees && ready("gore", 150)) {
			begin("gore", "antler_gore_start");
			sound(level, "entity.goat.prepare_ram", 2f, 0.6f);
		} else if (distance < 3.2 && sees && ready("butt", 24)) {
			begin("butt", "basic_attack");
		} else {
			return false;
		}
		return true;
	}

	@Override
	protected void act(ServerLevel level, List<ServerPlayer> foes, String action, int tick) {
		switch (action) {
			case "butt" -> {
				hold();
				if (tick < 7) {
					facePrey(14);
				} else if (tick >= 8 && tick <= 9) {
					for (ServerPlayer player : foes) {
						if (inCone(player, 3.6, 55) && struck.add(player.getUUID()) && strike(level, player, 0.9)) {
							KrampusEffects.throwBack(player, position(), 0.8, 0.3);
							sound(level, "entity.goat.ram_impact", 1.2f, 0.9f);
						}
					}
				}
				if (over()) {
					done(8);
				}
			}
			case "gore" -> {
				hold();
				if (tick < 14) {
					facePrey(14); // then it locks
				}
				if (tick % 5 == 0) {
					level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 5, 0.4, 0.1, 0.4, 0.03);
					sound(level, "entity.horse.step", 1.5f, 0.6f);
				}
				if (over()) {
					chargeFrom = position();
					last = position();
					begin("run", "antler_gore_loop");
				}
			}
			case "run" -> run(level, foes, tick);
			case "toss" -> toss(level, tick);
			case "stampede" -> stampede(level, tick);
			default -> {
				hold();
				if (over()) {
					done(14);
				}
			}
		}
	}

	private void run(ServerLevel level, List<ServerPlayer> foes, int tick) {
		double moved = position().subtract(last).horizontalDistance();
		last = position();
		if (tick % 4 == 0) {
			sound(level, "entity.horse.gallop", 1.5f, 0.7f);
		}
		for (ServerPlayer player : foes) {
			if (getBoundingBox().inflate(0.6, 0.2, 0.6).expandTowards(ahead(1.2)).intersects(player.getBoundingBox())) {
				impaled = player;
				sound(level, "item.trident.hit", 1.5f, 0.6f);
				begin("toss", "antler_gore_hit");
				return;
			}
		}
		if (tick > 4 && moved < GORE_SPEED * 0.3 || position().subtract(chargeFrom).horizontalDistance() > 17
				|| tick > 40 || !floorAhead(level)) {
			hold();
			begin("miss", "antler_gore_hit");
			return;
		}
		rush(GORE_SPEED);
	}

	/** Impaled on the antlers for a moment, then thrown backward. */
	private void toss(ServerLevel level, int tick) {
		hold();
		if (impaled != null && impaled.isAlive() && impaled.level() == level && flatDistance(impaled) < 4) {
			if (tick < 4) {
				KrampusEffects.throwBack(impaled, impaled.position(), 0, 0.05);
			} else if (tick == 4) {
				strike(level, impaled, 1.3);
				KrampusEffects.throwBack(impaled, impaled.position().subtract(ahead(1)), 1.2, 0.85);
				sound(level, "entity.goat.ram_impact", 2f, 0.6f);
				impaled = null;
			}
		}
		if (over()) {
			impaled = null;
			done(14);
		}
	}

	private void stampede(ServerLevel level, int tick) {
		hold();
		int ghosts = strong ? 5 : 3;
		if (tick < 14) {
			facePrey(12);
		}
		if (tick >= 4 && tick < 22 && tick % 3 == 0) {
			// The lanes they will run along.
			for (int lane = 0; lane < ghosts; lane++) {
				Vec3 start = lane(lane, ghosts);
				for (int i = 0; i < 24; i += 2) {
					Vec3 at = start.add(ahead(i));
					KrampusEffects.dot(level, ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y + 0.2, at.z);
				}
			}
		}
		if (tick == 22) {
			sound(level, "item.mace.smash_ground", 2f, 0.6f);
			sound(level, "particle.soul_escape", 4f, 0.5f);
			sound(level, "entity.horse.gallop", 3f, 0.5f);
			Set<UUID> hit = new HashSet<>();
			for (int lane = 0; lane < ghosts; lane++) {
				host.props().ghost(level, this, lane(lane, ghosts).subtract(ahead(3)), facing, damage(0.9), size(), hit);
			}
		}
		if (over()) {
			done(16);
		}
	}

	private Vec3 lane(int lane, int lanes) {
		Vec3 ahead = ahead(1);
		return position().add(new Vec3(-ahead.z, 0, ahead.x).scale((lane - (lanes - 1) / 2.0) * 2.3));
	}

	@Override
	double near() {
		return 0;
	}

	@Override
	double far() {
		return 2.6;
	}

	@Override
	protected String moveAnimation(boolean fast) {
		return fast ? "run" : "walk";
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.SKELETON_HORSE_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.SKELETON_HORSE_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.SKELETON_HORSE_DEATH;
	}
}

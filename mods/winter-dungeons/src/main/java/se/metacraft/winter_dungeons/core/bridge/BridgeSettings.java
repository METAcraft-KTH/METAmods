package se.metacraft.winter_dungeons.core.bridge;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawPlace;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawRun;
import se.metacraft.winter_dungeons.core.presents.PresentSpots;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What only Room 2 needs (SPEC.md section 16). Unset parts are {@code null} or left out. Immutable; change it through
 * {@link Dungeon}.
 *
 * @param snowmen     where the Evil Snowmen stand, by number (from 1)
 * @param farPos1     corner of the far-side box: somebody in it ends the snowmen's immunity to projectiles
 * @param boundsPos1  corner of the bridge's box: leaving it downwards is falling off
 * @param jigsaws     where the small jigsaws can be, number 1 first
 * @param finalJigsaw where the big one is
 * @param presents    where presents can be, number 1 first
 */
public record BridgeSettings(Map<Integer, Point> snowmen, BlockLocation farPos1, BlockLocation farPos2,
		BlockLocation boundsPos1, BlockLocation boundsPos2, List<JigsawPlace> jigsaws, JigsawPlace finalJigsaw,
		List<Point> presents) {
	public static final BridgeSettings NONE = new BridgeSettings(Map.of(), null, null, null, null, List.of(), null,
			List.of());
	/** Always this many, whatever the party size. */
	public static final int SNOWMEN = 3;

	public BridgeSettings {
		snowmen = Map.copyOf(snowmen);
		jigsaws = List.copyOf(jigsaws);
		presents = List.copyOf(presents);
	}

	/** {@code null} unless both corners are set in the same dimension. */
	public BlockBox far() {
		return BlockBox.of(farPos1, farPos2);
	}

	/** {@code null} unless both corners are set in the same dimension. */
	public BlockBox bounds() {
		return BlockBox.of(boundsPos1, boundsPos2);
	}

	/** Where the set snowmen stand, in order. */
	public List<Point> snowmenInOrder() {
		return List.copyOf(new TreeMap<>(snowmen).values());
	}

	public List<String> missing() {
		List<String> missing = new ArrayList<>();
		for (int number = 1; number <= SNOWMEN; number++) {
			if (!snowmen.containsKey(number)) {
				missing.add("snowman " + number);
			}
		}
		if (far() == null) {
			missing.add("far side");
		}
		if (bounds() == null) {
			missing.add("bounds");
		}
		if (jigsaws.size() < JigsawRun.SMALL_JIGSAWS) {
			missing.add("jigsaw locations (" + jigsaws.size() + " of " + JigsawRun.SMALL_JIGSAWS + ")");
		}
		if (finalJigsaw == null) {
			missing.add("final jigsaw");
		}
		return missing;
	}

	/** For {@code info}. */
	public List<InfoLine> describe() {
		List<InfoLine> lines = new ArrayList<>();
		for (int number = 1; number <= SNOWMEN; number++) {
			lines.add(new InfoLine("  Snowman " + number, DungeonInfo.describe(snowmen.get(number))));
		}
		lines.add(new InfoLine("  Far side", DungeonInfo.describeBox(farPos1, farPos2)));
		lines.add(new InfoLine("  Bounds", DungeonInfo.describeBox(boundsPos1, boundsPos2)));
		if (jigsaws.isEmpty()) {
			lines.add(new InfoLine("  Jigsaws", DungeonInfo.NOT_SET));
		}
		for (int i = 0; i < jigsaws.size(); i++) {
			lines.add(new InfoLine("  Jigsaw " + (i + 1), describe(jigsaws.get(i), JigsawRun.SMALL_SIZE)));
		}
		lines.add(new InfoLine("  Final jigsaw", finalJigsaw == null ? DungeonInfo.NOT_SET
				: describe(finalJigsaw, JigsawRun.FINAL_SIZE)));
		for (int i = 0; i < presents.size(); i++) {
			lines.add(new InfoLine("  Present spot " + (i + 1), DungeonInfo.describe(presents.get(i))));
		}
		return lines;
	}

	/** {@code 1 2 3 to 4 5 6, facing south}. */
	public static String describe(JigsawPlace place, int size) {
		BlockBox box = place.box(size);
		return DungeonInfo.describeBox(new BlockLocation(box.dimension(), box.minX(), box.minY(), box.minZ()),
				new BlockLocation(box.dimension(), box.maxX(), box.maxY(), box.maxZ())) + ", facing " + place.facing().key();
	}

	public BridgeSettings withSnowman(int number, Point point) throws DungeonException {
		if (number < 1 || number > SNOWMEN) {
			throw new DungeonException("The Bridge has snowmen 1 to " + SNOWMEN);
		}
		Map<Integer, Point> changed = new TreeMap<>(snowmen);
		changed.put(number, point);
		return new BridgeSettings(changed, farPos1, farPos2, boundsPos1, boundsPos2, jigsaws, finalJigsaw, presents);
	}

	public BridgeSettings withFarPos1(BlockLocation corner) {
		return new BridgeSettings(snowmen, corner, farPos2, boundsPos1, boundsPos2, jigsaws, finalJigsaw, presents);
	}

	public BridgeSettings withFarPos2(BlockLocation corner) {
		return new BridgeSettings(snowmen, farPos1, corner, boundsPos1, boundsPos2, jigsaws, finalJigsaw, presents);
	}

	public BridgeSettings withBoundsPos1(BlockLocation corner) {
		return new BridgeSettings(snowmen, farPos1, farPos2, corner, boundsPos2, jigsaws, finalJigsaw, presents);
	}

	public BridgeSettings withBoundsPos2(BlockLocation corner) {
		return new BridgeSettings(snowmen, farPos1, farPos2, boundsPos1, corner, jigsaws, finalJigsaw, presents);
	}

	/** Adds a place for a small jigsaw. */
	public BridgeSettings withJigsaw(JigsawPlace place) throws DungeonException {
		BlockBox box = place.box(JigsawRun.SMALL_SIZE);
		checkFree(box);
		if (finalJigsaw != null && finalJigsaw.box(JigsawRun.FINAL_SIZE).intersects(box)) {
			throw new DungeonException("That overlaps the final jigsaw");
		}
		List<JigsawPlace> changed = new ArrayList<>(jigsaws);
		changed.add(place);
		return new BridgeSettings(snowmen, farPos1, farPos2, boundsPos1, boundsPos2, changed, finalJigsaw, presents);
	}

	/** @param number from 1; those after it move up */
	public BridgeSettings withoutJigsaw(int number) throws DungeonException {
		if (number < 1 || number > jigsaws.size()) {
			throw new DungeonException("There is no jigsaw " + number);
		}
		List<JigsawPlace> changed = new ArrayList<>(jigsaws);
		changed.remove(number - 1);
		return new BridgeSettings(snowmen, farPos1, farPos2, boundsPos1, boundsPos2, changed, finalJigsaw, presents);
	}

	public BridgeSettings withFinalJigsaw(JigsawPlace place) throws DungeonException {
		checkFree(place.box(JigsawRun.FINAL_SIZE));
		return new BridgeSettings(snowmen, farPos1, farPos2, boundsPos1, boundsPos2, jigsaws, place, presents);
	}

	public BridgeSettings withPresent(Point spot) throws DungeonException {
		for (int i = 0; i < jigsaws.size(); i++) {
			if (isIn(jigsaws.get(i).box(JigsawRun.SMALL_SIZE), spot)) {
				throw new DungeonException("That is in jigsaw " + (i + 1));
			}
		}
		if (finalJigsaw != null && isIn(finalJigsaw.box(JigsawRun.FINAL_SIZE), spot)) {
			throw new DungeonException("That is in the final jigsaw");
		}
		return new BridgeSettings(snowmen, farPos1, farPos2, boundsPos1, boundsPos2, jigsaws, finalJigsaw,
				PresentSpots.with(presents, spot));
	}

	/** @param number from 1; those after it move up */
	public BridgeSettings withoutPresent(int number) throws DungeonException {
		return new BridgeSettings(snowmen, farPos1, farPos2, boundsPos1, boundsPos2, jigsaws, finalJigsaw,
				PresentSpots.without(presents, number));
	}

	private static boolean isIn(BlockBox box, Point point) {
		return box.contains(point);
	}

	private void checkFree(BlockBox box) throws DungeonException {
		for (int i = 0; i < jigsaws.size(); i++) {
			if (jigsaws.get(i).box(JigsawRun.SMALL_SIZE).intersects(box)) {
				throw new DungeonException("That overlaps jigsaw " + (i + 1));
			}
		}
		for (int i = 0; i < presents.size(); i++) {
			if (isIn(box, presents.get(i))) {
				throw new DungeonException("Present spot " + (i + 1) + " is in there");
			}
		}
	}
}

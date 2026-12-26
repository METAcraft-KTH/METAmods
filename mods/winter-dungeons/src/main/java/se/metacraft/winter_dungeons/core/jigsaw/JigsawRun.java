package se.metacraft.winter_dungeons.core.jigsaw;

import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

/**
 * Room 2's phase 2 in one Run (SPEC.md section 16): which jigsaws hang where, who has which tile selected, and what a
 * click does. Boards are numbered from 0: the small ones, then the final one. Not saved: Runs are never resumed.
 * <p>
 * The castle's puzzles in the Snowy Valley (user, 2026-12-11) are the same without a final one: {@link #withoutFinal}.
 */
public final class JigsawRun {
	/** Always this many, whatever the party size. */
	public static final int SMALL_JIGSAWS = 3;
	/** Tiles per side. */
	public static final int SMALL_SIZE = 4;
	/** Tiles per side of the final one. */
	public static final int FINAL_SIZE = 5;
	/** How long a tile stays selected. */
	private static final long SELECTED_TICKS = 100;
	/** Farther away from the selected tile it is released. */
	private static final double SELECTED_DISTANCE = 8;

	/** How a tile was clicked. Held down, a button keeps clicking. */
	public enum Button {
		LEFT(2), RIGHT(5);

		/** Clicked on the same tile this soon after the last time it is still held down. */
		private final long heldTicks;

		Button(long heldTicks) {
			this.heldTicks = heldTicks;
		}
	}

	/** What a click did. */
	public enum Click {
		/** The board is solved, or the button is still held down. */
		NONE,
		/** The final jigsaw isn't unlocked yet. */
		LOCKED,
		SELECTED,
		/** The player's own selected tile isn't selected any more. */
		RELEASED,
		SWAPPED,
		/** Somebody else has the tile selected. */
		TAKEN
	}

	/** A tile somebody looks at. */
	public record Target(int board, int cell, double distance) {
	}

	/** The tile a player has selected, and since which tick. */
	public record Selection(int board, int cell, long since) {
	}

	/** @param tiles only changed by clicks */
	public record Board(JigsawPlace place, String picture, JigsawBoard tiles) {
		public int size() {
			return tiles.size();
		}

		public boolean isSolved() {
			return tiles.isSolved();
		}
	}

	private final List<Board> boards = new ArrayList<>();
	/** Whether the last board is a final one, locked until the others are solved. */
	private final boolean hasFinal;
	private final Map<UUID, Selection> selections = new LinkedHashMap<>();
	private final Map<UUID, Selection> lastClicks = new HashMap<>();
	/** How each board lay at the start, and the swaps made on it since (for the Run's rank). */
	private final List<JigsawBoard> starts = new ArrayList<>();
	private final List<Integer> swaps = new ArrayList<>();

	/** @param setup complete */
	public JigsawRun(BridgeSettings setup, JigsawPictures pictures, JigsawDistances distances, RandomGenerator random) {
		hasFinal = true;
		List<JigsawPlace> places = shuffled(setup.jigsaws(), random);
		List<String> small = shuffled(pictures.small(), random);
		for (int i = 0; i < SMALL_JIGSAWS; i++) {
			boards.add(new Board(places.get(i), small.get(i), JigsawBoard.shuffled(SMALL_SIZE, distances.small(), random)));
		}
		boards.add(new Board(setup.finalJigsaw(), pictures.finalJigsaw().get(random.nextInt(pictures.finalJigsaw().size())),
				JigsawBoard.shuffled(FINAL_SIZE, distances.finalJigsaw(), random)));
		noteStarts();
	}

	private JigsawRun(List<JigsawPlace> places, List<String> pictures, int count, int distance, RandomGenerator random) {
		hasFinal = false;
		if (count < 1 || places.size() < count || pictures.size() < count) {
			throw new IllegalArgumentException(count + " jigsaws need as many places and pictures; there are "
					+ places.size() + " places and " + pictures.size() + " pictures");
		}
		List<JigsawPlace> shuffledPlaces = shuffled(places, random);
		List<String> shuffledPictures = shuffled(pictures, random);
		for (int i = 0; i < count; i++) {
			boards.add(new Board(shuffledPlaces.get(i), shuffledPictures.get(i),
					JigsawBoard.shuffled(SMALL_SIZE, distance, random)));
		}
		noteStarts();
	}

	private void noteStarts() {
		for (Board board : boards) {
			starts.add(board.tiles().copy());
			swaps.add(0);
		}
	}

	/** How the board lay when the jigsaws appeared. */
	public JigsawBoard start(int board) {
		return starts.get(board).copy();
	}

	/** The swaps made on the board so far, by anybody. */
	public int swaps(int board) {
		return swaps.get(board);
	}

	/**
	 * {@code count} 4×4 jigsaws at random ones of the places, each with another random picture, and no final one: the
	 * Run is finished once all are solved.
	 */
	public static JigsawRun withoutFinal(List<JigsawPlace> places, List<String> pictures, int count, int distance,
			RandomGenerator random) {
		return new JigsawRun(places, pictures, count, distance, random);
	}

	private static <T> List<T> shuffled(List<T> list, RandomGenerator random) {
		List<T> shuffled = new ArrayList<>(list);
		Collections.shuffle(shuffled, java.util.Random.from(random));
		return shuffled;
	}

	public List<Board> boards() {
		return List.copyOf(boards);
	}

	/** The number of the final board; the number of boards without one. */
	private int finalBoard() {
		return hasFinal ? boards.size() - 1 : boards.size();
	}

	public boolean hasFinal() {
		return hasFinal;
	}

	/** How many there are besides a final one. */
	public int smallCount() {
		return finalBoard();
	}

	/** How many of the small ones are solved. */
	public int solvedSmall() {
		return (int) boards.subList(0, finalBoard()).stream().filter(Board::isSolved).count();
	}

	/** Whether the board can't be played yet. */
	public boolean isLocked(int board) {
		return hasFinal && board == finalBoard() && solvedSmall() < smallCount();
	}

	/** Whether the final jigsaw is solved (without one: all are), which clears the Room. */
	public boolean isFinished() {
		return hasFinal ? boards.get(finalBoard()).isSolved() : solvedSmall() == smallCount();
	}

	/** The selected tile of each player who has one. */
	public Map<UUID, Selection> selections() {
		return Map.copyOf(selections);
	}

	/** A living Participant clicks a tile. */
	public Click click(UUID player, int board, int cell, Button button, long now) {
		Selection last = lastClicks.put(player, new Selection(board, cell, now));
		if (last != null && last.board() == board && last.cell() == cell && now - last.since() <= button.heldTicks) {
			return Click.NONE;
		}
		JigsawBoard tiles = boards.get(board).tiles();
		if (tiles.isSolved()) {
			return Click.NONE;
		}
		if (isLocked(board)) {
			return Click.LOCKED;
		}
		if (selections.entrySet().stream().anyMatch(s -> !s.getKey().equals(player) && isOn(s.getValue(), board, cell))) {
			return Click.TAKEN;
		}
		Selection selected = selections.remove(player);
		if (selected != null && isOn(selected, board, cell)) {
			return Click.RELEASED;
		}
		if (selected != null && selected.board() == board && tiles.areAdjacent(selected.cell(), cell)) {
			tiles.swap(selected.cell(), cell);
			swaps.set(board, swaps.get(board) + 1);
			if (tiles.isSolved()) {
				selections.values().removeIf(s -> s.board() == board);
			}
			return Click.SWAPPED;
		}
		selections.put(player, new Selection(board, cell, now));
		return Click.SELECTED;
	}

	private static boolean isOn(Selection selection, int board, int cell) {
		return selection.board() == board && selection.cell() == cell;
	}

	/**
	 * Call every tick: releases what was selected too long ago, or by somebody too far away or no longer living.
	 *
	 * @param living where the living Participants are
	 */
	public void tick(Map<UUID, Point> living, long now) {
		selections.entrySet().removeIf(entry -> {
			Selection selection = entry.getValue();
			Point at = living.get(entry.getKey());
			Board board = boards.get(selection.board());
			return at == null || now - selection.since() >= SELECTED_TICKS
					|| distance(at, board.place().centre(board.size(), selection.cell())) >= SELECTED_DISTANCE;
		});
	}

	private static double distance(Point a, Point b) {
		return a.dimension().equals(b.dimension())
				? Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2))
				: Double.POSITIVE_INFINITY;
	}

	/** The nearest tile somebody looks at ({@link JigsawPlace#hit}). */
	public Optional<Target> lookedAt(Point eye, double dx, double dy, double dz, double reach) {
		return IntStream.range(0, boards.size()).boxed()
				.flatMap(i -> boards.get(i).place().hit(boards.get(i).size(), eye, dx, dy, dz, reach).stream()
						.map(hit -> new Target(i, hit.cell(), hit.distance())))
				.min(Comparator.comparingDouble(Target::distance));
	}

	/** For the action bar. */
	public String objective() {
		return !hasFinal || isLocked(finalBoard()) ? "Solve the jigsaws (" + solvedSmall() + "/" + smallCount() + ")"
				: "Solve the final jigsaw";
	}
}

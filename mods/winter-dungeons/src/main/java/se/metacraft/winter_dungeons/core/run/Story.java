package se.metacraft.winter_dungeons.core.run;

import java.util.List;

/**
 * The story told in chat as the party goes through (user, 2026-12-11): what each section is about and how it ties
 * together, from the Queue Zone to Krampus. Each chapter's lines come one after another, a moment apart.
 */
public final class Story {
	/** Ticks between two lines of a chapter. */
	public static final int LINE_GAP = 50;
	/** Santa's plea begins with this many seconds of the countdown left; its lines fit into them. */
	public static final int QUEUE_SECONDS = 10;

	/** Who says a line: shown in front of it. */
	public enum Voice {
		/** Santa's plea and the guidance through the Rooms. */
		SANTA("Santa"),
		/** What the party sees and thinks. */
		NARRATOR("");

		private final String name;

		Voice(String name) {
			this.name = name;
		}

		/** Empty for the narrator. */
		public String speaker() {
			return name;
		}
	}

	public record Line(Voice voice, String text) {
	}

	public enum Chapter {
		/** In the Queue Zone, at the end of the countdown. */
		QUEUE(List.of(
				new Line(Voice.SANTA, "Ho... ho... oh no. Thank goodness you're here - I need your help!"),
				new Line(Voice.SANTA, "Christmas has been stolen! The presents, the lights, even the songs... gone overnight."),
				new Line(Voice.SANTA, "Someone is behind this. Go to the Snowy Valley and find out who is in charge."))),
		/** At the start of the Run, in the village (Room 1). */
		VILLAGE(List.of(
				new Line(Voice.SANTA, "Look ahead - a wall of ice blocks the way out of the village."),
				new Line(Voice.SANTA, "That cart is packed with explosives. Gather rails and build a track to blow up the ice gate!"),
				new Line(Voice.SANTA, "The villagers have hidden rails in their homes - look around to find them."),
				new Line(Voice.SANTA, "Mind the fuel: the cart refills at every powered rail, so plan your track past them."))),
		/** Coming through the blown ice gate into the castle's basin (the second section). */
		CASTLE(List.of(
				new Line(Voice.NARRATOR, "Beyond the ice wall lies a frozen basin... and above it looms a dark castle."),
				new Line(Voice.SANTA, "That must be where the thief is hiding! But careful - gingerbread archers are watching from the ice spikes."),
				new Line(Voice.SANTA, "And a Frost Golem guards the castle gate. Defeat it to get inside!"))),
		/** The Frost Golem is dead: the castle's puzzles appear. */
		GOLEM_FALLEN(List.of(
				new Line(Voice.SANTA, "The Frost Golem has fallen! But the castle gate is still sealed shut..."),
				new Line(Voice.SANTA, "The seal is a spell of scrambled pictures - puzzle boards have appeared around the valley. Look for the sparkles!"),
				new Line(Voice.SANTA, "Click a piece, then a piece beside it to swap them. Solve every puzzle to break the seal!"))),
		/** Coming into the globe before the maze (Room 3). */
		MAZE(List.of(
				new Line(Voice.NARRATOR, "The great Christmas tree stands bare... its ornaments have been torn off!"),
				new Line(Voice.SANTA, "They've been scattered through the maze. Find them all and bring them back to the tree."),
				new Line(Voice.SANTA, "Right-click the tree to hang the ornaments you carry. Only a fully decorated tree opens the door onward."),
				new Line(Voice.SANTA, "Found any stolen presents on your way? Right-click the tree to put them under it, too!"))),
		/** The arena's cut scene begins. */
		ARENA_ARRIVAL(List.of(
				new Line(Voice.NARRATOR, "Wait... what's that? Who is this?!"))),
		/** Krampus shows himself in the cut scene. */
		ARENA_BOSS(List.of(
				new Line(Voice.NARRATOR, "KRAMPUS!!"),
				new Line(Voice.SANTA, "He's the one behind all of it! Defeat him and bring Christmas back!")));

		private final List<Line> lines;

		Chapter(List<Line> lines) {
			this.lines = lines;
		}

		public List<Line> lines() {
			return lines;
		}
	}

	private Story() {
	}
}

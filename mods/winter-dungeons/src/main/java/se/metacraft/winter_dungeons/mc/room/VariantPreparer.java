package se.metacraft.winter_dungeons.mc.room;

import com.mojang.datafixers.DataFixer;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.room.VariantChoice;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ThreadLocalRandom;

/** Picks a Variant for each Room with a Slot and pastes it there (SPEC.md section 16). */
final class VariantPreparer implements RoomPreparation.Preparer {
	/** Their templates can't be read; until they are saved again. */
	private final Set<VariantChoice> broken = new HashSet<>();

	@Override
	public boolean isNeeded(Dungeon dungeon, Room room) {
		return room != Room.RAILS && dungeon.room(room).slot() != null; // Room 1 has its village
	}

	@Override
	public Optional<VariantChoice> chosen(MinecraftServer server, Dungeon dungeon, Room room) {
		return VariantPicksData.get(server).picks().picked(dungeon.name(), room)
				.flatMap(name -> dungeon.room(room).choice(room, name));
	}

	@Override
	public void choose(MinecraftServer server, Dungeon dungeon, Room room) {
		RoomSettings settings = dungeon.room(room);
		List<String> usable = settings.usableVariants(room).stream()
				.filter(name -> settings.choice(room, name).filter(choice -> !broken.contains(choice)).isPresent())
				.filter(name -> Files.exists(file(dungeon, room, name))).toList();
		VariantPicksData data = VariantPicksData.get(server);
		data.picks().pick(dungeon.name(), room, usable, ThreadLocalRandom.current());
		data.setDirty();
	}

	@Override
	public RoomPreparation.Work start(MinecraftServer server, Dungeon dungeon, Room room) {
		VariantChoice choice = chosen(server, dungeon, room).orElseThrow();
		DungeonsMod.LOGGER.info("{}: pasting Variant {} into the {} Slot", dungeon.name(), choice.variant(),
				room.displayName());
		return new Paste(dungeon.name(), room, choice, read(file(dungeon, room, choice.variant()), server.getFixerUpper()));
	}

	@Override
	public void used(MinecraftServer server, Dungeon dungeon, Room room, RunRooms run) {
		VariantPicksData data = VariantPicksData.get(server);
		data.picks().picked(dungeon.name(), room)
				.flatMap(name -> dungeon.room(room).placed(room, name))
				.ifPresent(placed -> run.setVariant(room, placed));
		data.picks().used(dungeon.name(), room);
		data.setDirty();
	}

	/** Big templates take a while, so not on the server thread. */
	private static CompletableFuture<VariantTemplate> read(Path file, DataFixer fixer) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				return VariantTemplate.load(file, fixer);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}, Util.backgroundExecutor());
	}

	private static Path file(Dungeon dungeon, Room room, String variant) {
		return DungeonsServer.get().store().variantFile(dungeon.name(), room, variant);
	}

	private final class Paste implements RoomPreparation.Work {
		private final String dungeon;
		private final Room room;
		private final VariantChoice choice;
		private final CompletableFuture<VariantTemplate> template;
		private AreaBuild build;
		private final StepTimer timer = new StepTimer();

		Paste(String dungeon, Room room, VariantChoice choice, CompletableFuture<VariantTemplate> template) {
			this.dungeon = dungeon;
			this.room = room;
			this.choice = choice;
			this.template = template;
		}

		@Override
		public BlockBox area() {
			return choice.slot();
		}

		@Override
		public boolean step(MinecraftServer server, ServerLevel level, WorkBudget budget)
				throws RoomPreparation.PreparationException {
			if (build == null) {
				if (!template.isDone()) {
					return false;
				}
				build = new AreaBuild(choice.slot(), read());
				VariantPicksData data = VariantPicksData.get(server);
				data.picks().pasting(dungeon, room, choice.variant(), choice.slot());
				data.saveNow(server);
			}
			long start = System.nanoTime();
			boolean done = build.step(level, budget);
			timer.step(start);
			if (done) {
				VariantPicksData data = VariantPicksData.get(server);
				data.picks().pasted(dungeon, room);
				data.setDirty();
				DungeonsMod.LOGGER.info("{}: Variant {} pasted into the {} Slot: {} of {} block(s) in {}", dungeon,
						choice.variant(), room.displayName(), build.changed(), choice.slot().volume(), timer.summary());
			}
			return done;
		}

		private VariantTemplate read() throws RoomPreparation.PreparationException {
			try {
				VariantTemplate read = template.join();
				if (read.size().equals(choice.slot().size())) {
					return read;
				}
				broken.add(choice);
				throw new RoomPreparation.PreparationException("the template of Variant " + choice.variant() + " is "
						+ read.size() + ", but the Slot is " + choice.slot().size() + " - save it again");
			} catch (CompletionException e) {
				broken.add(choice);
				DungeonsMod.LOGGER.error("Can't read the template of Variant {}", choice.variant(), e.getCause());
				throw new RoomPreparation.PreparationException("the template of Variant " + choice.variant()
						+ " can't be read - save it again");
			}
		}
	}
}

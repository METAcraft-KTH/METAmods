package se.metacraft.portable_jukebox.item.components;

import com.mojang.serialization.Codec;
import eu.pb4.polymer.core.api.other.PolymerComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.Unit;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.storage.loot.ContainerComponentManipulator;
import se.metacraft.portable_jukebox.Boombox;

import java.util.function.UnaryOperator;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import se.metacraft.portable_jukebox.gui.BoomboxGui;

public class BoomboxComponents {

	/**
	 * The disc a boombox held before they stayed in storage.
	 * Only used to migrate old boomboxes that disc into the storage ({@link Autoplay#migrateLegacy})
	 * 
	 * 
	 * The disc a boombox held before discs kept their slots in the storage. Only read to move that disc into the storage
	 * ({@link Autoplay#migrateLegacy}); the playing disc is the one in the {@link #CURRENT_SLOT}.
	 * Careful, this is used by a datafixer!
	 */
	@Deprecated(forRemoval = true) // Remove in season 7.
	public static final DataComponentType<BoomboxInvData> BOOMBOX = register(
			"portable_jukebox", component -> component.persistent(BoomboxInvData.CODEC)
	);

	public static final DataComponentType<BoomboxEntityEntry> BOOMBOX_ENTITY = register(
			"portable_jukebox_entity", component -> component.persistent(BoomboxEntityEntry.CODEC)
	);

	public static final DataComponentType<BoomboxConfiguration> BOOMBOX_CONFIGURATION = register(
			"portable_jukebox_configuration", component -> component.persistent(BoomboxConfiguration.CODEC)
	);

	public static final DataComponentType<Integer> STORAGE_SIZE = register(
		// A size of 0 was never handed out, but one would be deleted if it failed to load, so it reads as 1.
		"storage_size", component -> component.persistent(
			Codec.intRange(0, BoomboxGui.MAX_STORAGE_SIZE).xmap(size -> Math.max(1, size), size -> size)
		)
	);

	public static final DataComponentType<Unit> SHUFFLE_TOGGLE = register(
		"shuffle_toggle", component -> component.persistent(Unit.CODEC)
	);

	public static final DataComponentType<Unit> PLAYLIST_TOGGLE = register(
		"playlist_toggle", component -> component.persistent(Unit.CODEC)
	);

	public static final DataComponentType<Unit> VOLUME_BUTTONS = register(
		"volume_buttons", component -> component.persistent(Unit.CODEC)
	);

	public static final DataComponentType<Unit> SPEED_BUTTONS = register(
		"speed_buttons", component -> component.persistent(Unit.CODEC)
	);

	public static final DataComponentType<ItemContainerContents> BOOMBOX_STORAGE = register(
		"storage", component -> component.persistent(ItemContainerContents.CODEC)
	);

	/** Shuffle is on: the next disc is random. */
	public static final DataComponentType<Unit> SHUFFLE = register(
		"shuffle", component -> component.persistent(Unit.CODEC)
	);

	/** Playlist is on: the stored discs play on after each song. */
	public static final DataComponentType<Unit> AUTOPLAY = register(
		"autoplay", component -> component.persistent(Unit.CODEC)
	);

	/** Picks the menu art: the font "boombox_gui_<theme>". Falls back to the default art. */
	public static final DataComponentType<String> GUI_THEME = register(
		"gui_theme", component -> component.persistent(Codec.STRING)
	);

	public static final DataComponentType<Integer> CURRENT_SLOT = register(
		"current_slot", component -> component.persistent(Codec.INT)
	);

	public static void init() {
		Manipulators.init();
	}

	private static <T> DataComponentType<T> register(String id, UnaryOperator<DataComponentType.Builder<T>> componentBuilder) {
		var component = componentBuilder.apply(DataComponentType.builder()).build();
		PolymerComponent.registerDataComponent(component);
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Boombox.getID(id), component);
	}

	public static class Manipulators {

		public static final ContainerComponentManipulator<ItemContainerContents> BOOMBOX_STORAGE = new ContainerComponentManipulator<>(BoomboxComponents.BOOMBOX_STORAGE, ItemContainerContents.EMPTY);

		public static void init() {

		}
	}
}

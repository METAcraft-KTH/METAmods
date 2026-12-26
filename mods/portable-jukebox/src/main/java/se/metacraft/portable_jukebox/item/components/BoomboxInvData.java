package se.metacraft.portable_jukebox.item.components;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.Optional;

/** The disc a boombox held before discs kept their slots, as it was saved. Only read, to move the disc into the storage. */
@Deprecated(forRemoval = true) // Remove in season 7.
public record BoomboxInvData(Optional<ItemStackTemplate> item) {
	public static final BoomboxInvData EMPTY = new BoomboxInvData(Optional.empty());

	public static final Codec<BoomboxInvData> CODEC = Codec.either(
		ItemStackTemplate.CODEC.xmap(
			stack -> new BoomboxInvData(Optional.of(stack)),
			inv -> inv.item.orElseThrow()
		),
		MapCodec.unitCodec(EMPTY)
	).xmap(
		either -> either.map(l -> l, r -> r),
		inv -> inv.item().map(i -> Either.<BoomboxInvData, BoomboxInvData>left(inv)).orElse(Either.right(EMPTY))
	);

	public ItemStack getItem() {
		return item.map(ItemStackTemplate::create).orElse(ItemStack.EMPTY);
	}
}

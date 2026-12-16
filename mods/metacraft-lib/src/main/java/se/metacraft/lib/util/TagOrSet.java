package se.metacraft.lib.util;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.resources.ResourceKey;
import org.jspecify.annotations.NonNull;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

public record TagOrSet<T>(Either<Set<Holder.Reference<T>>, HolderSet.Named<T>> elements) {

	private static final TagOrSet<?> EMPTY = new TagOrSet<>(Either.left(Set.of()));

	public static <T> TagOrSet<T> fromArgument(ResourceOrTagArgument.Result<T> argument) {
		return new TagOrSet<>(
				argument.unwrap().mapLeft(Set::of)
		);
	}

	@SuppressWarnings("unchecked")
	public static <T> TagOrSet<T> empty() {
		return (TagOrSet<T>) EMPTY;
	}

	public static <T> Codec<TagOrSet<T>> codec(ResourceKey<? extends Registry<T>> key) {
		var keyCodec = RegistryCodecs.holder(key);
		return Codec.either(
				METACodecs.<Holder<T>, Set<Holder<T>>>collectionOrSingleCodec(
						keyCodec, METACodecs.createCollectionCodec(keyCodec, HashSet::new),
						e -> new HashSet<>(Set.of(e))
				).comapFlatMap(
					set -> {
						if (set.stream().allMatch(entry -> entry instanceof Holder.Reference<T>)) {
							return DataResult.success(
								set.stream().map(entry -> (Holder.Reference<T>) entry).collect(Collectors.toSet())
							);
						}
						return DataResult.error(() -> "Contains direct holders: " + set);
					},
					set -> set.stream().map(entry -> (Holder<T>) entry).collect(Collectors.toSet())
				),
				RegistryCodecs.holderSet(key).comapFlatMap(
					set -> {
						if (set instanceof HolderSet.Named<T> named) {
							return DataResult.success(named);
						}
						return DataResult.error(() -> "Non direct holder set: " + set);
					},
					set -> set
				)
		).xmap(
				TagOrSet::new, e -> e.elements
		);
	}

	@Override
	public @NonNull String toString() {
		return elements.map(l -> l.stream().map(Holder.Reference::key).toList().toString(), r -> "#" + r.key().location());
	}

	public HolderSet<T> getElements(HolderLookup.Provider access) {
		return elements.map(
				set -> HolderSet.direct(set.stream().toList()),
				tag -> tag
		);
	}

}

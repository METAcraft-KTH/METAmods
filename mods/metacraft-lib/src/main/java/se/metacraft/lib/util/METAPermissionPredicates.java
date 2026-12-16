package se.metacraft.lib.util;

import net.fabricmc.fabric.api.permission.v1.PermissionContextOwner;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.fabricmc.fabric.impl.permission.FabricPermissionCommandCheck;
import net.fabricmc.loader.api.FabricLoader;

import java.util.function.Predicate;

public class METAPermissionPredicates {

	public static <T extends PermissionContextOwner> Predicate<T> orDev(
		Predicate<T> lhs
	) {
		return or(
			lhs, PermissionPredicates.custom(
				ctx -> FabricLoader.getInstance().isDevelopmentEnvironment(),
				FabricLoader.getInstance().isDevelopmentEnvironment()
			)
		);
	}

	public static <T extends PermissionContextOwner> Predicate<T> or(
		Predicate<T> lhs, Predicate<T> rhs
	) {
		if (lhs instanceof FabricPermissionCommandCheck<T> l && rhs instanceof FabricPermissionCommandCheck<T> r) {
			return or(l, r);
		} else {
			throw new IllegalArgumentException("Both parameters must be Fabric Permission checks!");
		}
	}

	private static <T extends PermissionContextOwner> Predicate<T> or(
		FabricPermissionCommandCheck<T> lhs, FabricPermissionCommandCheck<T> rhs
	) {
		return new FabricPermissionCommandCheck<>(
			ctx -> lhs.predicate().test(ctx) || rhs.predicate().test(ctx),
			o -> lhs.fallback().test(o) || rhs.fallback().test(o)
		);
	}

}

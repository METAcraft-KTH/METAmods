package se.metacraft.winter_dungeons.core.config;

/**
 * How players get the Boss' resource pack (SPEC.md section 15).
 *
 * @param enabled  whether the mod offers a pack of its own; off by default, as METAcraft's shared Polymer pack holds the assets
 * @param address  host name or IP players reach this server at; {@code localhost} only works on this computer
 * @param port     port the mod serves the pack on
 * @param url      where the pack is hosted instead, or empty to let the mod serve it
 * @param required whether players who decline the pack are disconnected
 */
public record ResourcePackSettings(boolean enabled, String address, int port, String url, boolean required) {
	public static final ResourcePackSettings DEFAULT =
			new ResourcePackSettings(false, "localhost", 25580, "", false);

	/** Whether the mod itself serves the pack. */
	public boolean selfHosted() {
		return enabled && url.isEmpty();
	}

	/** Only this computer can connect, so the port isn't opened to the network. */
	public boolean localOnly() {
		return address.equalsIgnoreCase("localhost") || address.equals("127.0.0.1");
	}

	/** Where clients download the pack with this hash. The hash is in the path so a changed pack isn't cached. */
	public String downloadUrl(String sha1) {
		return url.isEmpty() ? "http://" + address + ":" + port + "/" + sha1 + ".zip" : url;
	}
}

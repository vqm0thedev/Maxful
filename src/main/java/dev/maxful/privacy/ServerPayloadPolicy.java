package dev.maxful.privacy;

public final class ServerPayloadPolicy {
	private ServerPayloadPolicy() {}

	public static boolean refuse(String namespace, String path) {
		return !"minecraft".equals(namespace) || "register".equals(path) || "unregister".equals(path);
	}
}

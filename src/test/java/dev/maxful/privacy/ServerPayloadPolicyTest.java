package dev.maxful.privacy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ServerPayloadPolicyTest {
	@Test void filtersModChannelsAndRegistrationButKeepsVanillaTraffic() {
		assertTrue(ServerPayloadPolicy.refuse("viafabricplus", "test"));
		assertTrue(ServerPayloadPolicy.refuse("fabric", "brand"));
		assertTrue(ServerPayloadPolicy.refuse("minecraft", "register"));
		assertTrue(ServerPayloadPolicy.refuse("minecraft", "unregister"));
		assertFalse(ServerPayloadPolicy.refuse("minecraft", "brand"));
		assertFalse(ServerPayloadPolicy.refuse("minecraft", "debug/path"));
	}
}

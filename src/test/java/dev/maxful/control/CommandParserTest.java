package dev.maxful.control;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommandParserTest {
	@Test
	void parsesNameAndArgs() {
		Command c = CommandParser.parse("  set entityCulling   false ");
		assertEquals("set", c.name());
		assertEquals(List.of("entityCulling", "false"), c.args());
	}

	@Test
	void lowercasesName() {
		assertEquals("stats", CommandParser.parse("STATS").name());
	}

	@Test
	void rejectsEmptyAndUnknown() {
		assertThrows(IllegalArgumentException.class, () -> CommandParser.parse("   "));
		assertThrows(IllegalArgumentException.class, () -> CommandParser.parse("explode now"));
	}

	@Test
	void checksArgCount() {
		assertThrows(IllegalArgumentException.class, () -> CommandParser.parse("tp 1 2"));
		assertEquals(3, CommandParser.parse("tp 1 2 3").args().size());
	}
}

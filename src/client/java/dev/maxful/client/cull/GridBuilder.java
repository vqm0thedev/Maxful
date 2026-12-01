package dev.maxful.client.cull;

import dev.maxful.cull.OccupancyGrid;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.function.Predicate;

/** Fills an {@link OccupancyGrid} from loaded client chunks. Runs off-thread; reads are racy but read-only. */
final class GridBuilder {
	private static final Predicate<BlockState> SOLID = BlockState::isSolidRender;
	private static final Predicate<BlockState> NON_SOLID = SOLID.negate();

	private GridBuilder() {}

	static void rebuild(OccupancyGrid g, ClientLevel level, int ox, int oy, int oz) {
		int n = g.size();
		g.clear();
		int minSection = level.getMinSectionY();
		for (int scx = ox >> 4; scx < (ox + n) >> 4; scx++) {
			for (int scz = oz >> 4; scz < (oz + n) >> 4; scz++) {
				LevelChunk chunk = level.getChunkSource().getChunk(scx, scz, ChunkStatus.FULL, false);
				if (chunk == null) continue;
				LevelChunkSection[] sections = chunk.getSections();
				for (int scy = oy >> 4; scy < (oy + n) >> 4; scy++) {
					int idx = scy - minSection;
					if (idx < 0 || idx >= sections.length) continue;
					LevelChunkSection s = sections[idx];
					if (s == null || s.hasOnlyAir()) continue;
					PalettedContainer<BlockState> states = s.getStates();
					if (!states.maybeHas(SOLID)) continue;
					boolean full = !states.maybeHas(NON_SOLID);
					int bx = (scx << 4) - ox, by = (scy << 4) - oy, bz = (scz << 4) - oz;
					for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
						int row = full ? 0xffff : 0;
						if (!full) {
							for (int x = 0; x < 16; x++) {
								if (states.get(x, y, z).isSolidRender()) row |= 1 << x;
							}
						}
						if (row != 0) g.setSectionRow(bx, by + y, bz + z, row);
					}
				}
			}
		}
	}
}

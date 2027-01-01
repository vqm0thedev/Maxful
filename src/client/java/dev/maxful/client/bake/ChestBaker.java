package dev.maxful.client.bake;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.maxful.Maxful;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.chest.ChestModel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.SpecialDates;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CopperChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hybrid block-entity rendering for chests: a closed chest is written into its chunk section's mesh once
 * (drawn with the terrain, zero per-frame cost); while its lid moves it goes back to the normal renderer.
 * Chest textures are added to the block atlas by {@code assets/minecraft/atlases/blocks.json}.
 */
public final class ChestBaker {
	/** Positions whose lid is opening, open, or closing. Written on the client thread, read by section compile workers. */
	private static final Set<Long> ANIMATING = ConcurrentHashMap.newKeySet();
	private static volatile Models models;

	private record Models(EntityModelSet source, ChestModel single, ChestModel left, ChestModel right) {}

	private ChestBaker() {}

	public static boolean enabled() {
		return Maxful.config().blockEntityBaking && !Maxful.isLoaded("sodium");
	}

	/** Section compile thread. */
	public static boolean canBake(BlockEntity be) {
		if (!(be instanceof ChestBlockEntity) && !(be instanceof EnderChestBlockEntity)) return false;
		if (((LidBlockEntity) be).getOpenNess(1f) > 0) return false;
		BlockPos pos = be.getBlockPos();
		if (ANIMATING.contains(pos.asLong())) return false;
		BlockState state = be.getBlockState();
		if (state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			return !ANIMATING.contains(pos.relative(ChestBlock.getConnectedDirection(state)).asLong());
		}
		return true;
	}

	/** Section compile thread. Writes the closed chest into {@code out} (BLOCK vertex format, section-relative coords). */
	public static void bake(BlockEntity be, BlockAndTintGetter region, VertexConsumer out) {
		Models m = models();
		BlockState state = be.getBlockState();
		BlockPos pos = be.getBlockPos();
		ChestType type = state.hasProperty(ChestBlock.TYPE) ? state.getValue(ChestBlock.TYPE) : ChestType.SINGLE;
		Material material = Sheets.chooseMaterial(materialType(be), type);
		TextureAtlas blocks = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
		TextureAtlasSprite sprite = blocks.getSprite(material.texture());

		PoseStack pose = new PoseStack();
		pose.translate(SectionPos.sectionRelative(pos.getX()), SectionPos.sectionRelative(pos.getY()), SectionPos.sectionRelative(pos.getZ()));
		pose.translate(0.5F, 0.5F, 0.5F);
		pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(ChestBlock.FACING).toYRot()));
		pose.translate(-0.5F, -0.5F, -0.5F);
		ChestModel model = switch (type) {
			case LEFT -> m.left;
			case RIGHT -> m.right;
			default -> m.single;
		};
		int light = LevelRenderer.getLightColor(region, pos);
		model.root().render(pose, new BakingConsumer(out, sprite, region), light, OverlayTexture.NO_OVERLAY);
	}

	private static ChestRenderState.ChestMaterialType materialType(BlockEntity be) {
		if (be instanceof EnderChestBlockEntity) return ChestRenderState.ChestMaterialType.ENDER_CHEST;
		if (SpecialDates.isExtendedChristmas()) return ChestRenderState.ChestMaterialType.CHRISTMAS;
		if (be instanceof TrappedChestBlockEntity) return ChestRenderState.ChestMaterialType.TRAPPED;
		if (be.getBlockState().getBlock() instanceof CopperChestBlock c) {
			return switch (c.getState()) {
				case UNAFFECTED -> ChestRenderState.ChestMaterialType.COPPER_UNAFFECTED;
				case EXPOSED -> ChestRenderState.ChestMaterialType.COPPER_EXPOSED;
				case WEATHERED -> ChestRenderState.ChestMaterialType.COPPER_WEATHERED;
				case OXIDIZED -> ChestRenderState.ChestMaterialType.COPPER_OXIDIZED;
			};
		}
		return ChestRenderState.ChestMaterialType.REGULAR;
	}

	private static Models models() {
		EntityModelSet set = Minecraft.getInstance().getEntityModels();
		Models m = models;
		if (m == null || m.source != set) {
			m = new Models(set, new ChestModel(set.bakeLayer(ModelLayers.CHEST)),
					new ChestModel(set.bakeLayer(ModelLayers.DOUBLE_CHEST_LEFT)), new ChestModel(set.bakeLayer(ModelLayers.DOUBLE_CHEST_RIGHT)));
			models = m;
		}
		return m;
	}

	// ---- lid state (client thread) ----

	public static void onLidEvent(BlockEntity be, boolean open) {
		if (be.getLevel() == null || !be.getLevel().isClientSide()) return;
		BlockPos pos = be.getBlockPos();
		if (open) {
			if (ANIMATING.add(pos.asLong())) markDirty(be);
		}
		// closing: stays animating until the lid reaches 0 (see onLidTick)
	}

	public static void onLidTick(BlockEntity be) {
		if (ANIMATING.isEmpty()) return; // every chest ticks every tick: no boxing, no hashing in the common case
		BlockPos pos = be.getBlockPos();
		if (!ANIMATING.contains(pos.asLong())) return;
		LidBlockEntity lid = (LidBlockEntity) be;
		if (lid.getOpenNess(1f) <= 0 && lid.getOpenNess(0f) <= 0 && !isOpening(be)) {
			ANIMATING.remove(pos.asLong());
			markDirty(be);
		}
	}

	private static boolean isOpening(BlockEntity be) {
		return be instanceof LidStateAccess a && a.maxful$shouldBeOpen();
	}

	private static void markDirty(BlockEntity be) {
		BlockPos p = be.getBlockPos();
		BlockState state = be.getBlockState();
		Minecraft.getInstance().levelRenderer.setBlocksDirty(p.getX(), p.getY(), p.getZ(), p.getX(), p.getY(), p.getZ());
		if (state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			BlockPos o = p.relative(ChestBlock.getConnectedDirection(state));
			Minecraft.getInstance().levelRenderer.setBlocksDirty(o.getX(), o.getY(), o.getZ(), o.getX(), o.getY(), o.getZ());
		}
	}

	/** Implemented by the chest mixins. */
	public interface LidStateAccess {
		boolean maxful$shouldBeOpen();
	}

	/** Remaps model UVs into the block-atlas sprite and applies vanilla's directional block shading. */
	private record BakingConsumer(VertexConsumer out, TextureAtlasSprite sprite, BlockAndTintGetter region) implements VertexConsumer {
		@Override
		public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
			float shade = region.getShade(Direction.getApproximateNearest(nx, ny, nz), true);
			int a = color >>> 24, r = (int) (((color >> 16) & 255) * shade), g = (int) (((color >> 8) & 255) * shade), b = (int) ((color & 255) * shade);
			out.addVertex(x, y, z, a << 24 | r << 16 | g << 8 | b, sprite.getU(u), sprite.getV(v), overlay, light, nx, ny, nz);
		}

		@Override public VertexConsumer addVertex(float x, float y, float z) { return out.addVertex(x, y, z); }
		@Override public VertexConsumer setColor(int r, int g, int b, int a) { return out.setColor(r, g, b, a); }
		@Override public VertexConsumer setColor(int argb) { return out.setColor(argb); }
		@Override public VertexConsumer setUv(float u, float v) { return out.setUv(sprite.getU(u), sprite.getV(v)); }
		@Override public VertexConsumer setUv1(int u, int v) { return out.setUv1(u, v); }
		@Override public VertexConsumer setUv2(int u, int v) { return out.setUv2(u, v); }
		@Override public VertexConsumer setNormal(float x, float y, float z) { return out.setNormal(x, y, z); }
		@Override public VertexConsumer setLineWidth(float w) { return out.setLineWidth(w); }
	}
}

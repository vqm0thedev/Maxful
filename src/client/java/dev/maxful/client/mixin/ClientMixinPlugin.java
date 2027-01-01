package dev.maxful.client.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class ClientMixinPlugin implements IMixinConfigPlugin {
	private static final String PACKAGE = "dev.maxful.client.mixin.";
	private static final Set<String> VANILLA_CHUNK_MIXINS = Set.of(
			PACKAGE + "bake.SectionCompilerMixin",
			PACKAGE + "gl.LevelRendererDrawSetupMixin",
			PACKAGE + "gl.LevelRendererUploadMixin");

	private boolean sodium;
	private boolean customModelRenderer;

	@Override
	public void onLoad(String mixinPackage) {
		sodium = FabricLoader.getInstance().isModLoaded("sodium");
		customModelRenderer = sodium || FabricLoader.getInstance().isModLoaded("iris")
				|| FabricLoader.getInstance().isModLoaded("canvas")
				|| FabricLoader.getInstance().isModLoaded("entity_model_features");
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (customModelRenderer && mixinClassName.startsWith(PACKAGE + "model.")) return false;
		return !sodium || !(VANILLA_CHUNK_MIXINS.contains(mixinClassName)
				|| mixinClassName.startsWith(PACKAGE + "arena.")
				|| mixinClassName.startsWith(PACKAGE + "occlusion."));
	}

	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
	@Override public List<String> getMixins() { return null; }
	@Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
	@Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}

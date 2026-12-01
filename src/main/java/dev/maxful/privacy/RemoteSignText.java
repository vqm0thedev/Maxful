package dev.maxful.privacy;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.block.entity.SignText;

import java.util.ArrayDeque;

/** Sign edit packets must contain text supplied by the server or typed by the player. */
public final class RemoteSignText {
	private static final int MAX_LINE_LENGTH = 384;

	private RemoteSignText() {}

	public static SignText forEditing(SignText sign) {
		return new SignText(plainLines(sign, false), plainLines(sign, true), sign.getColor(), sign.hasGlowingText());
	}

	private static Component[] plainLines(SignText sign, boolean filtered) {
		Component[] lines = new Component[SignText.LINES];
		for (int i = 0; i < lines.length; i++) {
			lines[i] = Component.literal(plainText(sign.getMessage(i, filtered)));
		}
		return lines;
	}

	static String plainText(Component root) {
		StringBuilder result = new StringBuilder();
		ArrayDeque<Component> pending = new ArrayDeque<>();
		pending.push(root);
		while (!pending.isEmpty() && result.length() < MAX_LINE_LENGTH) {
			Component part = pending.pop();
			String supplied = switch (part.getContents()) {
				case PlainTextContents text -> text.text();
				case TranslatableContents translation -> translation.getFallback();
				default -> null;
			};
			if (supplied != null) {
				int end = Math.min(supplied.length(), MAX_LINE_LENGTH - result.length());
				if (end > 0 && end < supplied.length() && Character.isHighSurrogate(supplied.charAt(end - 1))
						&& Character.isLowSurrogate(supplied.charAt(end))) {
					result.append(supplied, 0, end - 1);
					break;
				}
				result.append(supplied, 0, end);
			}
			var siblings = part.getSiblings();
			for (int i = siblings.size() - 1; i >= 0; i--) pending.push(siblings.get(i));
		}
		return result.toString();
	}
}

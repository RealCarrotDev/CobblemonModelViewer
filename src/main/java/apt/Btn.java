package apt;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

/** A flat button. It's blue while "lit" is true. */
class Btn extends Button {
  private final BooleanSupplier lit;
  Btn(String s, Runnable r, int x, int y, int w, int h, BooleanSupplier lit, String tip) { super(x, y, w, h, Component.literal(s), b -> r.run(), DEFAULT_NARRATION); this.lit = lit; if (tip != null) setTooltip(Tooltip.create(Component.literal(tip))); }
  @Override protected void renderWidget(GuiGraphics g, int mx, int my, float d) {
    boolean l = lit != null && lit.getAsBoolean(); int x = getX(), y = getY(), x2 = x + width, y2 = y + height;
    g.fill(x, y, x2, y2, l ? (isHovered() ? 0xFF4A86D8 : 0xFF3A72C0) : isHovered() ? 0xFF4A505C : 0xFF31363F); g.fill(x, y2 - 1, x2, y2, l ? 0xFF2A5490 : 0xFF20242B);
    var f = Minecraft.getInstance().font; String s = f.plainSubstrByWidth(getMessage().getString(), width - 4); g.drawString(f, s, x + (width - f.width(s) + 1) / 2, y + (height - 8) / 2, l ? 0xFFFFFF : 0xE4E6EA, false);
  }
  @Override public void playDownSound(SoundManager m) {}
}

package apt;
import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.*;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.VaryingModelRepository;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import apt.mixin.*;
import com.cobblemon.mod.common.client.render.layer.PokemonOnShoulderRenderer;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import java.nio.file.*;
import java.util.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/** Opens any .bbmodel (button, or drop it on the window) and plays its animations in the real game. */
public class Mine extends Screen {
  static final Path PACK = Path.of("resourcepacks/AptModel").toAbsolutePath(), LAST = Path.of("last_model.txt").toAbsolutePath();
  final PokemonEntity e; Path file; long stamp; BB bb; String msg = ""; boolean bad, picking; int tex, anim = -1, since, n; boolean auto, dropOnce;
  static final double TURN = -25, TILT = 6; double orbit = TURN, pitch = TILT, zoom = 1;
  // quick angles: name, turn, tilt
  static final Object[][] ANGLES = {{"Front", 0.0, 4.0}, {"Left", 90.0, 4.0}, {"Back", 180.0, 4.0}, {"Right", 270.0, 4.0}, {"Top", 0.0, 89.0}, {"Below", 0.0, -60.0}}; int angle = -1; boolean resetShown;
  void angle(int i) { angle = i; orbit = (double) ANGLES[i][1]; pitch = (double) ANGLES[i][2]; cam.center(); rebuildWidgets(); }
  void resetView() { angle = -1; orbit = TURN; pitch = TILT; zoom = 1; cam.center(); rebuildWidgets(); }
  boolean looked() { return orbit != TURN || pitch != TILT || zoom != 1 || cam.px != 0 || cam.py != 0 || cam.pz != 0; }
  Mine(PokemonEntity e) { super(Component.literal("Model viewer")); this.e = e; e.noCulling = true; }

  static final int BAR = 24, ROW = 12, LINE = 0xFF454B56, BOX = 0xE0191C22;
  Btn add(String t, Runnable r, int x, int y, int w, int h, java.util.function.BooleanSupplier lit, String tip) { return addRenderableWidget(new Btn(t, r, x, y, w, h, lit, tip)); }
  Btn add(String t, Runnable r, int x, int y, int w) { return add(t, r, x, y, w, 16, null, null); }
  /** The list on the left, and the free part between it and the window on the right. */
  int lw, ly, lh, fl, fr, mid, listTop; boolean hidden; record Lab(String s, int x, int y) {} final List<Lab> labs = new ArrayList<>(); int[] strip; // texts next to small buttons
  @Override protected void init() {
    labs.clear(); if (bb == null) panel = 0; lw = Math.min(136, width / 5); ly = BAR + 4; lh = height - 2 * BAR - 8; pw = Math.min(330, (int) ((width - lw) * 0.46)); px = width - pw - 4; py = ly; ph = lh;
    fl = hidden || bb == null ? 0 : lw + 8; fr = hidden || panel == 0 ? width : px - 4; mid = (fl + fr) / 2; if (hidden) return;
    if (bb == null) { add("Open model...", this::choose, mid - 60, height / 2 + 6, 120, 20, () -> true, null); return; }
    add("Open...", this::choose, 4, 4, 58, 16, null, "Open another .bbmodel, or drop one on the window");
    String[] tabs = {"Texture", "Particles", "Sound"}, tt = {"See the flat texture next to the model", "Play Cobblemon's particles or your own", "Play Cobblemon's sounds or your own"}; for (int i = 0; i < 3; i++) { int k = i + 1; add(tabs[i], () -> panel(k), width - 4 - (3 - i) * 62 + 2, 4, 60, 16, () -> panel == k, tt[i]); }
    if (bb.anims.size() > 1) add("Auto", () -> { auto = !auto; if (auto) play(Math.max(0, anim)); }, 4 + lw - 38, ly + 2, 36, 13, () -> auto, "Play them all, one after the other");
    // bottom bar: where the model is on the left, how it looks on the right
    String[] pn = {"Ground", "L shoulder", "R shoulder", "On water", "Underwater"}; List<Object[]> r = new ArrayList<>();
    if (bb.textures.size() > 1) r.add(new Object[]{"Variant " + (tex + 1) + "/" + bb.textures.size(), (Runnable) () -> { texture((tex + 1) % bb.textures.size()); rebuildWidgets(); }, null, "Next version of the model, like shiny"});
    if (bb.glows) r.add(new Object[]{"Glow", (Runnable) () -> { glow = !glow; texture(tex); }, (java.util.function.BooleanSupplier) () -> glow, "Show the glowing layer"});
    r.add(new Object[]{"Night", (Runnable) () -> { night = !night; var sv = Minecraft.getInstance().getSingleplayerServer(); String c = "time set " + (night ? 18000 : 5000); sv.execute(() -> sv.getCommands().performPrefixedCommand(sv.createCommandSourceStack().withSuppressedOutput(), c)); }, (java.util.function.BooleanSupplier) () -> night, null});
    r.add(new Object[]{"Mute", (Runnable) () -> Snd.set(Snd.volume == 0 ? 0.5 : Snd.volume, !Snd.on), (java.util.function.BooleanSupplier) () -> !Snd.on, "Turn all sounds off"});
    int bw = Math.min(70, (width - 20) / (5 + r.size())); if (bw < 64) pn = new String[]{"Ground", "L shldr", "R shldr", "Water", "Under"}; if (bw < 64 && bb.textures.size() > 1) r.get(0)[0] = (tex + 1) + "/" + bb.textures.size(); int yb = height - BAR + 4; for (int i = 0; i < 5; i++) { int k = i; add(pn[i], () -> put(k), 4 + i * bw, yb, bw - 2, 16, () -> place == k, null); }
    for (int i = 0; i < r.size(); i++) { Object[] o = r.get(i); add((String) o[0], (Runnable) o[1], width - 2 - (r.size() - i) * bw, yb, bw - 2, 16, (java.util.function.BooleanSupplier) o[2], (String) o[3]); }
    // small settings above the bottom bar
    List<Object[]> q = new ArrayList<>(); q.add(new Object[]{"Size " + num(scale), (Runnable) () -> size(-0.05, 0), (Runnable) () -> size(0.05, 0)});
    if (sh()) q.add(new Object[]{"Hitbox width " + num(wide), (Runnable) () -> size(0, -0.05), (Runnable) () -> size(0, 0.05)}); if (place == 3) q.add(new Object[]{"Depth " + num(depth), (Runnable) () -> deep(-1), (Runnable) () -> deep(1)});
    String[] wn = {"Player: still", "Player: walking", "Player: sneaking"}; if (sh()) q.add(new Object[]{wn[walkMode], (Runnable) () -> { walkMode = (walkMode + 1) % 3; rebuildWidgets(); }, null});
    q.add(new Object[]{angle < 0 ? "Angle" : "Angle: " + ANGLES[angle][0], (Runnable) () -> angle((angle + 1) % ANGLES.length), "Front, left, back, right, top and below"}); resetShown = looked(); angleShown = angle; if (resetShown) q.add(new Object[]{"Reset view", (Runnable) this::resetView, "Or press R"}); 
    // as many next to each other as fit, the rest on the next line
    List<List<Object[]>> lines = new ArrayList<>(); int used = 0; for (Object[] o : q) { int w = wide(o) + 8; if (lines.isEmpty() || used + w > fr - fl - 8) { lines.add(new ArrayList<>()); used = 0; } lines.get(lines.size() - 1).add(o); used += w; }
    strip = null; int y = height - BAR - 20 - (lines.size() - 1) * 19; for (var line : lines) { int tot = -8; for (Object[] o : line) tot += wide(o) + 8; int x = mid - tot / 2; int[] bx = {x - 6, y - 3, x + tot + 6, y + 19}; strip = strip == null ? bx : new int[]{Math.min(strip[0], bx[0]), strip[1], Math.max(strip[2], bx[2]), bx[3]};
      for (Object[] o : line) { int w = font.width((String) o[0]); if (o[2] instanceof Runnable r2) { labs.add(new Lab((String) o[0], x, y + 4)); add("-", (Runnable) o[1], x + w + 4, y, 16); add("+", r2, x + w + 22, y, 16); } else add((String) o[0], (Runnable) o[1], x, y, w + 12, 16, null, (String) o[2]); x += wide(o) + 8; } y += 19; }
    panelButtons();
  }
  int wide(Object[] o) { return font.width((String) o[0]) + (o[2] instanceof Runnable ? 38 : 12); }
  void deep(int d) { depth = Math.max(-2, Math.min(12, Math.round(depth * 10 + d) / 10.0)); rebuildWidgets(); }
  @Override public boolean keyPressed(int k, int sc, int m) { if (k == 72 && !(getFocused() instanceof EditBox) && bb != null) { hidden = !hidden; if (hidden) seen("hide", 0); rebuildWidgets(); return true; } if (k == 82 && !(getFocused() instanceof EditBox) && bb != null) { resetView(); return true; } return super.keyPressed(k, sc, m); }
  /** The window on the right: 0 = closed, 1 = texture, 2 = particles, 3 = sounds. */
  int panel, px, py, pw, ph, shown; boolean glow = true, night; double tz = 1, tx, ty;
  void panel(int p) { panel = panel == p ? 0 : p; if (panel == 1) show(tex); rebuildWidgets(); }
  void show(int i) { shown = i; tz = 1; tx = ty = 0; }
  void panelButtons() {
    if (panel == 0) return; int b = py + ph - 20;
    if (panel == 1) {
      shown = Math.min(shown, bb.all.size() - 1); var t = bb.all.get(shown); int x = px + 4;
      if (bb.all.size() > 1) { add("<", () -> turn(-1), x, b, 18); add(">", () -> turn(1), x + 20, b, 18); x += 46; }
      if (t.moves()) { add("Slower", () -> speed(-1), x, b, 46); add("Faster", () -> speed(1), x + 48, b, 46); x += 102; }
      if (bb.numbered) add("Join frames", () -> { BB.join = !BB.join; tex = 0; show(0); reopen(); }, x, b, 70, 16, () -> BB.join, "Treat name_1, name_2, name_3 as one animated texture");
      return;
    }
    search = new EditBox(font, px + 4, py + 4, pw - 82, 16, Component.literal("Search")); search.setHint(Component.literal(panel == 2 ? "Search, like spark" : "Search, like arcanine")); search.setMaxLength(60); search.setValue(find[panel]); search.setResponder(s -> { find[panel] = s; tops[panel] = 0; }); addRenderableWidget(search);
    if (panel == 2) {
      add("Open file...", this::chooseFx, px + pw - 74, py + 4, 70, 16, null, "A .particle.json from Snowstorm");
      add("<", () -> spot(-1), px + 4, b, 18); add(">", () -> spot(1), px + 24, b, 18);
      add("Repeat", () -> repeat = !repeat, px + pw - 94, b, 46, 16, () -> repeat, null); add("Stop", () -> { fx = null; Fx.stop(); }, px + pw - 46, b, 42);
    } else {
      add("Open file...", this::chooseSnd, px + pw - 74, py + 4, 70, 16, null, "An .ogg sound");
      boolean wide = pw >= 245; int vx = px + (wide ? 72 : 46); labs.add(new Lab((wide ? "Volume " : "Vol ") + Math.round(Snd.volume * 100) + (wide ? "%" : ""), px + 5, b + 4)); add("-", () -> loud(-0.1), vx, b, 16); add("+", () -> loud(0.1), vx + 18, b, 16);
      add(wide ? "With animation" : "With anim", () -> with = !with, px + pw - (wide ? 138 : 92), b, wide ? 88 : 56, 16, () -> with, "Plays the chosen sound every time the animation starts"); add("Stop", () -> { snd = null; Snd.stop(); }, px + pw - (wide ? 46 : 34), b, wide ? 42 : 30);
    }
  }
  // sounds
  ResourceLocation snd; boolean with; String sndDir = "";
  void loud(double d) { Snd.set(Math.round((Snd.volume + d) * 10) / 10.0, true); rebuildWidgets(); if (snd != null && Snd.active() == 0) Snd.play(snd); }
  void snd(ResourceLocation r) { snd = r; Snd.stop(); Snd.play(r); if (!Snd.on) bad("Sound is muted. Click Mute at the bottom right to hear it"); }
  void chooseSnd() { pick("Pick a sound", "*.ogg", "Sounds (*.ogg)", sndDir, p -> { sndDir = p.getParent() + "\\"; openSnd(p); }); }
  void openSnd(Path p) { try { var r = Snd.load(p); panel = 3; find[3] = ""; tops[3] = 0; note = ""; snd(r); } catch (Exception x) { bad(x.getMessage() == null ? "That file could not be read" : x.getMessage()); } rebuildWidgets(); }
  void turn(int d) { show(Math.floorMod(shown + d, bb.all.size())); var t = bb.all.get(shown); if (!t.glow()) texture((int) bb.all.subList(0, shown).stream().filter(q -> !q.glow()).count()); rebuildWidgets(); }
  void speed(int d) { double f = Math.round(bb.all.get(shown).fps()); BB.speed = Math.max(1, Math.min(60, f + d)); reopen(); }
  void reopen() { open(file); }
  // particles
  EditBox search; final String[] find = {"", "", "", ""}; final int[] tops = new int[4]; String at = "root"; int quiet; boolean repeat = true, waiting; ResourceLocation fx;
  List<ResourceLocation> found() {
    var own = panel == 2 ? Fx.mine.keySet() : Snd.mine.keySet(); var all = panel == 2 ? Fx.all().keySet() : Snd.game().apt$registry().keySet(); String[] w = find[panel].toLowerCase().trim().split("\\s+"); List<ResourceLocation> l = new ArrayList<>(own);
    all.stream().filter(r -> !own.contains(r) && !r.getNamespace().equals("apt")).sorted(Comparator.comparing((ResourceLocation r) -> !r.getNamespace().equals("cobblemon")).thenComparing(ResourceLocation::getPath)).forEach(l::add); l.removeIf(r -> { String n = label(r).toLowerCase(); for (String q : w) if (!n.contains(q)) return true; return false; }); return l;
  }
  static String label(ResourceLocation r) { String s = Snd.mine.get(r); return s != null ? s : r.getNamespace().equals("cobblemon") ? r.getPath() : r.toString(); }
  List<ResourceLocation> rows = List.of(); String rowKey = ""; // the sorted list is only made again when something changed
  List<ResourceLocation> list() { String k = panel + find[panel] + Fx.mine.size() + " " + Snd.mine.size(); if (!k.equals(rowKey)) { rowKey = k; rows = found(); } return rows; }
  int lines(int h) { return Math.max(1, h / ROW); }
  int listY() { return py + 26; } int listH() { return ph - 26 - 50; } int animY() { return ly + 19; } int animH() { return lh - 21; }
  void spot(int d) { List<String> l = spots(); at = l.get(Math.floorMod(Math.max(0, l.indexOf(at)) + d, l.size())); if (fx != null) fx(fx); }
  List<String> spots() { List<String> l = new ArrayList<>(st().getLocatorStates().keySet()); l.remove("root"); Collections.sort(l); l.add(0, "root"); return l; }
  void fx(ResourceLocation r) { Fx.stop(); fx = r; quiet = 0; waiting = Fx.busy; if (!sh() && !Fx.busy) { try { Fx.play(e, st(), r, at); } catch (Throwable x) { Test.L.warn("particle " + r, x); bad(r + " could not be played"); } } }
  void bad(String s) { note = s; }
  void chooseFx() { pick("Pick a particle file", "*.json", "Particle files (*.particle.json)", fxDir, p -> { fxDir = p.getParent() + "\\"; openFx(p); }); } String fxDir = "";
  void openFx(Path p) { List<String> w = new ArrayList<>(); try { ResourceLocation r = Fx.load(p, w); panel = 2; find[2] = ""; tops[2] = 0; note = w.isEmpty() ? "" : w.get(0); fx(r); Test.L.info("PARTICLE {} {}", r, w); } catch (Exception x) { bad(x.getMessage()); } rebuildWidgets(); }
  void fxTick() {
    for (var en : List.copyOf(Fx.mine.entrySet())) if (n % 20 == 0) { long t = time(en.getValue()); Long o = Fx.stamps.get(en.getValue()); if (t != 0 && o != null && t != o) { boolean on = en.getKey().equals(fx); List<String> w = new ArrayList<>(); try { Fx.load(en.getValue(), w); note = w.isEmpty() ? "" : w.get(0); if (on) fx(fx); } catch (Exception x) { Fx.stamps.put(en.getValue(), t); bad(x.getMessage()); } } }
    if (fx == null || Fx.busy || sh() || Fx.playing()) { quiet = 0; return; } if (++quiet >= 25 && (repeat || waiting)) fx(fx);
  }
  @Override public boolean mouseClicked(double x, double y, int b) {
    if (super.mouseClicked(x, y, b)) return true; setFocused(null);
    if (hidden) return false;
    if (bb != null && x >= 4 && x < 4 + lw && y >= animY() && y < animY() + animH()) { int i = listTop + (int) ((y - animY()) / ROW); if (i < bb.anims.size()) { auto = false; play(i); } return true; }
    if (panel > 1 && in(x, y)) { int i = (int) Math.floor((y - listY()) / ROW); var l = list(); if (i >= 0 && i < lines(listH()) && tops[panel] + i < l.size()) { if (panel == 2) fx(l.get(tops[panel] + i)); else snd(l.get(tops[panel] + i)); } return true; } return false;
  }
  boolean in(double x, double y) { return panel > 0 && !hidden && x >= px && x < px + pw && y >= py && y < py + ph; }
  /** A box with rows to click, and a bar that shows how far down it is. */
  int rows(GuiGraphics g, int x, int y, int w, int h, int n, int top, int on, int mx, int my, java.util.function.IntFunction<String> name) {
    int c = lines(h); top = Math.max(0, Math.min(top, n - c)); boolean more = n > c; int w2 = more ? w - 5 : w;
    for (int i = 0; i < c && top + i < n; i++) { int q = top + i, yy = y + i * ROW; if (q == on) g.fill(x, yy, x + w2, yy + ROW, 0xFF3A72C0); else if (mx >= x && mx < x + w2 && my >= yy && my < yy + ROW) g.fill(x, yy, x + w2, yy + ROW, 0xFF343A45);
      String s = name.apply(q), t = font.width(s) <= w2 - 6 ? s : font.plainSubstrByWidth(s, w2 - 14) + "..."; g.drawString(font, t, x + 3, yy + 2, q == on ? 0xFFFFFF : 0xD4D8DE, false); }
    if (more) { int bh = Math.max(12, h * c / n), by = y + (h - bh) * top / Math.max(1, n - c); g.fill(x + w - 3, y, x + w, y + h, 0xFF262A32); g.fill(x + w - 3, by, x + w, by + bh, 0xFF6A7280); } return top;
  }
  void box(GuiGraphics g, int x, int y, int w, int h) { g.fill(x, y, x + w, y + h, BOX); g.renderOutline(x, y, w, h, LINE); }
  void drawPanel(GuiGraphics g, int mx, int my) {
    if (panel == 0 || bb == null) return; box(g, px, py, pw, ph); int b = py + ph - 22;
    if (panel == 1) {
      var t = bb.all.get(Math.min(shown, bb.all.size() - 1)); int i = t.moves() ? (int) Math.floor(st().getAnimationSeconds() * t.fps()) % t.res().size() : 0, aw = pw - 8, ah = ph - 52, x0 = px + 4, y0 = py + 26;
      double z = Math.min(aw / (double) t.w(), ah / (double) t.h()) * tz, w = t.w() * z, h = t.h() * z, x = x0 + (aw - w) / 2 + tx, y = y0 + (ah - h) / 2 + ty;
      g.enableScissor(x0, y0, x0 + aw, y0 + ah); int xa = (int) Math.max(x0, x), ya = (int) Math.max(y0, y), xb = (int) Math.min(x0 + aw, x + w), yb = (int) Math.min(y0 + ah, y + h);
      g.drawManaged(() -> { g.fill(xa, ya, xb, yb, 0xFF48484E); for (int cy = ya; cy < yb; cy += 8) for (int cx = xa + (cy - ya) / 8 % 2 * 8; cx < xb; cx += 16) g.fill(cx, cy, Math.min(xb, cx + 8), Math.min(yb, cy + 8), 0xFF606068); });
      RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); g.pose().pushPose(); g.pose().translate(x, y, 0); g.pose().scale((float) z, (float) z, 1); g.blit(ResourceLocation.parse(t.res().get(i)), 0, 0, 0f, 0f, t.w(), t.h(), t.w(), t.h()); g.pose().popPose(); RenderSystem.disableBlend(); g.disableScissor();
      g.drawString(font, font.plainSubstrByWidth(t.name() + (t.glow() ? " (glow layer)" : ""), pw - 8), px + 4, py + 4, 0xFFFFFF);
      int ux = (int) Math.floor((mx - x) / z), uy = (int) Math.floor((my - y) / z); String s = t.w() + "x" + t.h() + (t.moves() ? "  Frame " + (i + 1) + "/" + t.res().size() + "  " + num(t.fps()) + " FPS" : "") + (mx >= x0 && mx < x0 + aw && my >= y0 && my < y0 + ah && ux >= 0 && uy >= 0 && ux < t.w() && uy < t.h() ? "  Pixel " + ux + ", " + uy : "");
      g.drawString(font, s, px + 4, py + 15, 0xC0C0C0);
    } else {
      var l = list(); tops[panel] = rows(g, px + 4, listY(), pw - 8, listH(), l.size(), tops[panel], l.indexOf(panel == 2 ? fx : snd), mx, my, i -> (Fx.mine.containsKey(l.get(i)) || Snd.mine.containsKey(l.get(i)) ? "\u00a7e" : "") + label(l.get(i)));
      g.drawString(font, l.size() + (panel == 2 ? " particles" : " sounds") + ", click one to play it", px + 5, b - 22, 0xA8AEB8, false);
      if (panel == 2) g.drawString(font, font.plainSubstrByWidth(sh() ? "The shoulder view doesn't show particles" : "Plays at: " + at, pw - 10), px + 5, b - 11, sh() ? 0xFFD060 : 0xFFFFFF, false);
      else g.drawString(font, font.plainSubstrByWidth(snd == null ? (with ? "Pick a sound to play with the animation" : "") : (with ? "Plays with the animation: " : "Chosen: ") + label(snd), pw - 10), px + 5, b - 11, 0xFFFFFF, false);
    }
  }
  static String num(double d) { return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d); }
  static String lastFolder() { try { return Path.of(Files.readString(LAST).trim()).getParent() + "\\"; } catch (Exception x) { return ""; } }
  void choose() { pick("Pick a Blockbench model", "*.bbmodel", "Blockbench models (*.bbmodel)", file != null ? file.getParent() + "\\" : lastFolder(), this::open); }
  void pick(String title, String filter, String kind, String dir, java.util.function.Consumer<Path> then) {
    if (picking) return; picking = true;
    Thread t = new Thread(() -> { String r = null;
      try (MemoryStack s = MemoryStack.stackPush()) { PointerBuffer f = s.mallocPointer(1); f.put(s.UTF8(filter)).flip();
        r = TinyFileDialogs.tinyfd_openFileDialog(title, dir, f, kind, false); } catch (Throwable x) { Test.L.error("dialog", x); }
      String q = r; Minecraft.getInstance().execute(() -> { picking = false; if (q != null) then.accept(Path.of(q)); }); }, "pick"); t.setDaemon(true); t.start();
  }
  @Override public void onFilesDrop(List<Path> l) { for (Path p : l) if (p.toString().toLowerCase().endsWith(".bbmodel")) { open(p); return; } for (Path p : l) if (bb != null) { String q = p.toString().toLowerCase(); if (q.endsWith(".json")) { openFx(p); return; } if (q.endsWith(".ogg")) { openSnd(p); return; } } msg = bb == null ? "Please drop a .bbmodel file" : "Please drop a .bbmodel, .particle.json or .ogg file"; bad = true; }
  static long time(Path p) { try { return Files.getLastModifiedTime(p).toMillis(); } catch (Exception x) { return 0; } }

  void open(Path p) {
    boolean same = p.equals(file) && bb != null; String keep = same && anim >= 0 ? bb.anims.get(anim).name() : null; BB old = bb;
    if (!same) { BB.speed = 0; BB.join = true; shown = 0; at = "root"; fx = null; Fx.stop(); snd = null; with = false; listTop = 0; } file = p; stamp = time(p);
    try {
      BB b = BB.convert(p, PACK, String.valueOf(System.currentTimeMillis()));
      var info = new PackLocationInfo("apt", Component.literal("apt"), net.minecraft.server.packs.repository.PackSource.BUILT_IN, Optional.empty());
      try (var rm = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(new PathPackResources(info, PACK)))) {
        BedrockAnimationRepository.INSTANCE.loadAnimations(rm, List.of("bedrock/pokemon/animations"));
        var v = VaryingModelRepository.INSTANCE; v.registerModels(rm); v.registerJsonPosers(rm); v.registerVariations(rm);
      }
      for (var a : b.anims) if (BedrockAnimationRepository.INSTANCE.getAnimationOrNull("apt_model", "animation.apt_model." + a.id()) == null) b.warnings.add("The game could not read \"" + a.name() + "\"");
      bb = b; bad = false; msg = p.getFileName().toString(); try { Files.writeString(LAST, p.toString()); } catch (Exception x) {}
      texture(same && tex < b.textures.size() ? tex : 0); int k = 0; for (int i = 0; i < b.anims.size(); i++) { if (b.anims.get(i).name().equals(keep)) { k = i; break; } if (keep == null && b.anims.get(k).name().contains("idle") == false && b.anims.get(i).name().contains("idle")) k = i; }
      if (!same) { zoom = 1; cam.center(); auto = false; place = 0; depth = 0.4; note = ""; seat(); } anim = -1; if (!b.anims.isEmpty()) play(k); else st().setPose("rest");
      Test.L.info("MODEL {} cubes={} anims={} textures={} warnings={}", p.getFileName(), b.cubes, b.anims.size(), b.textures, b.warnings);
    } catch (Throwable x) { bad = true; msg = p.getFileName() + ": " + (x.getMessage() == null ? "could not be opened" : x.getMessage()); Test.L.warn("MODEL FAILED " + p, x); if (bb != null && !same) { bb = null; anim = -1; } tex = 0; seat(); }
    rebuildWidgets();
  }
  PosableState st() {
    if (!sh()) return (PosableState) e.getDelegate();
    for (Object l : ((LayersAccessor) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(man)).apt$layers()) if (l instanceof PokemonOnShoulderRenderer<?> r) return place == 1 ? r.getLeftState() : r.getRightState();
    throw new IllegalStateException("no shoulder layer");
  }
  /** 0 = on the ground, 1 = left shoulder, 2 = right shoulder (drawn by Cobblemon's own shoulder code on a test player). */
  int place, walkMode; RemotePlayer man;
  void put(int p) {
    if (p != place) cam.center(); place = p; seat(); anim = -1; if (bb == null || bb.anims.isEmpty()) { rebuildWidgets(); return; }
    // best match first; a name has to contain every word of a line, "!" means it must not
    String[][] want = {{"idle !water !surface !air", "idle"}, {"shoulder_left", "left_shoulder"}, {"shoulder_right", "right_shoulder"},
      {"surface idle !cry", "surface swim !cry", "surface !cry !recoil", "float", "water idle !under", "swim !under"}, {"under swim", "under", "water swim !surface", "swim !surface", "water !surface"}};
    String[] name = {"idle", "shoulder_left", "shoulder_right", "water surface", "underwater or swim"}; int k = -1;
    for (String w : want[p]) for (int i = 0; i < bb.anims.size() && k < 0; i++) { String n = bb.anims.get(i).name().toLowerCase(); boolean ok = true; for (String q : w.split(" ")) ok &= q.startsWith("!") ? !n.contains(q.substring(1)) : n.contains(q); if (ok) k = i; }
    note = p > 0 && k < 0 ? "No " + name[p] + " animation in this file yet, so this is another one" : "";
    if (k < 0) for (int i = 0; i < bb.anims.size() && k < 0; i++) if (bb.anims.get(i).name().contains("idle")) k = i;
    play(Math.max(0, k)); rebuildWidgets();
  }
  String note = "";
  void seat() {
    var mc = Minecraft.getInstance();
    if (man == null) { man = new RemotePlayer(mc.level, new GameProfile(UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"), "Player")) {
        @Override protected void updateWalkAnimation(float moved) { super.updateWalkAnimation(walkMode == 1 ? 0.216f : 0); } // stands still, but the legs move like at normal walking speed
      }; man.setId(-777); mc.level.addEntity(man); man.noCulling = true; }
    boolean hide = bb == null; pool(); double me = !sh() && !hide ? ground() : -120, him = !sh() || hide ? -120 : -60;
    e.moveTo(0.5, me, 0.5, 0, 0); e.setYBodyRot(0); e.setYHeadRot(0); man.moveTo(0.5, him, 0.5, 0, 0); man.setYBodyRot(0); man.setYHeadRot(0); man.yBodyRotO = man.yHeadRotO = 0;
    CompoundTag t = new CompoundTag(); if (sh() && !hide) { t.putString("id", "cobblemon:pokemon"); t.putUUID("shoulder_uuid", UUID.randomUUID()); t.putString("shoulder_species", "cobblemon:ditto"); t.putString("shoulder_form", "");
      ListTag a = new ListTag(); if (tex > 0) a.add(StringTag.valueOf("apt-tex-" + tex)); if (glow) a.add(StringTag.valueOf("apt-glow")); t.put("shoulder_aspects", a); t.putFloat("shoulder_scale", 1f); t.put("shoulder_item", new CompoundTag()); }
    ((PlayerInvoker) man).apt$left(place == 1 ? t : new CompoundTag()); ((PlayerInvoker) man).apt$right(place == 2 ? t : new CompoundTag()); wait = true; if (since > -6) since = -6;
  }
  static void hold(net.minecraft.world.entity.Entity x, double y) { x.setDeltaMovement(0, 0, 0); x.setAirSupply(x.getMaxAirSupply()); if (Math.abs(x.getY() - y) > 0.01 || Math.abs(x.getX() - 0.5) > 0.01) x.moveTo(0.5, y, 0.5, 0, 0); }
  boolean sh() { return place == 1 || place == 2; }
  double depth = 0.4; int tankR, tankD; // tank in the world now: half width and depth in blocks, 0 = none
  double tall() { return bb == null ? 1 : Math.max(0.5, (bb.maxY - Math.min(0, bb.minY)) / 16) * scale; }
  /** Height of the model's feet. Real water is 1/9 block lower than a full block. */
  double ground() { return place == 3 ? -60 + tankD - 1 / 9.0 - depth : place == 4 ? -60 + Math.max(0.3, (tankD - tall()) / 2) : -60; }
  /** A see-through tank (invisible walls) of real water, big enough for the model. */
  void pool() {
    int r = 0, d = 0; if (place >= 3 && bb != null) { r = Math.min(22, (int) Math.ceil(bb.rad / 16 * scale * 1.25 + 1)); d = Math.min(16, place == 3 ? Math.max(3, (int) Math.ceil(tall() * 0.6 + 1)) : (int) Math.ceil(tall() * 1.25 + 1.5)); }
    if (r == tankR && d == tankD) return; int or = tankR, od = tankD; tankR = r; tankD = d; int nr = r, nd = d; var sv = Minecraft.getInstance().getSingleplayerServer();
    sv.execute(() -> { java.util.function.Consumer<String> c = x -> sv.getCommands().performPrefixedCommand(sv.createCommandSourceStack().withSuppressedOutput(), x);
      if (od > 0) for (int y = od - 1; y >= 0; y--) c.accept("fill " + -(or + 1) + " " + (-60 + y) + " " + -(or + 1) + " " + (or + 1) + " " + (-60 + y) + " " + (or + 1) + " air");
      for (int y = 0; y < nd; y++) { int o = nr + 1, h = -60 + y; c.accept("fill " + -o + " " + h + " " + -o + " " + o + " " + h + " " + o + " barrier outline"); c.accept("fill " + -nr + " " + h + " " + -nr + " " + nr + " " + h + " " + nr + " water"); } });
  }
  void size(double ds, double dw) { var sp = e.getPokemon().getSpecies(); scale = Math.round(Math.max(0.1, scale + ds) * 100) / 100.0; wide = Math.round(Math.max(0.1, wide + dw) * 100) / 100.0; sp.setBaseScale((float) scale); sp.setHitbox(EntityDimensions.scalable((float) wide, sp.getHitbox().height())); e.refreshDimensions(); pool(); if (minecraft != null) rebuildWidgets(); }
  double scale = 1, wide = 0.5;
  void texture(int i) { tex = i; Set<String> a = new HashSet<>(e.getAspects()); a.removeIf(s -> s.startsWith("apt-")); if (i > 0) a.add("apt-tex-" + i); if (glow) a.add("apt-glow"); e.getEntityData().set(PokemonEntity.Companion.getASPECTS(), a); seat(); }
  final Set<String> broken = new HashSet<>();
  void play(int i) { anim = i; since = wait ? -6 : -2; wait = false; n = 0; Snd.stop(); int c = lines(animH()); if (i < listTop || i >= listTop + c) listTop = i - c / 2; } boolean wait;
  /** Tries the animation on no bones and then the real ones, so a mistyped formula gives a message instead of a crash. */
  boolean safe(BB.Anim a) {
    var m = st().getCurrentModel();
    try { var b = BedrockAnimationRepository.INSTANCE.getAnimation("apt_model", "animation.apt_model." + a.id()); for (int i = 0; i <= 8; i++) b.run(m, st(), (float) (a.length() * i / 8.01), 0, 0, 0, 1f); return true; }
    catch (Throwable x) { Test.L.warn("bad animation " + a.name(), x); String w = "\"" + a.name() + "\" has a formula the game can't read"; if (!bb.warnings.contains(w)) bb.warnings.add(w); return false; }
  }
  @Override public void tick() {
    var pl = Minecraft.getInstance().player; if (pl == null) return;
    hold(e, !sh() && bb != null ? ground() : -120); if (man != null) hold(man, sh() && bb != null ? -60 : -120);
    if (man != null && sh()) { man.setPose(walkMode == 2 ? Pose.CROUCHING : Pose.STANDING); }
    if (file != null && ++n % 20 == 0 && !Fx.busy) { long t = time(file); if (t != 0 && t != stamp) { stamp = t; open(file); } }
    if (bb != null && Fx.busy) return; if (bb != null) fxTick();
    if (bb != null && anim >= 0) { since++; var a = bb.anims.get(anim); int len = (int) Math.ceil(a.length() * 20);
      if (since == 0) { if (st().getCurrentModel() == null) { since = -2; return; } st().getQuirks().clear(); st().setActiveAnimations(); Snd.stop(); st().setPose("rest"); if (!safe(a)) since = -100000; else if (a.loop()) st().setPose(a.id()); }
      if (with && snd != null && (a.loop() ? since >= 0 && since % Math.max(1, len) == 0 : since >= 0 && since % (len + 14) == 4)) { Snd.stop(); Snd.play(snd); }
      if (since >= 0 && !a.loop() && since % (len + 14) == 4) st().addFirstAnimation(new LinkedHashSet<>(List.of("q.bedrock_stateful('apt_model', '" + a.id() + "')")));
      if (auto && since > Math.max(80, (len + 14) * (a.loop() ? 1 : 2))) play((anim + 1) % bb.anims.size()); }
  }
  float legs, back, swing, wide0; int steps; // for the test: do the player's legs jump back, or suddenly swing wider or narrower?
  double lo, hi; boolean died, hurt; int frames, moved; float seen; // for the test: does the animation move on every frame?
  final Cam cam = new Cam();
  void camera() {
    double h = bb == null ? 1 : Math.max(0.5, (bb.maxY - Math.min(0, bb.minY)) / 16), r = bb == null ? 0.5 : bb.rad / 16, td = (Math.max(h * 1.9, r * 1.7) / 0.536 + r) * zoom;
    if (sh()) { h = 2 + Math.max(0, h * scale - 0.5); td = (Math.max(h * 1.7, 2.2 + r * scale * 2) / 0.536 + 0.5) * zoom; } else { h *= scale; td = (Math.max(h * 1.9, r * scale * 1.7) / 0.536 + r * scale) * zoom; }
    if (fr - fl < width * 0.6) td *= 1.12; far = Math.max(3, 1.2 * (h + r * scale)); cam.frame(0.5, (sh() ? -60 : ground()) + h * (sh() ? 0.5 : 0.42), Math.min(td, 60), orbit, pitch, (width / 2.0 - mid) / (width / 2.0) * 0.268 * width / height);
  }
  @Override public boolean mouseDragged(double x, double y, int b, double dx, double dy) { if (super.mouseDragged(x, y, b, dx, dy)) return true; if (in(x, y)) { if (panel == 1) { tx += dx; ty += dy; } return true; } if (!hidden && bb != null && (x < 4 + lw || y < BAR || y > height - BAR)) return true; seen("turn", 0); angle = -1;
    if (b != 0 || hasShiftDown()) { double k = 0.536 * cam.d / height; cam.pan(-dx * k, dy * k, orbit, pitch, far); return true; }
    orbit -= dx * 0.6; pitch = Math.max(-89, Math.min(89, pitch + dy * 0.4)); return true; }
  @Override public boolean mouseReleased(double x, double y, int b) { boolean r = super.mouseReleased(x, y, b); if (bb != null && !hidden && !(getFocused() instanceof EditBox) && (looked() != resetShown || angle < 0 && angleShown >= 0)) rebuildWidgets(); return r; }
  double far = 8; int angleShown = -1; // how far the view may be moved away from the model
  @Override public boolean mouseScrolled(double x, double y, double h, double v) { if (in(x, y)) { if (panel == 1) { double o = tz; tz = Math.max(1, Math.min(24, tz * (v > 0 ? 1.25 : 0.8))); if (tz == 1) tx = ty = 0; else { double cx = x - (px + 4 + (pw - 8) / 2.0), cy = y - (py + 26 + (ph - 52) / 2.0); tx = cx - (cx - tx) * tz / o; ty = cy - (cy - ty) * tz / o; } } else tops[panel] -= (int) Math.signum(v) * 3; return true; } if (!hidden && bb != null && x < 4 + lw) { listTop -= (int) Math.signum(v) * 2; return true; } zoom = Math.max(0.06, Math.min(3, zoom * (v > 0 ? 0.9 : 1 / 0.9))); if (Math.abs(zoom - 1) < 0.01) zoom = 1; if (bb != null && !hidden && looked() != resetShown && !(getFocused() instanceof EditBox)) rebuildWidgets(); return true; }
  @Override public void renderBackground(GuiGraphics g, int x, int y, float d) {}
  @Override public void render(GuiGraphics g, int x, int y, float d) {
    if (sh() && walkMode == 1) { float q = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false), p = man.walkAnimation.position(q), w = man.walkAnimation.speed(q); if (legs != 0) { back = Math.max(back, legs - p); swing = Math.max(swing, Math.abs(w - wide0)); steps++; } legs = p; wide0 = w; }
    frames++; if (bb != null && st().getAnimationSeconds() != seen) { seen = st().getAnimationSeconds(); moved++; }
    if (bb != null && !sh()) { double off = e.getPosition(d).y - ground(); lo = Math.min(lo, off); hi = Math.max(hi, off); if (!e.isAlive()) died = true; if (e.hurtTime > 0) hurt = true; }
    camera(); if (hidden) { if (Util.getMillis() - hint.getOrDefault("hide", 0L) < 2500) tip(g, "Press H to bring the buttons back"); return; }
    if (bb == null) { box(g, mid - 130, height / 2 - 34, 260, 70); g.drawCenteredString(font, bad ? "That didn't work" : "Drop a .bbmodel file here", mid, height / 2 - 24, bad ? 0xFF7070 : 0xFFFFFF); if (!bad) g.drawCenteredString(font, "or", mid, height / 2 - 10, 0xA8AEB8); else notes(g, List.of(msg), 0xFF9090, height / 2 + 42); super.render(g, x, y, d); return; }
    g.fill(0, 0, width, BAR, BOX); g.fill(0, BAR - 1, width, BAR, LINE); g.fill(0, height - BAR, width, height, BOX); g.fill(0, height - BAR, width, height - BAR + 1, LINE); box(g, 4, ly, lw, lh);
    var a = anim >= 0 ? bb.anims.get(anim) : null; String t = bad ? "" : msg.replace(".bbmodel", ""), t2 = bad || a == null ? "" : "  " + a.name() + (bb.textures.size() > 1 ? "  \u00a77- " + bb.textures.get(tex) : ""); int room = width - 62 - 186 - 60; t2 = font.plainSubstrByWidth(t2, Math.max(0, room - font.width(t)));
    g.drawString(font, t, 70, 8, 0xFFFFFF, false); g.drawString(font, t2, 70 + font.width(t), 8, 0xA8AEB8, false); String f = Cam.fps(); g.drawString(font, f, width - 194 - font.width(f), 8, 0x7C828C, false);
    g.drawString(font, "Animations", 8, ly + 5, 0xA8AEB8, false); listTop = rows(g, 6, animY(), lw - 4, animH(), bb.anims.size(), listTop, anim, x, y, i -> bb.anims.get(i).name() + (bb.anims.get(i).sounds() > 0 ? " \u266a" : "") + (bb.anims.get(i).particles() > 0 ? " *" : ""));
    drawPanel(g, x, y); if (strip != null) g.fill(strip[0], strip[1], strip[2], strip[3], 0xA0191C22); for (Lab l : labs) g.drawString(font, l.s, l.x, l.y, 0xFFFFFF, false);
    super.render(g, x, y, d);
    List<String> w = new ArrayList<>(); if (bad) w.add(msg); if (!note.isEmpty()) w.add(note); w.addAll(bb.warnings); String k = w.toString(); if (!k.equals(noteKey)) { noteKey = k; noteAt = Util.getMillis(); }
    if (!w.isEmpty()) { String c = w.size() == 1 ? "1 note" : w.size() + " notes"; int cw = font.width(c) + 8; boolean over = x >= fl && x < fl + cw && y >= ly && y < ly + 13; if (bad || over || Util.getMillis() - noteAt < 10000) notes(g, w, bad ? 0xFF9090 : 0xFFD060, ly); else { g.fill(fl, ly, fl + cw, ly + 13, BOX); g.drawString(font, c, fl + 4, ly + 3, 0xFFD060, false); } }
    else if (!hint.containsKey("turn")) { String h = "Drag to turn, right-drag to move, scroll to zoom, H hides the buttons"; tip(g, font.width(h) + 12 <= fr - fl ? h : "Right-drag to move"); }
  }
  /** Notes fold up into a small label after ten seconds. Point at it to read them again. */
  String noteKey = ""; long noteAt; final Map<String, Long> hint = new HashMap<>(); void seen(String s, long t) { hint.put(s, Util.getMillis()); }
  void tip(GuiGraphics g, String s) { int w = font.width(s) + 12; g.fill(mid - w / 2, ly, mid + w / 2, ly + 15, 0xB0191C22); g.drawCenteredString(font, s, mid, ly + 4, 0xE0E0E0); }
  void notes(GuiGraphics g, List<String> l, int col, int y) {
    int room = Math.min(400, fr - fl - 24); List<net.minecraft.util.FormattedCharSequence> r = new ArrayList<>(); for (String s : l) r.addAll(font.split(Component.literal(s), room)); int w = 0; for (var s : r) w = Math.max(w, font.width(s));
    g.fill(mid - w / 2 - 6, y, mid + w / 2 + 6, y + r.size() * 11 + 6, BOX); for (int i = 0; i < r.size(); i++) g.drawCenteredString(font, r.get(i), mid, y + 4 + i * 11, col);
  }
  @Override public boolean shouldCloseOnEsc() { return false; }
  @Override public boolean isPauseScreen() { return false; }

  /** A display-only copy the game's server doesn't know about, so water can't push it around and it can't drown or be hurt. */
  @SuppressWarnings("unchecked") static PokemonEntity copy(PokemonEntity real) {
    var level = Minecraft.getInstance().level; var c = new PokemonEntity(level, real.getPokemon(), (net.minecraft.world.entity.EntityType<? extends PokemonEntity>) real.getType());
    var data = real.getEntityData().getNonDefaultValues(); if (data != null) c.getEntityData().assignValues(data);
    c.setId(-778); c.setNoAi(true); c.setSilent(true); c.setNoGravity(true); c.setInvulnerable(true); c.noPhysics = true; c.moveTo(0.5, -60, 0.5, 0, 0); level.addEntity(c); return c;
  }
  static void start() throws Exception {
    Test.clear(); Test.cam(0.5, -59, 8); Test.cmd("fill -40 -61 -40 40 -61 40 minecraft:light_gray_concrete"); Test.cmd("fill -20 -60 -9 20 -45 -9 minecraft:air");
    PokemonEntity real = Test.spawn(0.5, 0.5, 0, "ditto"), e = Test.on(() -> copy(real)); Test.clear(); Mine[] m = {null};
    Test.on(() -> { Snd.start(); m[0] = new Mine(e); m[0].size(0, 0); m[0].seat(); Test.mc().setScreen(m[0]); }); Test.L.info("VIEWER READY");
    String auto = System.getProperty("apt.files");
    if (auto == null) { String f = System.getenv("APT_MODEL"); if (f != null && !f.isBlank()) Test.on(() -> m[0].open(Path.of(f.replace("\"", "")))); while (true) Thread.sleep(1000); }
    Test.L.info("file dialog library {}", TinyFileDialogs.tinyfd_version);
    if (Boolean.getBoolean("apt.panels")) { // files.txt: a model with an animated texture, one with numbered textures, a particle file, and a normal model
      List<Path> p = Files.readAllLines(Path.of(auto)).stream().filter(q -> !q.isBlank()).map(Path::of).toList(); var v = m[0];
      for (int i : new int[]{0, 1, 3}) { Test.on(() -> v.onFilesDrop(List.of(p.get(i)))); Test.waitT(30); Test.on(() -> v.panel(1)); String n = "p" + i; Test.L.info("TEXTURES {}", v.bb.all.stream().map(t -> t.name() + " frames=" + t.res().size() + " fps=" + t.fps() + " glow=" + t.glow()).toList());
        Test.waitT(25); Set<Integer> seen = new TreeSet<>(); for (int q = 0; q < 40; q++) { seen.add(Test.on(() -> { var b = Test.grab(); return b.getRGB(b.getWidth() * 29 / 100, b.getHeight() * 45 / 100) & 0xFFFFFF; })); Test.waitT(1); } Test.L.info("MODEL COLOURS {}", seen.size()); Test.save(Test.shot(), n + "_a"); Test.on(() -> v.turn(1)); Test.waitT(5); Test.save(Test.shot(), n + "_b"); Test.on(() -> v.panel(0)); }
      Test.on(() -> v.onFilesDrop(List.of(p.get(0)))); Test.waitT(20); for (int q = 0; q < 4; q++) { Test.waitT(15); Test.save(Test.shot(), "anim_particles" + q); } Test.L.info("WARNINGS {}", v.bb.warnings);
      Test.on(() -> { v.speed(1); }); Test.waitT(20); Test.L.info("SPEED {}", v.bb.all.get(0).fps());
      Test.on(() -> v.onFilesDrop(List.of(p.get(3)))); Test.waitT(20); Test.on(() -> v.onFilesDrop(List.of(p.get(2)))); Test.waitT(50); Test.save(Test.shot(), "own_particle"); Test.on(() -> v.spot(3)); Test.waitT(25); Test.save(Test.shot(), "own_particle_spot");
      Test.on(() -> { v.find[2] = "thunder"; v.rebuildWidgets(); }); String[] bi = {"statup_actor", "evo_sparkleburst", "thunder_actorsparks", "flamethrower_actor"}; for (String q : bi) { Test.L.info("HAS {} {}", q, Fx.all().containsKey(Fx.id(q))); Test.on(() -> { Fx.stop(); v.at = "root"; v.fx(Fx.id(q)); }); Test.waitT(9); Test.save(Test.shot(), "builtin_" + q); Test.waitT(30); } Test.on(() -> v.panel(1)); Test.waitT(30); Test.L.info("FPS with texture window {}", Test.mc().getFps());
      Test.on(() -> { v.panel(1); v.find[2] = "flame"; v.panel(2); v.mouseClicked(20, v.animY() + 2 * ROW + 5, 0); v.mouseClicked(v.px + 30, v.listY() + ROW + 5, 0); }); Test.waitT(4); Test.L.info("CLICKS animation={} (want 2) particle ok={}", v.anim, v.list().get(1).equals(v.fx));
      Test.on(() -> { for (var w : List.copyOf(v.children())) if (w instanceof Btn b && b.getMessage().getString().equals("On water")) { v.mouseClicked(b.getX() + 5, b.getY() + 5, 0); break; } }); Test.waitT(40); Test.L.info("CLICK view={} (want 3)", v.place); Test.on(() -> { v.mouseReleased(v.mid, 200, 0); v.mouseClicked(v.mid, 200, 0); v.mouseDragged(v.mid, 200, 0, 30, 0); v.mouseReleased(v.mid, 200, 0); v.mouseScrolled(20, v.animY() + 5, 0, -1); v.put(0); }); Test.L.info("DRAG orbit={} (want -43)", v.orbit);
      int ok = 0; List<String> fail = new ArrayList<>(); var ids = List.copyOf(Fx.all().keySet()); for (int i = 0; i < ids.size(); i += 12) { int k = i; Test.on(() -> { v.note = ""; v.fx(ids.get(k)); }); Test.waitT(1); if (v.note.isEmpty()) ok++; else fail.add(ids.get(i).toString()); } Test.L.info("BUILTIN played {} failed {}", ok, fail);
      Test.on(() -> { Fx.stop(); v.fx = null; v.panel(0); v.night = true; }); Test.cmd("time set 18000"); Test.waitT(60); Test.save(Test.shot(), "night"); Test.on(() -> v.put(1)); Test.waitT(30); Test.save(Test.shot(), "night_shoulder"); Test.L.info("FPS {}", Test.mc().getFps()); return; }
    if (Boolean.getBoolean("apt.camera")) { // moves the camera like a person would
      for (String f : Files.readAllLines(Path.of(auto))) if (!f.isBlank()) { Test.on(() -> m[0].onFilesDrop(List.of(Path.of(f)))); break; } Mine v = m[0]; Test.waitT(40); Test.save(Test.shot(), "cam_start");
      for (int i = 0; i < ANGLES.length; i++) { int k = i; Test.on(() -> v.angle(k)); Test.waitT(12); Test.save(Test.shot(), "cam_" + ANGLES[i][0]); }
      Test.on(v::resetView); Test.waitT(12); double x0 = v.cam.px; Test.on(() -> { v.mouseClicked(v.mid, 200, 1); for (int i = 0; i < 10; i++) v.mouseDragged(v.mid, 200, 1, 8, 4); v.mouseReleased(v.mid, 200, 1); }); Test.waitT(12); Test.save(Test.shot(), "cam_moved"); Test.L.info("MOVE {} -> {} {} {} turn={} tilt={} resetButton={} (want moved, -25, 6, true)", x0, v.cam.px, v.cam.py, v.cam.pz, v.orbit, v.pitch, v.resetShown);
      Test.on(() -> { for (int i = 0; i < 14; i++) v.mouseScrolled(v.mid, 200, 0, 1); }); Test.waitT(20); Test.save(Test.shot(), "cam_close");
      Test.on(() -> v.keyPressed(82, 0, 0)); Test.waitT(20); Test.L.info("RESET looked={} (want false)", v.looked()); Test.save(Test.shot(), "cam_reset");
      Test.on(() -> v.put(1)); Test.waitT(20); Test.on(() -> v.angle(2)); Test.waitT(20); Test.save(Test.shot(), "cam_shoulder_back"); Test.on(() -> { v.angle(1); v.walkMode = 1; }); Test.waitT(20); Test.on(() -> { v.legs = v.back = v.swing = 0; v.steps = 0; }); Test.waitT(80); Test.L.info("WALK frames={} biggest jump back={} biggest jump in swing={} speed={} (want 0, 0)", v.steps, v.back, v.swing, v.man.walkAnimation.speed()); Test.save(Test.shot(), "cam_walk"); Test.on(() -> v.walkMode = 0); Test.on(() -> v.put(3)); Test.waitT(50); Test.on(() -> v.angle(5)); Test.waitT(20); Test.save(Test.shot(), "cam_water_below"); return; }
    if (Boolean.getBoolean("apt.sounds")) { // files.txt: a model with sound keys (one built in, one from a file), a sound file, a normal model
      List<Path> p = Files.readAllLines(Path.of(auto)).stream().filter(q -> !q.isBlank()).map(Path::of).toList(); var v = m[0]; Test.save(Test.shot(), "ui_empty"); Test.on(() -> v.onFilesDrop(List.of(Path.of("nothing.bbmodel")))); Test.waitT(5); Test.save(Test.shot(), "ui_bad");
      for (int i : new int[]{0, 2}) { Test.on(() -> v.onFilesDrop(List.of(p.get(i)))); Test.waitT(20); Test.save(Test.shot(), "ui_" + i); for (int q = 0; q < v.bb.anims.size(); q++) { var an = v.bb.anims.get(q); if (an.sounds() == 0) continue; int k = q; int was = Snd.played; Test.on(() -> v.play(k)); int most = 0; for (int z = 0; z < 50; z++) { Test.waitT(1); most = Math.max(most, Test.on(Snd::active)); } Test.L.info("TIMES {}", Snd.times); Snd.times.clear(); Test.L.info("SOUND KEYS {} keys={} started={} heard at once={}", an.name(), an.sounds(), Snd.played - was, most); } Test.L.info("NOTES {}", v.bb.warnings); }
      Test.on(() -> v.onFilesDrop(List.of(p.get(1)))); Test.waitT(6); Test.L.info("OWN SOUND {} active={}", Snd.mine, Test.on(Snd::active)); Test.save(Test.shot(), "ui_sound"); int was = Snd.played; Test.on(() -> { v.with = true; v.play(1); }); Test.waitT(70); Test.L.info("WITH ANIMATION started={}", Snd.played - was);
      Test.on(() -> { v.find[3] = "arcanine"; v.rebuildWidgets(); }); Test.waitT(3); Test.on(() -> v.snd(Fx.id("pokemon.arcanine.cry"))); Test.waitT(5); Test.L.info("BUILT IN active={} found={}", Test.on(Snd::active), v.list().size()); Test.save(Test.shot(), "ui_sound2"); Test.on(() -> Snd.set(Snd.volume, false)); Test.waitT(3); Test.L.info("OFF active={}", Test.on(Snd::active)); Test.on(() -> Snd.set(Snd.volume, true));
      Test.on(() -> v.panel(2)); Test.waitT(25); Test.save(Test.shot(), "ui_particles"); Test.on(() -> v.panel(1)); Test.waitT(25); Test.save(Test.shot(), "ui_texture"); Test.on(() -> { v.panel(1); v.put(1); }); Test.waitT(30); Test.save(Test.shot(), "ui_shoulder"); Test.on(() -> v.put(3)); Test.waitT(70); Test.save(Test.shot(), "ui_water"); Test.on(() -> v.keyPressed(72, 0, 0)); Test.waitT(25); Test.save(Test.shot(), "ui_hidden"); Test.on(() -> v.keyPressed(72, 0, 0));
      Test.on(() -> Test.mc().getWindow().setWindowed(1000, 600)); Test.waitT(30); Test.on(() -> v.put(1)); Test.on(() -> v.panel(3)); Test.waitT(20); Test.save(Test.shot(), "ui_small"); Test.L.info("FPS {}", Test.mc().getFps()); return; }
    if (Boolean.getBoolean("apt.soak")) { // stays in the water for a long time: does it live, and does it hold still?
      Path p = Path.of(Files.readAllLines(Path.of(auto)).get(0)); Test.on(() -> m[0].open(p));
      for (int q : new int[]{3, 4}) { Test.on(() -> m[0].put(q)); Test.waitT(40); Test.on(() -> { m[0].lo = m[0].hi = 0; m[0].died = m[0].hurt = false; }); Test.save(Test.shot(), "soak" + q + "_start"); Test.waitT(q == 3 ? 300 : 900); Test.save(Test.shot(), "soak" + q + "_end");
        Test.L.info("SOAK {} moved by itself {} to {} blocks, died={} hurt={} air={} onServer={}", q == 3 ? "surface" : "underwater", m[0].lo, m[0].hi, m[0].died, m[0].hurt, m[0].e.getAirSupply(), Test.mc().level.getEntity(m[0].e.getId()) != null); }
      return; }
    for (String f : Files.readAllLines(Path.of(auto))) { if (f.isBlank()) continue; Path p = Path.of(f); Test.on(() -> m[0].onFilesDrop(List.of(p))); Test.waitT(24); String nm = p.getFileName().toString().replace(".bbmodel", "");
      Test.save(Test.shot(), "m_" + nm + "_0"); BB b = m[0].bb; if (b == null) continue;
      for (int i = 0; i < b.anims.size(); i++) { int k = i; Test.on(() -> m[0].play(k)); Test.waitT(5); if (Set.of("physical", "battle_idle", "ground_walk").contains(b.anims.get(i).name())) { Test.waitT(14); Test.save(Test.shot(), "m_" + nm + "_" + b.anims.get(i).name()); } }
      if (b.textures.size() > 1) { Test.on(() -> { m[0].texture(1); m[0].play(0); }); Test.waitT(8); Test.save(Test.shot(), "m_" + nm + "_tex2"); }
      if (nm.startsWith("victini") || nm.startsWith("purple") || nm.startsWith("shoulder")) for (int q = 1; q < 3; q++) { int k = q; Test.on(() -> { m[0].orbit = 0; m[0].walkMode = k == 2 && nm.startsWith("victini") ? 2 : 0; m[0].put(k); }); Test.waitT(30); Test.save(Test.shot(), "m_" + nm + "_sh" + q); }
      if (b.anims.stream().anyMatch(a -> a.name().contains("water")) || nm.startsWith("victini") || nm.startsWith("golden")) for (int q = 3; q < 5; q++) { int k = q; Test.on(() -> { m[0].orbit = -25; m[0].put(k); }); Test.waitT(70); Test.L.info("FPS {}, animation moved on {} of {} frames", Test.mc().getFps(), m[0].moved, m[0].frames); Test.save(Test.shot(), "m_" + nm + "_water" + q); if (q == 4) { Test.on(() -> m[0].zoom = 0.3); Test.waitT(24); Test.save(Test.shot(), "m_" + nm + "_water4_near"); Test.on(() -> { m[0].zoom = 1; m[0].put(0); }); Test.waitT(20); Test.save(Test.shot(), "m_" + nm + "_dry"); } }
      Test.L.info("AFTER {} warnings={}", nm, b.warnings); }
  }
}

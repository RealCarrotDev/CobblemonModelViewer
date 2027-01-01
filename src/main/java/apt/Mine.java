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
  double orbit = -25, pitch = 6, zoom = 1;
  Mine(PokemonEntity e) { super(Component.literal("Model viewer")); this.e = e; e.noCulling = true; }

  static Button btn(String s, Runnable r, int x, int y, int w) { return Button.builder(Component.literal(s), b -> r.run()).bounds(x, y, w, 20).build(); }
  record B(Button b, String s, int k) {} final List<B> bs = new ArrayList<>(); int rows;
  @Override protected void init() {
    bs.clear(); int w = 112, per = Math.max(1, (width - 10) / w); List<Object[]> l = new ArrayList<>();
    l.add(new Object[]{"Open model...", (Runnable) this::choose, -9});
    if (bb != null) {
      l.add(new Object[]{"Show texture", (Runnable) () -> panel(1), -201}); l.add(new Object[]{"Particles...", (Runnable) () -> panel(2), -202});
      if (bb.glows) l.add(new Object[]{glow ? "Glow: on" : "Glow: off", (Runnable) () -> { glow = !glow; texture(tex); rebuildWidgets(); }, -9});
      l.add(new Object[]{night ? "Night" : "Day", (Runnable) () -> { night = !night; var sv = Minecraft.getInstance().getSingleplayerServer(); String c = "time set " + (night ? 18000 : 5000); sv.execute(() -> sv.getCommands().performPrefixedCommand(sv.createCommandSourceStack().withSuppressedOutput(), c)); rebuildWidgets(); }, -9});
      if (bb.textures.size() > 1) l.add(new Object[]{"Texture " + (tex + 1) + "/" + bb.textures.size(), (Runnable) () -> { texture((tex + 1) % bb.textures.size()); rebuildWidgets(); }, -9});
      if (bb.anims.size() > 1) l.add(new Object[]{"Auto", (Runnable) () -> { auto = true; play(Math.max(0, anim)); }, -2});
      String[] pn = {"On the ground", "Left shoulder", "Right shoulder", "Water surface", "Underwater"}; for (int i = 0; i < 5; i++) { int k = i; l.add(l.size() - (bb.anims.size() > 1 ? 1 : 0), new Object[]{pn[i], (Runnable) () -> put(k), -100 - k}); }
      if (sh()) { String[] wn = {"Player: still", "Player: walking", "Player: sneaking"}; l.add(l.size() - (bb.anims.size() > 1 ? 1 : 0), new Object[]{wn[walkMode], (Runnable) () -> { walkMode = (walkMode + 1) % 3; rebuildWidgets(); }, -9}); }
      for (int i = 0; i < bb.anims.size(); i++) { int k = i; l.add(new Object[]{bb.anims.get(i).name(), (Runnable) () -> { auto = false; play(k); }, k}); }
    }
    if (bb != null) { int y = height / 2 - 40; Object[][] q = {{"Size -", -0.05, 0.0}, {"Size +", 0.05, 0.0}, {"Width -", 0.0, -0.05}, {"Width +", 0.0, 0.05}};
      for (int i = 0; i < (sh() ? 4 : 2); i++) { double ds = (Double) q[i][1], dw = (Double) q[i][2]; addRenderableWidget(btn((String) q[i][0], () -> size(ds, dw), 6 + i % 2 * 46, y + 12 + i / 2 * 36, 44)); } }
    if (bb != null && place == 3) { int y = height / 2 - 4; addRenderableWidget(btn("Higher", () -> { depth = Math.max(-2, Math.round(depth * 10 - 1) / 10.0); }, 6, y + 12, 44)); addRenderableWidget(btn("Lower", () -> { depth = Math.min(12, Math.round(depth * 10 + 1) / 10.0); }, 52, y + 12, 44)); }
    rows = (l.size() + per - 1) / per; int y0 = height - 6 - rows * 23; panelButtons(y0);
    for (int i = 0; i < l.size(); i++) { Object[] o = l.get(i); int inRow = Math.min(per, l.size() - i / per * per), x = (width - inRow * w) / 2 + i % per * w;
      bs.add(new B(addRenderableWidget(btn((String) o[0], (Runnable) o[1], x + 1, y0 + i / per * 23, w - 2)), (String) o[0], (Integer) o[2])); }
  }
  /** The window on the right: 0 = closed, 1 = texture, 2 = particles. */
  int panel, px, py, pw, ph, shown; boolean glow = true, night; double tz = 1, tx, ty;
  void panel(int p) { panel = panel == p ? 0 : p; if (panel == 1) show(tex); rebuildWidgets(); }
  void show(int i) { shown = i; tz = 1; tx = ty = 0; }
  void panelButtons(int y0) {
    if (bb == null) panel = 0; if (panel == 0) return; pw = Math.min(330, (int) (width * 0.42)); px = width - pw - 6; py = 48; ph = y0 - 8 - py; int b = py + ph - 22;
    if (panel == 1) {
      shown = Math.min(shown, bb.all.size() - 1); var t = bb.all.get(shown); int x = px + 4;
      if (bb.all.size() > 1) { addRenderableWidget(btn("<", () -> turn(-1), x, b, 20)); addRenderableWidget(btn(">", () -> turn(1), x + 22, b, 20)); x += 48; }
      if (t.moves()) { addRenderableWidget(btn("Slower", () -> speed(-1), x, b, 50)); addRenderableWidget(btn("Faster", () -> speed(1), x + 52, b, 50)); x += 108; }
      if (bb.numbered) addRenderableWidget(btn(BB.join ? "Frames: joined" : "Frames: apart", () -> { BB.join = !BB.join; tex = 0; show(0); reopen(); }, x, b, 96));
    } else {
      search = new EditBox(font, px + 4, py + 4, pw - 110, 18, Component.literal("Search")); search.setHint(Component.literal("Search, like spark")); search.setMaxLength(60); search.setValue(find); search.setResponder(s -> { find = s; top = 0; }); addRenderableWidget(search);
      addRenderableWidget(btn("Open file...", this::chooseFx, px + pw - 102, py + 3, 98));
      addRenderableWidget(btn("<", () -> spot(-1), px + 4, b, 20)); addRenderableWidget(btn(">", () -> spot(1), px + 26, b, 20));
      addRenderableWidget(btn(repeat ? "Repeat: on" : "Repeat: off", () -> { repeat = !repeat; rebuildWidgets(); }, px + pw - 134, b, 76)); addRenderableWidget(btn("Stop", () -> { fx = null; Fx.stop(); }, px + pw - 54, b, 50));
    }
  }
  void turn(int d) { show(Math.floorMod(shown + d, bb.all.size())); var t = bb.all.get(shown); if (!t.glow()) texture((int) bb.all.subList(0, shown).stream().filter(q -> !q.glow()).count()); rebuildWidgets(); }
  void speed(int d) { double f = Math.round(bb.all.get(shown).fps()); BB.speed = Math.max(1, Math.min(60, f + d)); reopen(); }
  void reopen() { open(file); }
  // particles
  EditBox search; String find = "", at = "root"; int top, quiet; boolean repeat = true, waiting; ResourceLocation fx;
  List<ResourceLocation> found() { String[] w = find.toLowerCase().trim().split("\\s+"); List<ResourceLocation> l = new ArrayList<>(Fx.mine.keySet()); Fx.all().keySet().stream().filter(r -> !Fx.mine.containsKey(r)).sorted(Comparator.comparing(ResourceLocation::getPath)).forEach(l::add); l.removeIf(r -> { for (String q : w) if (!r.toString().contains(q)) return true; return false; }); return l; }
  int lines() { return Math.max(1, (ph - 78) / 12); }
  void spot(int d) { List<String> l = spots(); at = l.get(Math.floorMod(Math.max(0, l.indexOf(at)) + d, l.size())); if (fx != null) fx(fx); }
  List<String> spots() { List<String> l = new ArrayList<>(st().getLocatorStates().keySet()); l.remove("root"); Collections.sort(l); l.add(0, "root"); return l; }
  void fx(ResourceLocation r) { Fx.stop(); fx = r; quiet = 0; waiting = Fx.busy; if (!sh() && !Fx.busy) { try { Fx.play(e, st(), r, at); } catch (Throwable x) { Test.L.warn("particle " + r, x); bad(r + " could not be played"); } } }
  void bad(String s) { note = s; }
  void chooseFx() { pick("Pick a particle file", "*.json", "Particle files (*.particle.json)", fxDir, p -> { fxDir = p.getParent() + "\\"; openFx(p); }); } String fxDir = "";
  void openFx(Path p) { List<String> w = new ArrayList<>(); try { ResourceLocation r = Fx.load(p, w); panel = 2; find = ""; top = 0; note = w.isEmpty() ? "" : w.get(0); fx(r); Test.L.info("PARTICLE {} {}", r, w); } catch (Exception x) { bad(x.getMessage()); } rebuildWidgets(); }
  void fxTick() {
    for (var en : List.copyOf(Fx.mine.entrySet())) if (n % 20 == 0) { long t = time(en.getValue()); Long o = Fx.stamps.get(en.getValue()); if (t != 0 && o != null && t != o) { boolean on = en.getKey().equals(fx); List<String> w = new ArrayList<>(); try { Fx.load(en.getValue(), w); note = w.isEmpty() ? "" : w.get(0); if (on) fx(fx); } catch (Exception x) { Fx.stamps.put(en.getValue(), t); bad(x.getMessage()); } } }
    if (fx == null || Fx.busy || sh() || Fx.playing()) { quiet = 0; return; } if (++quiet >= 25 && (repeat || waiting)) fx(fx);
  }
  @Override public boolean mouseClicked(double x, double y, int b) {
    if (super.mouseClicked(x, y, b)) return true; setFocused(null);
    if (panel == 2 && in(x, y)) { int i = (int) ((y - py - 28) / 12); var l = found(); if (y >= py + 28 && i < lines() && top + i < l.size()) fx(l.get(top + i)); return true; } return false;
  }
  boolean in(double x, double y) { return panel > 0 && x >= px && x < px + pw && y >= py && y < py + ph; }
  void drawPanel(GuiGraphics g, int mx, int my) {
    if (panel == 0 || bb == null) return; g.fill(px, py, px + pw, py + ph, 0xC0101018); int b = py + ph - 22;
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
      var l = found(); top = Math.max(0, Math.min(top, l.size() - lines()));
      for (int i = 0; i < lines() && top + i < l.size(); i++) { var r = l.get(top + i); int y = py + 28 + i * 12; if (r.equals(fx)) g.fill(px + 2, y - 2, px + pw - 2, y + 10, 0xFF3A5A8A); else if (mx >= px && mx < px + pw && my >= y - 2 && my < y + 10) g.fill(px + 2, y - 2, px + pw - 2, y + 10, 0x40FFFFFF);
        g.drawString(font, font.plainSubstrByWidth((Fx.mine.containsKey(r) ? "\u00a7e" : "") + (r.getNamespace().equals("cobblemon") ? r.getPath() : r.toString()), pw - 10), px + 5, y, 0xFFFFFF); }
      g.drawString(font, l.size() + " particles, click one to play it", px + 4, b - 24, 0xC0C0C0);
      g.drawString(font, font.plainSubstrByWidth(sh() ? "The shoulder view doesn't show particles" : "Plays at: " + at, pw - 8), px + 4, b - 12, sh() ? 0xFFD060 : 0xFFFFFF);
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
  @Override public void onFilesDrop(List<Path> l) { for (Path p : l) if (p.toString().toLowerCase().endsWith(".bbmodel")) { open(p); return; } for (Path p : l) if (bb != null && p.toString().toLowerCase().endsWith(".json")) { openFx(p); return; } msg = bb == null ? "Please drop a .bbmodel file" : "Please drop a .bbmodel or .particle.json file"; bad = true; }
  static long time(Path p) { try { return Files.getLastModifiedTime(p).toMillis(); } catch (Exception x) { return 0; } }

  void open(Path p) {
    boolean same = p.equals(file) && bb != null; String keep = same && anim >= 0 ? bb.anims.get(anim).name() : null; BB old = bb;
    if (!same) { BB.speed = 0; BB.join = true; shown = 0; at = "root"; fx = null; Fx.stop(); } file = p; stamp = time(p);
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
      if (!same) { zoom = 1; auto = false; place = 0; depth = 0.4; note = ""; seat(); } anim = -1; if (!b.anims.isEmpty()) play(k); else st().setPose("rest");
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
    place = p; seat(); anim = -1; if (bb == null || bb.anims.isEmpty()) { rebuildWidgets(); return; }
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
    if (man == null) { man = new RemotePlayer(mc.level, new GameProfile(UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"), "Player")); man.setId(-777); mc.level.addEntity(man); man.noCulling = true; }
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
  void play(int i) { anim = i; since = wait ? -6 : -2; wait = false; n = 0; } boolean wait;
  /** Tries the animation on no bones and then the real ones, so a mistyped formula gives a message instead of a crash. */
  boolean safe(BB.Anim a) {
    var m = st().getCurrentModel();
    try { var b = BedrockAnimationRepository.INSTANCE.getAnimation("apt_model", "animation.apt_model." + a.id()); for (int i = 0; i <= 8; i++) b.run(m, st(), (float) (a.length() * i / 8.01), 0, 0, 0, 1f); return true; }
    catch (Throwable x) { Test.L.warn("bad animation " + a.name(), x); String w = "\"" + a.name() + "\" has a formula the game can't read"; if (!bb.warnings.contains(w)) bb.warnings.add(w); return false; }
  }
  @Override public void tick() {
    var pl = Minecraft.getInstance().player; if (pl == null) return;
    hold(e, !sh() && bb != null ? ground() : -120); if (man != null) hold(man, sh() && bb != null ? -60 : -120);
    if (man != null && sh()) { man.setPose(walkMode == 2 ? Pose.CROUCHING : Pose.STANDING); man.walkAnimation.setSpeed(walkMode == 1 ? 0.9f : 0f); }
    if (file != null && ++n % 20 == 0 && !Fx.busy) { long t = time(file); if (t != 0 && t != stamp) { stamp = t; open(file); } }
    if (bb != null && Fx.busy) return; if (bb != null) fxTick();
    if (bb != null && anim >= 0) { since++; var a = bb.anims.get(anim); int len = (int) Math.ceil(a.length() * 20);
      if (since == 0) { if (st().getCurrentModel() == null) { since = -2; return; } st().getQuirks().clear(); st().setPose("rest"); if (!safe(a)) since = -100000; else if (a.loop()) st().setPose(a.id()); }
      if (since >= 0 && !a.loop() && since % (len + 14) == 4) st().addFirstAnimation(new LinkedHashSet<>(List.of("q.bedrock_stateful('apt_model', '" + a.id() + "')")));
      if (auto && since > Math.max(80, (len + 14) * (a.loop() ? 1 : 2))) play((anim + 1) % bb.anims.size()); }
  }
  double lo, hi; boolean died, hurt; int frames, moved; float seen; // for the test: does the animation move on every frame?
  final Cam cam = new Cam();
  void camera() {
    double h = bb == null ? 1 : Math.max(0.5, (bb.maxY - Math.min(0, bb.minY)) / 16), r = bb == null ? 0.5 : bb.rad / 16, td = (Math.max(h * 1.9, r * 1.7) / 0.536 + r) * zoom;
    if (sh()) { h = 2 + Math.max(0, h * scale - 0.5); td = (Math.max(h * 1.7, 2.2 + r * scale * 2) / 0.536 + 0.5) * zoom; } else { h *= scale; td = (Math.max(h * 1.9, r * scale * 1.7) / 0.536 + r * scale) * zoom; }
    if (panel > 0) td *= 1.12; cam.frame(0.5, (sh() ? -60 : ground()) + h * (sh() ? 0.5 : 0.42), Math.min(td, 60), orbit, pitch, panel > 0 ? 0.2 : 0);
  }
  @Override public boolean mouseDragged(double x, double y, int b, double dx, double dy) { if (super.mouseDragged(x, y, b, dx, dy)) return true; if (in(x, y)) { if (panel == 1) { tx += dx; ty += dy; } return true; } orbit -= dx * 0.6; pitch = Math.max(1, Math.min(70, pitch + dy * 0.4)); return true; }
  @Override public boolean mouseScrolled(double x, double y, double h, double v) { if (in(x, y)) { if (panel == 1) { double o = tz; tz = Math.max(1, Math.min(24, tz * (v > 0 ? 1.25 : 0.8))); if (tz == 1) tx = ty = 0; else { double cx = x - (px + 4 + (pw - 8) / 2.0), cy = y - (py + 26 + (ph - 52) / 2.0); tx = cx - (cx - tx) * tz / o; ty = cy - (cy - ty) * tz / o; } } else top -= (int) Math.signum(v) * 3; return true; } zoom = Math.max(0.25, Math.min(2.5, zoom * (v > 0 ? 0.9 : 1.1))); return true; }
  @Override public void renderBackground(GuiGraphics g, int x, int y, float d) {}
  @Override public void render(GuiGraphics g, int x, int y, float d) {
    frames++; if (bb != null && st().getAnimationSeconds() != seen) { seen = st().getAnimationSeconds(); moved++; }
    if (bb != null && !sh()) { double off = e.getPosition(d).y - ground(); lo = Math.min(lo, off); hi = Math.max(hi, off); if (!e.isAlive()) died = true; if (e.hurtTime > 0) hurt = true; }
    int mid = panel > 0 ? px / 2 : width / 2; camera(); g.drawString(font, Cam.fps(), 8, 8, 0xC0C0C0);
    for (B b : bs) { String s = font.plainSubstrByWidth(b.s, 104); b.b.setMessage(Component.literal((b.k == anim && anim >= 0 || b.k == -2 && auto || b.k == -100 - place || b.k == -200 - panel && panel > 0 ? "\u00a7e" : "") + s)); }
    drawPanel(g, x, y); super.render(g, x, y, d);
    String t = bb == null && !bad ? "Drop a .bbmodel file here, or click Open model" : msg + (bb != null && anim >= 0 && !bad ? " - " + bb.anims.get(anim).name() + (bb.anims.get(anim).particles() > 0 ? " (with particles)" : "") : "");
    g.drawCenteredString(font, t, mid, 10, bad ? 0xFF7070 : 0xFFFFFF);
    g.drawCenteredString(font, bb == null ? "" : (panel > 0 ? "Drag to turn, wheel to zoom." : "Drag to turn, wheel to zoom. Save in Blockbench and it updates here.") + (bb.textures.size() > 1 ? "  Texture: " + bb.textures.get(tex) : ""), mid, 22, 0xC0C0C0);
    if (bb != null) { int yy = height / 2 - 40; g.drawString(font, "Size " + scale, 8, yy, 0xFFFFFF); if (place == 3) g.drawString(font, "In the water: " + depth + " blocks", 8, yy + 36, 0xFFFFFF); if (sh()) g.drawString(font, "Hitbox width " + wide, 8, yy + 36, 0xFFFFFF); if (!note.isEmpty()) g.drawCenteredString(font, note, mid, 36 + Math.min(4, bb.warnings.size()) * 11, 0xFFD060); }
    if (bb != null) for (int i = 0; i < Math.min(4, bb.warnings.size()); i++) g.drawCenteredString(font, bb.warnings.get(i), mid, 36 + i * 11, 0xFFD060);
  }
  @Override public boolean shouldCloseOnEsc() { return false; }
  @Override public boolean isPauseScreen() { return false; }

  /** A display-only copy the game's server doesn't know about, so water can't push it around and it can't drown or be hurt. */
  @SuppressWarnings("unchecked") static PokemonEntity copy(PokemonEntity real) {
    var level = Minecraft.getInstance().level; var c = new PokemonEntity(level, real.getPokemon(), (net.minecraft.world.entity.EntityType<? extends PokemonEntity>) real.getType());
    var data = real.getEntityData().getNonDefaultValues(); if (data != null) c.getEntityData().assignValues(data);
    c.setId(-778); c.setNoAi(true); c.setNoGravity(true); c.setInvulnerable(true); c.noPhysics = true; c.moveTo(0.5, -60, 0.5, 0, 0); level.addEntity(c); return c;
  }
  static void start() throws Exception {
    Test.clear(); Test.cam(0.5, -59, 8); Test.cmd("fill -40 -61 -40 40 -61 40 minecraft:light_gray_concrete"); Test.cmd("fill -20 -60 -9 20 -45 -9 minecraft:air");
    PokemonEntity real = Test.spawn(0.5, 0.5, 0, "ditto"), e = Test.on(() -> copy(real)); Test.clear(); Mine[] m = {null};
    Test.on(() -> { m[0] = new Mine(e); m[0].size(0, 0); m[0].seat(); Test.mc().setScreen(m[0]); }); Test.L.info("VIEWER READY");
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
      Test.on(() -> { v.find = "thunder"; v.rebuildWidgets(); }); String[] bi = {"statup_actor", "evo_sparkleburst", "thunder_actorsparks", "flamethrower_actor"}; for (String q : bi) { Test.L.info("HAS {} {}", q, Fx.all().containsKey(Fx.id(q))); Test.on(() -> { Fx.stop(); v.at = "root"; v.fx(Fx.id(q)); }); Test.waitT(9); Test.save(Test.shot(), "builtin_" + q); Test.waitT(30); } Test.on(() -> v.panel(1)); Test.waitT(30); Test.L.info("FPS with texture window {}", Test.mc().getFps());
      int ok = 0; List<String> fail = new ArrayList<>(); var ids = List.copyOf(Fx.all().keySet()); for (int i = 0; i < ids.size(); i += 12) { int k = i; Test.on(() -> { v.note = ""; v.fx(ids.get(k)); }); Test.waitT(1); if (v.note.isEmpty()) ok++; else fail.add(ids.get(i).toString()); } Test.L.info("BUILTIN played {} failed {}", ok, fail);
      Test.on(() -> { Fx.stop(); v.fx = null; v.panel(0); v.night = true; }); Test.cmd("time set 18000"); Test.waitT(60); Test.save(Test.shot(), "night"); Test.on(() -> v.put(1)); Test.waitT(30); Test.save(Test.shot(), "night_shoulder"); Test.L.info("FPS {}", Test.mc().getFps()); return; }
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

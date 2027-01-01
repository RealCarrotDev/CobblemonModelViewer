package apt;
import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Turns a Blockbench .bbmodel into Cobblemon files. Signs: Blockbench mirrors x compared with the game files. */
class BB {
  record Anim(String name, String id, boolean loop, double length, int particles, int sounds) {}
  /** A texture as the game gets it. An animated one is a list of pictures (res), played in this order. */
  record Tex(String name, List<String> res, double fps, int w, int h, boolean blend, boolean glow) {
    boolean moves() { return res.size() > 1; }
    JsonElement json() { if (!moves()) return new JsonPrimitive(res.get(0)); JsonObject o = new JsonObject(); JsonArray f = new JsonArray(); res.forEach(f::add); o.add("frames", f); o.addProperty("fps", fps); o.addProperty("loop", true); if (blend) o.addProperty("interpolation", true); return o; }
  }
  /** Every texture for the texture window; textures = the ones the model can wear; glows = has a glowing layer. */
  final List<Tex> all = new ArrayList<>(); boolean glows, numbered;
  /** Set in the viewer: other speed for animated textures (0 = from the file), and whether name_1, name_2, name_3 is one animation. */
  static double speed = 0; static boolean join = true;
  final List<Anim> anims = new ArrayList<>();
  final List<String> textures = new ArrayList<>(), warnings = new ArrayList<>();
  double minY = 1e9, maxY = -1e9, rad = 4; int cubes;
  static JsonArray arr(Number... v) { JsonArray a = new JsonArray(); for (Number n : v) a.add(n); return a; }
  static double[] vec(JsonObject o, String k) { double[] r = new double[3]; if (o.has(k) && o.get(k).isJsonArray()) { JsonArray a = o.getAsJsonArray(k); for (int i = 0; i < 3 && i < a.size(); i++) r[i] = a.get(i).getAsDouble(); } return r; }
  static double neg(double d) { return d == 0 ? 0 : -d; }
  static String str(JsonObject o, String k, String d) { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : d; }
  static boolean bool(JsonObject o, String k, boolean d) { return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsBoolean() : d; }

  final Map<String, JsonObject> groups = new HashMap<>(), elems = new HashMap<>();
  final Map<String, String> boneName = new HashMap<>(); final Set<String> used = new HashSet<>(List.of("apt_root")), tops = new LinkedHashSet<>();
  final JsonArray bones = new JsonArray(); int meshes, faceUv;

  static BB convert(Path file, Path pack, String stamp) throws Exception {
    BB b = new BB(); JsonObject j;
    try { j = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject(); }
    catch (Exception e) { throw new Exception("That file could not be read as a .bbmodel"); }
    if (!j.has("elements") || !j.has("outliner")) throw new Exception("That file has no model in it");
    b.run(j, pack, stamp); return b;
  }
  void bone(JsonObject o, String parent) {
    String id = str(o, "uuid", ""); JsonObject g = o.has("name") ? o : groups.getOrDefault(id, o);
    if (!bool(g, "export", true)) return;
    String n = str(g, "name", "bone"), name = n; for (int i = 2; !used.add(name); i++) name = n + "_" + i;
    boneName.put(id, name); if (parent.equals("apt_root")) tops.add(name);
    double[] p = vec(g, "origin"), r = vec(g, "rotation"); JsonObject b = new JsonObject();
    b.addProperty("name", name); b.addProperty("parent", parent); b.add("pivot", arr(neg(p[0]), p[1], p[2])); b.add("rotation", arr(neg(r[0]), neg(r[1]), r[2]));
    JsonArray cs = new JsonArray(); b.add("cubes", cs); bones.add(b);
    if (o.has("children")) for (JsonElement c : o.getAsJsonArray("children")) { if (c.isJsonObject()) bone(c.getAsJsonObject(), name); else cube(c.getAsString(), cs, b); }
  }
  boolean projBox;
  void cube(String id, JsonArray cs, JsonObject bone) {
    JsonObject e = elems.get(id); if (e == null) return; String t = str(e, "type", "cube");
    if (t.equals("locator") && bool(e, "export", true)) {
      double[] p = vec(e, e.has("position") ? "position" : "from"), r = vec(e, "rotation"); JsonObject l = new JsonObject(); l.add("offset", arr(neg(p[0]), p[1], p[2])); l.add("rotation", arr(neg(r[0]), neg(r[1]), r[2]));
      if (!bone.has("locators")) bone.add("locators", new JsonObject()); bone.getAsJsonObject("locators").add(str(e, "name", "locator"), l); return;
    }
    if (t.equals("mesh")) { meshes++; return; } if (!t.equals("cube") || !bool(e, "export", true) || !bool(e, "visibility", true)) return;
    if (!bool(e, "box_uv", projBox)) { faceUv++; return; }
    double[] f = vec(e, "from"), to = vec(e, "to"), o = vec(e, "origin"), r = vec(e, "rotation"); double inf = e.has("inflate") ? e.get("inflate").getAsDouble() : 0;
    JsonObject c = new JsonObject(); c.add("origin", arr(neg(to[0]), f[1], f[2])); c.add("size", arr(to[0] - f[0], to[1] - f[1], to[2] - f[2]));
    if (r[0] != 0 || r[1] != 0 || r[2] != 0) { c.add("pivot", arr(neg(o[0]), o[1], o[2])); c.add("rotation", arr(neg(r[0]), neg(r[1]), r[2])); }
    if (inf != 0) c.addProperty("inflate", inf);
    int u = 0, v = 0; if (e.has("uv_offset")) { JsonArray a = e.getAsJsonArray("uv_offset"); u = (int) Math.round(a.get(0).getAsDouble()); v = (int) Math.round(a.get(1).getAsDouble()); }
    c.add("uv", arr(u, v)); if (bool(e, "mirror_uv", false)) c.addProperty("mirror", true);
    cs.add(c); cubes++; minY = Math.min(minY, f[1]); maxY = Math.max(maxY, to[1]); for (int i = 0; i < 3; i += 2) rad = Math.max(rad, Math.max(Math.abs(f[i]), Math.abs(to[i])));
  }
  static JsonElement val(JsonObject p, String k, boolean neg, String def) {
    JsonElement e = p.get(k); String s = e == null || e.isJsonNull() ? def : e.getAsString().trim(); if (s.isEmpty()) s = def;
    try { double d = Double.parseDouble(s); return new JsonPrimitive(neg ? neg(d) : d); } catch (NumberFormatException x) { s = s.replace("\n", ""); return new JsonPrimitive(neg ? "-(" + s + ")" : s); }
  }
  static JsonArray point(JsonObject k, int i, String ch, boolean flip) {
    JsonArray ps = k.getAsJsonArray("data_points"); JsonObject p = ps.get(Math.min(i, ps.size() - 1)).getAsJsonObject(); boolean sc = ch.equals("scale"), un = sc && bool(k, "uniform", false); String d = sc ? "1" : "0";
    JsonArray a = new JsonArray(); a.add(val(p, "x", flip && !sc, d)); a.add(val(p, un ? "x" : "y", flip && ch.equals("rotation"), d)); a.add(val(p, un ? "x" : "z", false, d)); return a;
  }
  void run(JsonObject j, Path pack, String stamp) throws Exception {
    JsonObject meta = j.getAsJsonObject("meta"); String[] ver = str(meta, "format_version", "5.0").split("\\."); boolean flip = Integer.parseInt(ver[0]) >= 5;
    projBox = bool(meta, "box_uv", false);
    if (j.has("groups")) for (JsonElement g : j.getAsJsonArray("groups")) groups.put(str(g.getAsJsonObject(), "uuid", ""), g.getAsJsonObject());
    for (JsonElement e : j.getAsJsonArray("elements")) elems.put(str(e.getAsJsonObject(), "uuid", ""), e.getAsJsonObject());
    JsonObject root = new JsonObject(); JsonArray loose = new JsonArray(); root.addProperty("name", "apt_root"); root.add("pivot", arr(0, 0, 0)); root.add("cubes", loose); bones.add(root);
    for (JsonElement o : j.getAsJsonArray("outliner")) { if (o.isJsonObject()) bone(o.getAsJsonObject(), "apt_root"); else cube(o.getAsString(), loose, root); }
    if (cubes == 0) throw new Exception(meshes > 0 || faceUv > 0 ? "Cobblemon can't show this model: it's made of meshes or per-face textures, not box UV cubes" : "This model has no cubes in it");
    if (meshes > 0) warnings.add(meshes + " mesh pieces are missing: Cobblemon can't show meshes");
    if (faceUv > 0) warnings.add(faceUv + " cubes are missing: Cobblemon needs box UV");
    JsonObject res = j.getAsJsonObject("resolution"); int w = res.get("width").getAsInt(), h = res.get("height").getAsInt();
    JsonObject desc = new JsonObject(); desc.addProperty("identifier", "geometry.apt_model"); desc.addProperty("texture_width", w); desc.addProperty("texture_height", h); desc.addProperty("visible_bounds_width", 20); desc.addProperty("visible_bounds_height", 20); desc.add("visible_bounds_offset", arr(0, 0, 0));
    JsonObject geo = new JsonObject(); geo.add("description", desc); geo.add("bones", bones); JsonArray gs = new JsonArray(); gs.add(geo); JsonObject gf = new JsonObject(); gf.addProperty("format_version", "1.12.0"); gf.add("minecraft:geometry", gs);

    Path base = pack.resolve("assets/cobblemon"), tex = base.resolve("textures/pokemon/apt"); Files.createDirectories(tex);
    try (Stream<Path> old = Files.list(tex)) { for (Path p : old.toList()) Files.deleteIfExists(p); }
    JsonArray vars = new JsonArray(); textures(j, tex, stamp, w, h);
    List<Tex> wear = all.stream().filter(t -> !t.glow).toList();
    for (Tex t : wear) {
      JsonObject v = new JsonObject(); JsonArray as = new JsonArray(); if (!textures.isEmpty()) as.add("apt-tex-" + textures.size()); v.add("aspects", as);
      v.addProperty("poser", "cobblemon:apt_model"); v.addProperty("model", "cobblemon:apt_model.geo"); v.add("texture", t.json()); vars.add(v); textures.add(t.name);
    }
    if (glows) for (int i = 0; i < wear.size(); i++) {
      String n = wear.get(i).name; Tex g = all.stream().filter(t -> t.glow && plain(t.name).equals(key(n))).findFirst().orElse(null);
      JsonObject v = new JsonObject(), l = new JsonObject(); JsonArray as = new JsonArray(), ls = new JsonArray(); as.add("apt-glow"); if (i > 0) as.add("apt-tex-" + i); v.add("aspects", as);
      l.addProperty("name", "glow"); if (g == null) l.addProperty("enabled", false); else { l.add("texture", g.json()); l.addProperty("emissive", true); l.addProperty("translucent", true); } ls.add(l); v.add("layers", ls); vars.add(v);
    }
    JsonObject rs = new JsonObject(); rs.addProperty("species", "cobblemon:ditto"); rs.addProperty("order", 99); rs.add("variations", vars);

    JsonObject out = new JsonObject(), poses = new JsonObject(); Set<String> rootKeys = new LinkedHashSet<>();
    poses.add("rest", pose(null));
    if (j.has("animations")) for (JsonElement ae : j.getAsJsonArray("animations")) {
      JsonObject a = ae.getAsJsonObject(), ja = new JsonObject(), jb = new JsonObject(); String full = str(a, "name", "animation"), id = "a" + anims.size();
      boolean loop = str(a, "loop", "once").equals("loop"); double len = a.has("length") ? a.get("length").getAsDouble() : 0;
      int fx = 0, snd = 0; if (a.has("animators")) for (var en : a.getAsJsonObject("animators").entrySet()) {
        JsonObject an = en.getValue().getAsJsonObject(); if (en.getKey().equals("effects") || str(an, "type", "").equals("effect")) { fx += particles(an, ja, full); snd += sounds(an, ja); continue; } String bn = boneName.get(en.getKey()); if (bn == null || !an.has("keyframes")) continue;
        Map<String, TreeMap<Double, JsonObject>> ch = new LinkedHashMap<>();
        for (JsonElement k : an.getAsJsonArray("keyframes")) { JsonObject ko = k.getAsJsonObject(); String c = str(ko, "channel", ""); if (c.equals("rotation") || c.equals("position") || c.equals("scale")) { ch.computeIfAbsent(c, z -> new TreeMap<>()).put(ko.get("time").getAsDouble(), ko); len = Math.max(len, ko.get("time").getAsDouble()); } }
        if (ch.isEmpty()) continue; if (tops.contains(bn)) rootKeys.add(bn);
        JsonObject bo = new JsonObject();
        for (var ce : ch.entrySet()) {
          String c = ce.getKey(); if (ce.getValue().size() == 1) { bo.add(c, point(ce.getValue().firstEntry().getValue(), 0, c, flip)); continue; }
          JsonObject co = new JsonObject(); JsonObject prev = null;
          for (var ke : ce.getValue().entrySet()) {
            JsonObject k = ke.getValue(); String ip = str(k, "interpolation", "linear"); boolean two = k.getAsJsonArray("data_points").size() > 1, st = prev != null && str(prev, "interpolation", "").equals("step");
            if (ip.equals("bezier") && !warnings.contains(BEZ)) warnings.add(BEZ);
            JsonObject v = new JsonObject(); if (st) v.add("pre", point(prev, 9, c, flip)); else if (two) v.add("pre", point(k, 0, c, flip));
            v.add("post", point(k, 9, c, flip)); if (ip.equals("catmullrom") || ip.equals("bezier")) v.addProperty("lerp_mode", "catmullrom");
            co.add(String.valueOf(ke.getKey()), v.size() == 1 ? v.get("post") : v); prev = k;
          }
          bo.add(c, co);
        }
        jb.add(bn, bo);
      }
      if (len <= 0) len = 1; ja.addProperty("animation_length", len); if (loop) ja.addProperty("loop", true); ja.add("bones", jb);
      out.add("animation.apt_model." + id, ja); anims.add(new Anim(full.substring(full.lastIndexOf('.') + 1), id, loop, len, fx, snd)); if (loop) poses.add(id, pose(id));
    }
    if (!rootKeys.isEmpty()) warnings.add("In a real pack, movement on \"" + String.join("\", \"", rootKeys) + "\" only plays if it's renamed to root_part");
    JsonObject af = new JsonObject(); af.addProperty("format_version", "1.8.0"); af.add("animations", out);
    JsonObject ps = new JsonObject(); ps.addProperty("rootBone", "apt_root"); ps.add("animations", new JsonObject()); ps.add("poses", poses);
    write(base.resolve("bedrock/pokemon/models/apt/apt_model.geo.json"), gf); write(base.resolve("bedrock/pokemon/animations/apt/apt_model.animation.json"), af);
    write(base.resolve("bedrock/pokemon/posers/apt_model.json"), ps); write(base.resolve("bedrock/pokemon/resolvers/apt/0_apt_model.json"), rs);
  }
  static String key(String n) { return n.toLowerCase().replaceAll("[_\\-. ]+", "_").replaceAll("^_|_$", ""); }
  static final String GLOW = "emissive|emission|glowing|glow";
  /** Name without its glow word: "x_emissive_shiny" belongs to "x_shiny". */
  static String plain(String n) { return key(key(n).replaceAll(GLOW, "")); }
  static String png(java.awt.image.BufferedImage b, Path dir, String f) throws Exception { javax.imageio.ImageIO.write(b, "png", dir.resolve(f).toFile()); return "cobblemon:textures/pokemon/apt/" + f; }
  void textures(JsonObject j, Path dir, String stamp, int w, int h) throws Exception {
    JsonArray ts = j.has("textures") ? j.getAsJsonArray("textures") : new JsonArray(); int k = 0;
    for (JsonElement te : ts) {
      JsonObject t = te.getAsJsonObject(); String s = str(t, "source", ""), name = str(t, "name", "texture").replace(".png", ""); int c = s.indexOf("base64,"); if (c < 0) continue;
      var img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(Base64.getMimeDecoder().decode(s.substring(c + 7)))); if (img == null) { warnings.add("Texture \"" + name + "\" can't be read"); continue; }
      // same rule as Blockbench: taller than the model's texture size means the frames are stacked on top of each other
      double uw = t.has("uv_width") ? t.get("uv_width").getAsDouble() : w, uh = t.has("uv_height") ? t.get("uv_height").getAsDouble() : h; if (uw <= 0 || uh <= 0) { uw = w; uh = h; }
      int n = Math.max(1, (int) Math.ceil(uw / uh / ((double) img.getWidth() / img.getHeight()) - 0.05)), fh = img.getHeight() / n; if (fh < 1) { n = 1; fh = img.getHeight(); }
      List<String> one = new ArrayList<>(), play = new ArrayList<>(); for (int i = 0; i < n; i++) { var b = new java.awt.image.BufferedImage(img.getWidth(), fh, 2); b.setRGB(0, 0, img.getWidth(), fh, img.getRGB(0, i * fh, img.getWidth(), fh, null, 0, img.getWidth()), 0, img.getWidth()); one.add(png(b, dir, "t" + k + "_" + i + "_" + stamp + ".png")); } k++;
      String or = str(t, "frame_order_type", "loop");
      if (or.equals("custom")) for (String q : str(t, "frame_order", "").trim().split("\\s+")) try { int i = Integer.parseInt(q); if (i >= 0 && i < n) play.add(one.get(i)); } catch (NumberFormatException x) { /* skip */ }
      if (play.isEmpty()) { play.addAll(one); if (or.equals("backwards")) Collections.reverse(play); if (or.equals("back_and_forth")) for (int i = n - 2; i > 0; i--) play.add(one.get(i)); }
      double fps = t.has("fps") && !t.get("fps").isJsonNull() ? t.get("fps").getAsDouble() : 7;
      all.add(new Tex(name, play, speed > 0 ? speed : Math.max(0.1, fps), img.getWidth(), fh, bool(t, "frame_interpolate", false), false));
    }
    // name_1, name_2, name_3...: one picture per frame, the way Cobblemon packs keep them
    for (int i = 0; i < all.size(); i++) { Tex t = all.get(i); var m = java.util.regex.Pattern.compile("(.*?)[_\\-. ]?(\\d+)").matcher(t.name); if (!m.matches() || t.moves() || m.group(1).isEmpty()) continue;
      List<Tex> l = new ArrayList<>(List.of(t)); String cut = t.name.substring(0, m.start(2)); for (int q = Integer.parseInt(m.group(2).length() > 6 ? "0" : m.group(2)) + 1; ; q++) { String want = cut + q; var nx = all.stream().filter(z -> z.name.equals(want) && !z.moves() && z.w == t.w && z.h == t.h).findFirst(); if (nx.isEmpty()) break; l.add(nx.get()); }
      if (l.size() < 3) continue; numbered = true; if (!join) continue; all.removeAll(l); all.add(i, new Tex(m.group(1), l.stream().map(z -> z.res.get(0)).toList(), t.fps, t.w, t.h, t.blend, false)); }
    for (int i = 0; i < all.size(); i++) { Tex t = all.get(i); String p = plain(t.name); if (!p.equals(key(t.name)) && all.stream().anyMatch(z -> z != t && key(z.name).equals(p))) { all.set(i, new Tex(t.name, t.res, t.fps, t.w, t.h, t.blend, true)); glows = true; } }
    if (all.stream().allMatch(Tex::glow)) {
      warnings.add("No texture is saved inside this file"); var b = new java.awt.image.BufferedImage(w, h, 2); for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) b.setRGB(x, y, (x / 4 + y / 4) % 2 == 0 ? 0xffb0b0b0 : 0xff808080);
      all.add(new Tex("none", List.of(png(b, dir, "none_" + stamp + ".png")), 1, w, h, false, false));
    }
  }
  /** Sound keys on the "effects" row of an animation. */
  int sounds(JsonObject an, JsonObject ja) {
    if (!an.has("keyframes")) return 0; JsonObject out = new JsonObject(); int n = 0;
    for (JsonElement ke : an.getAsJsonArray("keyframes")) { JsonObject k = ke.getAsJsonObject(); if (!str(k, "channel", "").equals("sound") || !k.has("data_points")) continue;
      for (JsonElement pe : k.getAsJsonArray("data_points")) { JsonObject p = pe.getAsJsonObject(); String ef = str(p, "effect", "").trim(), file = str(p, "file", "").trim(); net.minecraft.resources.ResourceLocation id = ef.isEmpty() ? null : Fx.id(ef.toLowerCase());
        if (!Snd.has(id)) { id = null; try { if (!file.isEmpty() && Files.isRegularFile(Path.of(file))) id = Snd.load(Path.of(file)); else note("Sound \"" + ef + "\" wasn't found"); if (id != null) note("In a real pack, \"" + ef + "\" has to be listed in sounds.json"); } catch (Exception x) { note(String.valueOf(x.getMessage())); } }
        if (id == null) continue; JsonObject o = new JsonObject(); o.addProperty("effect", id.toString()); String time = String.valueOf(k.get("time").getAsDouble()); if (!out.has(time)) out.add(time, new JsonArray()); out.getAsJsonArray(time).add(o); n++; } }
    if (n > 0) ja.add("sound_effects", out); return n;
  }
  void note(String m) { if (!warnings.contains(m)) warnings.add(m); }
  /** Particle keys on the "effects" row of an animation. */
  int particles(JsonObject an, JsonObject ja, String anim) {
    if (!an.has("keyframes")) return 0; JsonObject out = new JsonObject(); int n = 0;
    for (JsonElement ke : an.getAsJsonArray("keyframes")) { JsonObject k = ke.getAsJsonObject(); if (!str(k, "channel", "").equals("particle") || !k.has("data_points")) continue;
      for (JsonElement pe : k.getAsJsonArray("data_points")) { JsonObject p = pe.getAsJsonObject(); String ef = str(p, "effect", "").trim(), file = str(p, "file", "").trim(); net.minecraft.resources.ResourceLocation id = ef.isEmpty() ? null : Fx.id(ef.toLowerCase());
        try { if (!file.isEmpty() && Files.isRegularFile(Path.of(file))) { var own = Fx.load(Path.of(file), warnings); if (!own.equals(id)) { if (!Fx.all().containsKey(id)) { String m = "In a real pack, write the effect as \"" + own + "\" (now \"" + ef + "\")"; if (!warnings.contains(m)) warnings.add(m); id = own; } } } } catch (Exception x) { if (!warnings.contains(x.getMessage())) warnings.add(x.getMessage()); }
        if (id == null || !Fx.all().containsKey(id)) { String m = "Particle \"" + ef + "\" wasn't found"; if (!warnings.contains(m)) warnings.add(m); continue; }
        JsonObject o = new JsonObject(); o.addProperty("effect", id.toString()); String lo = str(p, "locator", "").trim(), sc = str(p, "script", "").trim(); if (!lo.isEmpty()) o.addProperty("locator", lo); if (!sc.isEmpty()) o.addProperty("pre_effect_script", sc);
        String time = String.valueOf(k.get("time").getAsDouble()); if (!out.has(time)) out.add(time, new JsonArray()); out.getAsJsonArray(time).add(o); n++; } }
    if (n > 0) ja.add("particle_effects", out); return n;
  }
  static final String BEZ = "Bezier curves are shown as smooth curves: the game doesn't have bezier";
  static JsonObject pose(String id) { JsonObject p = new JsonObject(); JsonArray t = new JsonArray(); for (String s : new String[]{"STAND","WALK","NONE","PORTRAIT","PROFILE","FLOAT","SWIM","FLY","HOVER","SLEEP"}) t.add(s); p.add("poseTypes", t); JsonArray a = new JsonArray(); if (id != null) a.add("q.bedrock('apt_model', '" + id + "')"); p.add("animations", a); return p; }
  static void write(Path p, JsonObject o) throws Exception { Files.createDirectories(p.getParent()); Files.writeString(p, o.toString()); }
}

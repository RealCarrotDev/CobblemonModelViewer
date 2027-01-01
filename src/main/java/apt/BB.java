package apt;
import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Turns a Blockbench .bbmodel into Cobblemon files. Signs: Blockbench mirrors x compared with the game files. */
class BB {
  record Anim(String name, String id, boolean loop, double length) {}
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
    if (o.has("children")) for (JsonElement c : o.getAsJsonArray("children")) { if (c.isJsonObject()) bone(c.getAsJsonObject(), name); else cube(c.getAsString(), cs); }
  }
  boolean projBox;
  void cube(String id, JsonArray cs) {
    JsonObject e = elems.get(id); if (e == null) return; String t = str(e, "type", "cube");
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
    for (JsonElement o : j.getAsJsonArray("outliner")) { if (o.isJsonObject()) bone(o.getAsJsonObject(), "apt_root"); else cube(o.getAsString(), loose); }
    if (cubes == 0) throw new Exception(meshes > 0 || faceUv > 0 ? "Cobblemon can't show this model: it's made of meshes or per-face textures, not box UV cubes" : "This model has no cubes in it");
    if (meshes > 0) warnings.add(meshes + " mesh pieces are missing: Cobblemon can't show meshes");
    if (faceUv > 0) warnings.add(faceUv + " cubes are missing: Cobblemon needs box UV");
    JsonObject res = j.getAsJsonObject("resolution"); int w = res.get("width").getAsInt(), h = res.get("height").getAsInt();
    JsonObject desc = new JsonObject(); desc.addProperty("identifier", "geometry.apt_model"); desc.addProperty("texture_width", w); desc.addProperty("texture_height", h); desc.addProperty("visible_bounds_width", 20); desc.addProperty("visible_bounds_height", 20); desc.add("visible_bounds_offset", arr(0, 0, 0));
    JsonObject geo = new JsonObject(); geo.add("description", desc); geo.add("bones", bones); JsonArray gs = new JsonArray(); gs.add(geo); JsonObject gf = new JsonObject(); gf.addProperty("format_version", "1.12.0"); gf.add("minecraft:geometry", gs);

    Path base = pack.resolve("assets/cobblemon"), tex = base.resolve("textures/pokemon/apt"); Files.createDirectories(tex);
    try (Stream<Path> old = Files.list(tex)) { for (Path p : old.toList()) Files.deleteIfExists(p); }
    JsonArray vars = new JsonArray(); JsonArray ts = j.has("textures") ? j.getAsJsonArray("textures") : new JsonArray();
    for (int i = 0; i < Math.max(1, ts.size()); i++) {
      byte[] png = null; if (i < ts.size()) { String s = str(ts.get(i).getAsJsonObject(), "source", ""); int c = s.indexOf("base64,"); if (c > 0) png = Base64.getDecoder().decode(s.substring(c + 7)); }
      if (png == null) { if (i < ts.size() && (ts.size() > 1)) continue; warnings.add("No texture is saved inside this file"); java.awt.image.BufferedImage b = new java.awt.image.BufferedImage(w, h, 2); for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) b.setRGB(x, y, (x / 4 + y / 4) % 2 == 0 ? 0xffb0b0b0 : 0xff808080); var bo = new java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(b, "png", bo); png = bo.toByteArray(); }
      String f = "t" + textures.size() + "_" + stamp + ".png"; Files.write(tex.resolve(f), png);
      JsonObject v = new JsonObject(); JsonArray as = new JsonArray(); if (!textures.isEmpty()) as.add("apt-tex-" + textures.size()); v.add("aspects", as);
      v.addProperty("poser", "cobblemon:apt_model"); v.addProperty("model", "cobblemon:apt_model.geo"); v.addProperty("texture", "cobblemon:textures/pokemon/apt/" + f); vars.add(v);
      textures.add(i < ts.size() ? str(ts.get(i).getAsJsonObject(), "name", "texture").replace(".png", "") : "none");
    }
    JsonObject rs = new JsonObject(); rs.addProperty("species", "cobblemon:ditto"); rs.addProperty("order", 99); rs.add("variations", vars);

    JsonObject out = new JsonObject(), poses = new JsonObject(); Set<String> rootKeys = new LinkedHashSet<>();
    poses.add("rest", pose(null));
    if (j.has("animations")) for (JsonElement ae : j.getAsJsonArray("animations")) {
      JsonObject a = ae.getAsJsonObject(), ja = new JsonObject(), jb = new JsonObject(); String full = str(a, "name", "animation"), id = "a" + anims.size();
      boolean loop = str(a, "loop", "once").equals("loop"); double len = a.has("length") ? a.get("length").getAsDouble() : 0;
      if (a.has("animators")) for (var en : a.getAsJsonObject("animators").entrySet()) {
        JsonObject an = en.getValue().getAsJsonObject(); String bn = boneName.get(en.getKey()); if (bn == null || !an.has("keyframes")) continue;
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
      out.add("animation.apt_model." + id, ja); anims.add(new Anim(full.substring(full.lastIndexOf('.') + 1), id, loop, len)); if (loop) poses.add(id, pose(id));
    }
    if (!rootKeys.isEmpty()) warnings.add("In a real pack, movement on \"" + String.join("\", \"", rootKeys) + "\" only plays if it's renamed to root_part");
    JsonObject af = new JsonObject(); af.addProperty("format_version", "1.8.0"); af.add("animations", out);
    JsonObject ps = new JsonObject(); ps.addProperty("rootBone", "apt_root"); ps.add("animations", new JsonObject()); ps.add("poses", poses);
    write(base.resolve("bedrock/pokemon/models/apt/apt_model.geo.json"), gf); write(base.resolve("bedrock/pokemon/animations/apt/apt_model.animation.json"), af);
    write(base.resolve("bedrock/pokemon/posers/apt_model.json"), ps); write(base.resolve("bedrock/pokemon/resolvers/apt/0_apt_model.json"), rs);
  }
  static final String BEZ = "Bezier curves are shown as smooth curves: the game doesn't have bezier";
  static JsonObject pose(String id) { JsonObject p = new JsonObject(); JsonArray t = new JsonArray(); for (String s : new String[]{"STAND","WALK","NONE","PORTRAIT","PROFILE","FLOAT","SWIM","FLY","HOVER","SLEEP"}) t.add(s); p.add("poseTypes", t); JsonArray a = new JsonArray(); if (id != null) a.add("q.bedrock('apt_model', '" + id + "')"); p.add("animations", a); return p; }
  static void write(Path p, JsonObject o) throws Exception { Files.createDirectories(p.getParent()); Files.writeString(p, o.toString()); }
}

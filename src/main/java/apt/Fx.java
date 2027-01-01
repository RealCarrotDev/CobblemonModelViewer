package apt;
import com.cobblemon.mod.common.api.snowstorm.BedrockParticleOptions;
import com.cobblemon.mod.common.client.particle.*;
import com.cobblemon.mod.common.client.render.MatrixWrapper;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.particle.SnowstormParticleReader;
import com.bedrockk.molang.runtime.MoLangRuntime;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Stream;
import kotlin.Unit;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.phys.Vec3;

/** Particles: Cobblemon's own ones, and .particle.json files (Snowstorm) from the disk. */
class Fx {
  static final Path DIR = Mine.PACK.resolve("assets/cobblemon/textures/particle/apt_fx");
  static volatile boolean busy; static boolean again, cleaned; static int pics;
  /** Files opened by the user, so they can be watched for changes: effect id to file. */
  static final Map<ResourceLocation, Path> mine = new LinkedHashMap<>(); static final Map<Path, Long> stamps = new HashMap<>();

  @SuppressWarnings("unchecked") static Map<ResourceLocation, BedrockParticleOptions> all() {
    try { var f = BedrockParticleOptionsRepository.class.getDeclaredField("effects"); f.setAccessible(true); return (Map<ResourceLocation, BedrockParticleOptions>) f.get(null); } catch (Exception x) { throw new RuntimeException(x); }
  }
  static ResourceLocation id(String s) { return ResourceLocation.tryParse(s.contains(":") ? s : "cobblemon:" + s); }
  static String effectId(JsonObject j) { return j.getAsJsonObject("particle_effect").getAsJsonObject("description").get("identifier").getAsString(); }
  static JsonObject read(Path p) throws Exception { return JsonParser.parseString(Files.readString(p)).getAsJsonObject(); }

  /** Loads a particle file and everything it starts. Returns its id. */
  static ResourceLocation load(Path file, List<String> warnings) throws Exception { return load(file.toAbsolutePath().normalize(), warnings, new HashSet<>()); }
  private static ResourceLocation load(Path file, List<String> warnings, Set<Path> seen) throws Exception {
    seen.add(file); String fn = file.getFileName().toString(); JsonObject j, d; ResourceLocation id;
    try { j = read(file); d = j.getAsJsonObject("particle_effect").getAsJsonObject("description"); id = ResourceLocation.parse(effectId(j)); } catch (Exception x) { throw new Exception(fn + " is not a particle file"); }
    JsonObject rp = d.getAsJsonObject("basic_render_parameters"); String t = rp != null && rp.has("texture") ? rp.get("texture").getAsString().replace(".png", "") : "";
    if (rp == null || t.isEmpty()) throw new Exception(fn + " has no texture set");
    Path pic = picture(file, t); ResourceLocation sprite = id(t.replace("particles/", "").replace("textures/", ""));
    if (pic != null) {
      if (!cleaned && Files.isDirectory(DIR)) try (Stream<Path> old = Files.list(DIR)) { for (Path p : old.toList()) Files.deleteIfExists(p); } cleaned = true;
      Files.createDirectories(DIR); String n = "p" + pics++ + "_" + Long.toHexString(System.currentTimeMillis()); Files.copy(pic, DIR.resolve(n + ".png")); rp.addProperty("texture", "cobblemon:apt_fx/" + n); pictures();
    } else if (sprite == null || Minecraft.getInstance().getResourceManager().getResource(sprite.withPath(p -> "textures/particle/" + p + ".png")).isEmpty()) warnings.add("Picture not found for " + fn + ": put " + t.substring(t.lastIndexOf('/') + 1) + ".png next to it");
    BedrockParticleOptions o; try { o = SnowstormParticleReader.INSTANCE.loadEffect(j); } catch (Exception x) { Test.L.warn("particle " + file, x); throw new Exception("Cobblemon can't read " + fn + ": " + x.getMessage()); }
    all().put(id, o); mine.put(id, file); stamps.put(file, Mine.time(file));
    Set<ResourceLocation> more = new LinkedHashSet<>(); children(j, more); more.removeIf(r -> all().containsKey(r));
    if (!more.isEmpty()) try (Stream<Path> l = Files.list(file.getParent())) { for (Path p : l.filter(q -> q.toString().endsWith(".json") && !seen.contains(q)).limit(300).toList()) try { if (more.remove(ResourceLocation.parse(effectId(read(p))))) load(p, warnings, seen); } catch (Exception x) { /* some other json */ } }
    for (ResourceLocation r : more) warnings.add(fn + " also starts \"" + r + "\", which wasn't found");
    return id;
  }
  /** Effects that this one starts through its events. */
  private static void children(JsonElement e, Set<ResourceLocation> out) {
    if (e.isJsonArray()) for (JsonElement c : e.getAsJsonArray()) children(c, out);
    else if (e.isJsonObject()) for (var en : e.getAsJsonObject().entrySet()) { var v = en.getValue();
      if (en.getKey().equals("particle_effect") && v.isJsonObject() && v.getAsJsonObject().has("effect")) { var r = id(v.getAsJsonObject().get("effect").getAsString()); if (r != null) out.add(r); } children(v, out); }
  }
  /** The picture of a particle: next to the file, or where a resource pack keeps it. */
  private static Path picture(Path file, String t) {
    String p = t.substring(t.indexOf(':') + 1), name = p.substring(p.lastIndexOf('/') + 1), rest = p.replace("textures/", "").replace("particles/", "").replaceFirst("^particle/", ""), ns = t.contains(":") ? t.substring(0, t.indexOf(':')) : "cobblemon";
    Path near = file.resolveSibling(name + ".png"); if (Files.isRegularFile(near)) return near;
    Path up = file.getParent(); for (int i = 0; i < 8 && up != null; i++, up = up.getParent()) for (String s : new String[]{p, "textures/particle/" + rest, "textures/particles/" + rest, "assets/" + ns + "/textures/particle/" + rest, "textures/" + name, "textures/particle/" + name}) { Path q = up.resolve(s + ".png"); if (Files.isRegularFile(q)) return q; }
    return null;
  }
  /** Puts new pictures in the game's particle sheet (takes a moment, the viewer waits for it). */
  private static void pictures() {
    if (busy) { again = true; return; } busy = true; var mc = Minecraft.getInstance();
    mc.particleEngine.reload(new PreparableReloadListener.PreparationBarrier() { public <T> CompletableFuture<T> wait(T t) { return CompletableFuture.completedFuture(t); } }, mc.getResourceManager(), InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE, Util.backgroundExecutor(), mc)
      .whenCompleteAsync((v, x) -> { busy = false; if (x != null) Test.L.warn("particle pictures", x); if (again) { again = false; pictures(); } }, mc);
  }

  static final List<ParticleStorm> live = new ArrayList<>(); private static Object run = new Object();
  static void stop() { run = new Object(); live.clear(); }
  /** Starts an effect on the model the way a move does, aimed at a spot in front of it. */
  static void play(PokemonEntity e, PosableState st, ResourceLocation id, String locator) {
    var o = all().get(id); MatrixWrapper root = st.getLocatorStates().get("root"); if (o == null || root == null) return; MatrixWrapper at = st.getLocatorStates().getOrDefault(locator, root); Object me = run;
    var rt = new MoLangRuntime(); com.cobblemon.mod.common.client.ClientMoLangFunctions.INSTANCE.setupClient(com.cobblemon.mod.common.api.molang.MoLangFunctions.INSTANCE.setup(rt)); rt.getEnvironment().query.addFunction("entity", p -> st.getRuntime().getEnvironment().query);
    var s = new ParticleStorm(o, o.getEmitter().getSpace().initializeEmitterMatrix(root, at), at, Minecraft.getInstance().level, () -> Vec3.ZERO, () -> !e.isRemoved() && me == run, () -> true, () -> e.position().add(0, 0.5, 5), () -> Unit.INSTANCE, () -> null, rt, e);
    s.spawn(); live.add(s);
  }
  static boolean playing() { live.removeIf(s -> !s.isAlive() || s.getStopped()); return !live.isEmpty(); }
}

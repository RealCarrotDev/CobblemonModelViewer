package apt;
import apt.mixin.SoundsAccessor;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;

/** Sounds: the game's own ones, and .ogg files from the disk. */
public class Snd {
  static final Path SET = Path.of("viewer.txt").toAbsolutePath();
  static double volume = 0.5; static boolean on = true; static int files, played; static final List<Long> times = new ArrayList<>(); private static final Map<String, ResourceLocation> known = new HashMap<>();
  /** Files opened from the disk: sound id to the name shown. */
  static final Map<ResourceLocation, String> mine = new LinkedHashMap<>(); private static final List<SoundInstance> live = new ArrayList<>();
  static SoundsAccessor game() { return (SoundsAccessor) Minecraft.getInstance().getSoundManager(); }
  static boolean has(ResourceLocation id) { return id != null && game().apt$registry().containsKey(id); }

  static void start() {
    try { for (String l : Files.readAllLines(SET)) { if (l.startsWith("volume=")) volume = Math.max(0, Math.min(1, Double.parseDouble(l.substring(7)))); if (l.startsWith("sound=")) on = l.endsWith("on"); } } catch (Exception x) { /* first start */ }
    if (System.getProperty("apt.files") != null) { volume = 0.002; on = true; } // tests are as good as silent
    var o = Minecraft.getInstance().options; for (SoundSource s : SoundSource.values()) if (s != SoundSource.MASTER) o.getSoundSourceOptionInstance(s).set(s == SoundSource.RECORDS ? 1.0 : 0.0); set(volume, on);
  }
  static void set(double v, boolean yes) {
    volume = Math.max(0, Math.min(1, v)); on = yes; Minecraft.getInstance().options.getSoundSourceOptionInstance(SoundSource.MASTER).set(on ? volume : 0.0); if (!on) stop();
    if (System.getProperty("apt.files") == null) try { Files.writeString(SET, "volume=" + volume + "\nsound=" + (on ? "on" : "off") + "\n"); } catch (Exception x) { /* not important */ }
  }
  /** Makes an .ogg file playable and returns its id. */
  static ResourceLocation load(Path f) throws Exception {
    String key = f.toAbsolutePath().normalize() + "|" + Mine.time(f); if (known.containsKey(key)) return known.get(key);
    String n = f.getFileName().toString(); byte[] h; try (InputStream i = Files.newInputStream(f)) { h = i.readNBytes(64); } String t = new String(h, StandardCharsets.ISO_8859_1);
    if (!t.startsWith("OggS")) throw new Exception(n + " isn't an .ogg file, and the game only plays .ogg"); if (!t.contains("vorbis")) throw new Exception(n + " has to be Ogg Vorbis (this one is another kind, like Opus)");
    var id = ResourceLocation.fromNamespaceAndPath("apt", "s" + files++); var s = new Sound(id, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, false, false, 16); byte[] all = Files.readAllBytes(f);
    var any = Minecraft.getInstance().getResourceManager().listPacks().findFirst().orElseThrow(); game().apt$cache().put(s.getPath(), new Resource(any, () -> new java.io.ByteArrayInputStream(all)));
    var w = new WeighedSoundEvents(id, null); w.addSound(s); game().apt$registry().put(id, w); mine.put(id, n.replaceAll("(?i)\\.ogg$", "")); known.put(key, id); return id;
  }
  public static void play(ResourceLocation id) {
    if (!on || !has(id)) return; var s = new SimpleSoundInstance(id, SoundSource.RECORDS, 1f, 1f, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
    var m = Minecraft.getInstance().getSoundManager(); live.removeIf(q -> !m.isActive(q)); m.play(s); live.add(s); played++; if (System.getProperty("apt.files") != null) times.add(Test.ticks);
  }
  static int active() { var m = Minecraft.getInstance().getSoundManager(); return (int) live.stream().filter(m::isActive).count(); }
  static void stop() { var m = Minecraft.getInstance().getSoundManager(); live.forEach(m::stop); live.clear(); }
}

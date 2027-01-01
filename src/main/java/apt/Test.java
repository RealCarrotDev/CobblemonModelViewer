package apt;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.*;

/** Starts an empty test world, opens the viewer, and has small helpers for the automatic tests. */
public class Test implements ClientModInitializer {
  static final Logger L = LoggerFactory.getLogger("APT");
  static final Minecraft mc() { return Minecraft.getInstance(); }
  static volatile long ticks; static boolean started;
  static final File OUT = new File("shots");

  public void onInitializeClient() {
    ClientTickEvents.END_CLIENT_TICK.register(c -> {
      ticks++;
      if (!started && c.screen instanceof TitleScreen && c.getOverlay() == null) {
        started = true;
        Thread t = new Thread(() -> { try { run(); L.info("DONE"); } catch (Throwable e) { L.error("TEST FAILED", e); } mc().execute(mc()::stop); }, "apt");
        t.setDaemon(true); t.start();
      }
    });
  }
  static <X> X on(Supplier<X> s) { return mc().submit(s).join(); }
  static void on(Runnable r) { mc().submit(r).join(); }
  static void waitT(int n) throws Exception { long e = ticks + n; while (ticks < e) Thread.sleep(3); }
  static void srv(java.util.function.Consumer<MinecraftServer> f) { MinecraftServer s = mc().getSingleplayerServer(); s.submit(() -> f.accept(s)).join(); }
  static void cmd(String c) { srv(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), c)); }

  static void clear() throws Exception {
    srv(s -> { List<Entity> l = new ArrayList<>(); s.overworld().getAllEntities().forEach(e -> { if (!(e instanceof net.minecraft.world.entity.player.Player)) l.add(e); }); l.forEach(Entity::discard); });
    waitT(5);
  }
  static PokemonEntity spawn(double x, double z, float yaw, String props) throws Exception {
    Set<Integer> before = new HashSet<>();
    srv(s -> s.overworld().getAllEntities().forEach(e -> before.add(e.getId())));
    cmd("pokespawnat " + x + " -60 " + z + " " + props);
    int[] id = {-1};
    srv(s -> s.overworld().getAllEntities().forEach(e -> { if (e instanceof PokemonEntity p && !before.contains(e.getId())) {
      p.setNoAi(true); p.moveTo(x, -60, z, yaw, 0); p.setYBodyRot(yaw); p.setYHeadRot(yaw); id[0] = e.getId(); } }));
    for (int i = 0; i < 100; i++) { waitT(1); Entity e = on(() -> mc().level.getEntity(id[0])); if (e instanceof PokemonEntity p) { 
      on(() -> { p.setYBodyRot(yaw); p.yBodyRotO = yaw; p.setYHeadRot(yaw); p.yHeadRotO = yaw; }); return p; } }
    throw new RuntimeException("did not spawn: " + props);
  }
  static void cam(double x, double y, double z) throws Exception { cmd("tp @a " + x + " " + (y - 1.62) + " " + z + " 180 0"); waitT(6); }

  static BufferedImage shot() {
    return on(Test::grab);
  }
  static BufferedImage grab() {
      try (NativeImage n = Screenshot.takeScreenshot(mc().getMainRenderTarget())) {
        BufferedImage b = new BufferedImage(n.getWidth(), n.getHeight(), BufferedImage.TYPE_INT_RGB);
        int[] px = ((java.awt.image.DataBufferInt) b.getRaster().getDataBuffer()).getData();
        for (int y = 0; y < n.getHeight(); y++) for (int x = 0; x < n.getWidth(); x++) { px[y * b.getWidth() + x] = Integer.reverseBytes(n.getPixelRGBA(x, y)) >>> 8; }
        return b;
      }
  }
  static void save(BufferedImage b, String name) throws Exception { OUT.mkdirs(); javax.imageio.ImageIO.write(b, "png", new File(OUT, name + ".png")); }
  static void run() throws Exception {
    on(() -> {
      Options o = mc().options; L.info("PACKS {}", mc().getResourcePackRepository().getSelectedIds());
      LevelSettings ls = new LevelSettings("apt", GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
      mc().createWorldOpenFlows().createFreshLevel("apt" + System.currentTimeMillis(), ls, new WorldOptions(1, false, false),
        r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc().screen);
    });
    for (int i = 0; i < 2400 && !on(() -> mc().level != null && mc().player != null && mc().screen == null); i++) Thread.sleep(100);
    waitT(40);
    for (String g : new String[]{"doDaylightCycle", "doWeatherCycle", "doMobSpawning", "doPokemonSpawning"}) cmd("gamerule " + g + " false");
    cmd("time set 5000"); cmd("fill -20 -61 -20 20 -61 12 minecraft:light_gray_concrete"); cmd("fill -20 -60 -9 20 -45 -9 minecraft:light_blue_concrete");
    on(() -> { mc().options.hideGui = true; });
    L.info("WORLD READY gpu={} fps={}", on(() -> com.mojang.blaze3d.platform.GlUtil.getRenderer()), on(() -> mc().getFps()));

    Mine.start();
  }
}

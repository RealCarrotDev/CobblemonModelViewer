package apt;
import net.minecraft.client.Minecraft;

/** Places the camera every frame (not 20 times a second), so turning and zooming is as smooth as the screen allows. */
class Cam {
  private long last; double x = 0.5, d = 8, s;
  /** Glides towards the target the same way at any frame rate. */
  void frame(double tx, double ty, double td, double orbit, double pitch) { frame(tx, ty, td, orbit, pitch, 0); }
  /** side moves the picture left, as a part of the distance (room for a window on the right). */
  void frame(double tx, double ty, double td, double orbit, double pitch, double side) {
    var pl = Minecraft.getInstance().player; if (pl == null) return; long now = System.nanoTime(); double dt = last == 0 ? 1 : Math.min(0.25, (now - last) / 1e9), k = 1 - Math.exp(-dt * 9); last = now;
    x += (tx - x) * k; d += (td - d) * k; s += (side - s) * k; double a = Math.toRadians(orbit), p = Math.toRadians(pitch);
    pl.setDeltaMovement(0, 0, 0); pl.moveTo(x + Math.sin(a) * Math.cos(p) * d + Math.cos(a) * s * d, ty + Math.sin(p) * d - pl.getEyeHeight(), 0.5 + Math.cos(a) * Math.cos(p) * d - Math.sin(a) * s * d, (float) (180 - orbit), (float) pitch);
    pl.setYHeadRot(pl.getYRot()); pl.yHeadRotO = pl.getYRot();
  }
  static String fps() { return Minecraft.getInstance().getFps() + " FPS"; }
}

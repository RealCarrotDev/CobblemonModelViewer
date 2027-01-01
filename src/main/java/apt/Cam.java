package apt;
import net.minecraft.client.Minecraft;

/** Places the camera every frame (not 20 times a second), so turning and zooming is as smooth as the screen allows. */
class Cam {
  private long last; double x = 0.5, d = 8, s, px, py, pz; // px, py, pz = how far the view was moved by hand
  /** Moves the view with the mouse. right and up are in blocks, as seen on the screen. */
  void pan(double right, double up, double orbit, double pitch, double max) {
    double a = Math.toRadians(orbit), p = Math.toRadians(pitch), sp = Math.sin(p); px += Math.cos(a) * right - Math.sin(a) * sp * up; py += Math.cos(p) * up; pz += -Math.sin(a) * right - Math.cos(a) * sp * up;
    double l = Math.sqrt(px * px + py * py + pz * pz); if (l > max) { px *= max / l; py *= max / l; pz *= max / l; }
  }
  void center() { px = py = pz = 0; }
  /** Glides towards the target the same way at any frame rate. */
  void frame(double tx, double ty, double td, double orbit, double pitch) { frame(tx, ty, td, orbit, pitch, 0); }
  /** side moves the picture left, as a part of the distance (room for a window on the right). */
  void frame(double tx, double ty, double td, double orbit, double pitch, double side) {
    var pl = Minecraft.getInstance().player; if (pl == null) return; long now = System.nanoTime(); double dt = last == 0 ? 1 : Math.min(0.25, (now - last) / 1e9), k = 1 - Math.exp(-dt * 9); last = now;
    x += (tx - x) * k; d += (td - d) * k; s += (side - s) * k; double a = Math.toRadians(orbit), p = Math.toRadians(pitch);
    pl.setDeltaMovement(0, 0, 0); pl.moveTo(x + px + Math.sin(a) * Math.cos(p) * d + Math.cos(a) * s * d, Math.max(-120, ty + py + Math.sin(p) * d) - pl.getEyeHeight(), 0.5 + pz + Math.cos(a) * Math.cos(p) * d - Math.sin(a) * s * d, (float) (180 - orbit), (float) pitch);
    pl.setYHeadRot(pl.getYRot()); pl.yHeadRotO = pl.getYRot();
  }
  static String fps() { return Minecraft.getInstance().getFps() + " FPS"; }
}

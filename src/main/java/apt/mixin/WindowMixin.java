package apt.mixin;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(Window.class)
public class WindowMixin {
  @Redirect(method="<init>", at=@At(value="INVOKE", target="Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap=false))
  private long hidden(int w, int h, CharSequence t, long m, long s) {
    GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, Boolean.getBoolean("apt.show") ? 1 : 0);
    GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, 0);
    GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, 0);
    return GLFW.glfwCreateWindow(w, h, t, m, s);
  }
}

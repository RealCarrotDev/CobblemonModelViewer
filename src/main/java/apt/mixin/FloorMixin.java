package apt.mixin;
import net.minecraft.client.renderer.*;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Looking from below: the floor is not drawn, so the underside of the model can be seen. Water still is. */
@Mixin(LevelRenderer.class)
public class FloorMixin {
  @Inject(method="renderSectionLayer", at=@At("HEAD"), cancellable=true)
  private void no(RenderType t, double x, double y, double z, Matrix4f a, Matrix4f b, CallbackInfo ci) { if (y < -60 && t != RenderType.translucent()) ci.cancel(); }
}

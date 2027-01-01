package apt.mixin;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Always draw, even when a small hitbox is far from the camera. */
@Mixin(Entity.class)
public class FarMixin {
  @Inject(method="shouldRenderAtSqrDistance", at=@At("HEAD"), cancellable=true)
  private void far(double d, CallbackInfoReturnable<Boolean> c) { c.setReturnValue(true); }
}

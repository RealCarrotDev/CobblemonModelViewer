package apt.mixin;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(MouseHandler.class)
public class MouseMixin {
  @Inject(method="grabMouse", at=@At("HEAD"), cancellable=true)
  private void no(CallbackInfo ci) { ci.cancel(); }
}

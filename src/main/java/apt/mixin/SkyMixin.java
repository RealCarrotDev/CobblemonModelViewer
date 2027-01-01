package apt.mixin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** The game turns the sky black under the world. Here it stays the same from every angle. */
@Mixin(ClientLevel.ClientLevelData.class)
public class SkyMixin {
  @Inject(method="getHorizonHeight", at=@At("HEAD"), cancellable=true)
  private void horizon(CallbackInfoReturnable<Double> c) { c.setReturnValue(-10000.0); }
  @Inject(method="getClearColorScale", at=@At("HEAD"), cancellable=true)
  private void dark(CallbackInfoReturnable<Float> c) { c.setReturnValue(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y < -64 ? -1000f : 1000f); }
}

package apt.mixin;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockSoundKeyframe;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Sound keys are always heard at full strength, however far away the camera is (the game makes them quieter). */
@Mixin(BedrockSoundKeyframe.class)
public class SoundKeyMixin {
  @Inject(method = "run", at = @At("HEAD"), cancellable = true, remap = false)
  private void apt$play(Entity e, PosableState s, CallbackInfo ci) { apt.Snd.play(((BedrockSoundKeyframe) (Object) this).getSound()); ci.cancel(); }
}

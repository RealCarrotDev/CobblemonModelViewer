package apt.mixin;
import java.util.Map;
import net.minecraft.client.sounds.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(SoundManager.class)
public interface SoundsAccessor { @Accessor("registry") Map<ResourceLocation, WeighedSoundEvents> apt$registry(); @Accessor("soundCache") Map<ResourceLocation, Resource> apt$cache(); }

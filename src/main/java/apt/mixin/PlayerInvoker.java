package apt.mixin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Player.class)
public interface PlayerInvoker {
  @Invoker("setShoulderEntityLeft") void apt$left(CompoundTag t);
  @Invoker("setShoulderEntityRight") void apt$right(CompoundTag t);
}

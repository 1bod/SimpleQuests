package io.github.flemmli97.simplequests.mixin;

import com.mojang.authlib.GameProfile;
import io.github.flemmli97.simplequests.data.PlayerData;
import io.github.flemmli97.simplequests.data.SimpleQuestDataGet;
import io.github.flemmli97.simplequests.gui.QuestGui;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin extends Player implements SimpleQuestDataGet {

    @Unique
    private PlayerData simplequestData;

    private ServerPlayerMixin(Level level, GameProfile gameProfile) {
        super(level, gameProfile);
    }

    @Inject(method = "<init>*", at = @At("RETURN"))
    private void initData(CallbackInfo info) {
        this.simplequestData = new PlayerData((ServerPlayer) (Object) this);
    }

    @Inject(method = "restoreFrom", at = @At("RETURN"))
    private void copyOld(ServerPlayer oldPlayer, boolean alive, CallbackInfo info) {
        this.simplequestData.clone(PlayerData.get(oldPlayer));
    }

    @Inject(method = "readAdditionalSaveData", at = @At("RETURN"))
    private void save(ValueInput compound, CallbackInfo info) {
        compound.read("SimpleQuestData", CompoundTag.CODEC).ifPresent(this.simplequestData::load);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void guiUpdate(CallbackInfo info) {
        if (this.containerMenu instanceof QuestGui gui && this.tickCount % 20 == 0) {
            gui.update();
        }
        this.simplequestData.tick();
    }

    @Inject(method = "addAdditionalSaveData", at = @At("RETURN"))
    private void read(ValueOutput compound, CallbackInfo info) {
        compound.store("SimpleQuestData", CompoundTag.CODEC, this.simplequestData.save());
    }

    @Override
    public PlayerData simpleQuestPlayerData() {
        return this.simplequestData;
    }
}
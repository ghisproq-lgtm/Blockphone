package dev.mchandy.tripod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Was auf dem Stativ steht: das Handy (als Item, mit allem was daran haengt) und wem es gehoert.
 * Wird an die Spieler in der Naehe geschickt, damit sie das Handy auf dem Stativ sehen.
 */
public class TripodBlockEntity extends BlockEntity {
    private ItemStack phone = ItemStack.EMPTY;
    private UUID owner;
    private String ownerName = "";

    public TripodBlockEntity(BlockPos pos, BlockState state) {
        super(Tripods.TRIPOD_BE.get(), pos, state);
    }

    public boolean hasPhone() {
        return !phone.isEmpty() && owner != null;
    }

    public ItemStack phone() {
        return phone;
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    void put(ItemStack stack, UUID owner, String ownerName) {
        this.phone = stack;
        this.owner = owner;
        this.ownerName = ownerName == null ? "" : ownerName;
        changed();
    }

    /** Nimmt das Handy heraus (leer, wenn keins da ist). */
    ItemStack take() {
        ItemStack out = phone;
        phone = ItemStack.EMPTY;
        owner = null;
        ownerName = "";
        changed();
        return out;
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (hasPhone()) {
            tag.put("Phone", phone.save(registries));
            tag.putUUID("Owner", owner);
            tag.putString("OwnerName", ownerName);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Phone") && tag.hasUUID("Owner")) {
            phone = ItemStack.parseOptional(registries, tag.getCompound("Phone"));
            owner = tag.getUUID("Owner");
            ownerName = tag.getString("OwnerName");
        } else {
            phone = ItemStack.EMPTY;
            owner = null;
            ownerName = "";
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        // nie leer: ein leeres Paket wuerde der Client ignorieren und das Handy weiter zeigen
        tag.putBoolean("Sync", true);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

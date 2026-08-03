package com.ember.duality.item;

/**
 * Vial of Twilight — registered placeholder artifact item.
 * Uses base ArtifactItem behavior (Curios slot, tooltip, ICurioItem).
 * Kept as a valid class to avoid classloading errors from ModItems registration.
 *
 * Note: ModItems.java line 118 registers this as ArtifactItem::new,
 * so this class file is not directly referenced. It exists to prevent
 * confusion if someone tries to find VialOfTwilightItem by name.
 */
public class VialOfTwilightItem extends ArtifactItem {

    public VialOfTwilightItem() {
        super();
    }
}

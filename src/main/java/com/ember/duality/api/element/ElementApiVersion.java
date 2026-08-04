package com.ember.duality.api.element;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Versioning descriptor for the Duality Elemental Public API.
 */
public final class ElementApiVersion implements Comparable<ElementApiVersion> {

    public static final int MAJOR = 2;
    public static final int MINOR = 8;
    public static final int PATCH = 0;

    public static final ElementApiVersion CURRENT = new ElementApiVersion(MAJOR, MINOR, PATCH);

    private final int majorVersion;
    private final int minorVersion;
    private final int patchVersion;

    public ElementApiVersion(int major, int minor, int patch) {
        this.majorVersion = Math.max(0, major);
        this.minorVersion = Math.max(0, minor);
        this.patchVersion = Math.max(0, patch);
    }

    public int getMajor() {
        return majorVersion;
    }

    public int getMinor() {
        return minorVersion;
    }

    public int getPatch() {
        return patchVersion;
    }

    @Nonnull
    public String getVersionString() {
        return majorVersion + "." + minorVersion + "." + patchVersion;
    }

    public boolean isCompatible(int targetMajor, int targetMinor) {
        return this.majorVersion == targetMajor && this.minorVersion >= targetMinor;
    }

    public boolean isCompatible(@Nonnull ElementApiVersion target) {
        if (target == null) return false;
        return isCompatible(target.getMajor(), target.getMinor());
    }

    @Override
    public int compareTo(@Nonnull ElementApiVersion o) {
        Objects.requireNonNull(o, "ElementApiVersion to compare cannot be null");
        if (this.majorVersion != o.majorVersion) {
            return Integer.compare(this.majorVersion, o.majorVersion);
        }
        if (this.minorVersion != o.minorVersion) {
            return Integer.compare(this.minorVersion, o.minorVersion);
        }
        return Integer.compare(this.patchVersion, o.patchVersion);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ElementApiVersion that)) return false;
        return majorVersion == that.majorVersion && minorVersion == that.minorVersion && patchVersion == that.patchVersion;
    }

    @Override
    public int hashCode() {
        return Objects.hash(majorVersion, minorVersion, patchVersion);
    }

    @Override
    public String toString() {
        return getVersionString();
    }
}

package io.github.xiao232ming.oritechaddonsone.addon;

/** Implemented by block entities that hold a destroy configuration (a Type II addon or placed addon). */
public interface DestroySettingsHost {

    DestroySettings destroySettings();

    void setDestroySettings(DestroySettings settings);

    boolean hasDestroyAddon();
}

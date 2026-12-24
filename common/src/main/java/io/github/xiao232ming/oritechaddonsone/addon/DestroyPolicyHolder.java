package io.github.xiao232ming.oritechaddonsone.addon;

import org.jetbrains.annotations.Nullable;

/** Duck interface applied by output-handler mixins so machine outputs can share the machine's policy. */
public interface DestroyPolicyHolder {

    void oritechaddonsone$setDestroyPolicy(@Nullable DestroyPolicy policy);

    @Nullable
    DestroyPolicy oritechaddonsone$destroyPolicy();
}

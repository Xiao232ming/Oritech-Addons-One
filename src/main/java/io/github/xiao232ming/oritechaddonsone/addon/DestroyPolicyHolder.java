package io.github.xiao232ming.oritechaddonsone.addon;

import org.jetbrains.annotations.Nullable;

/** Duck interface applied by the output-handler mixins so a machine's output views can share its policy. */
public interface DestroyPolicyHolder {

    void oritechaddonsone$setDestroyPolicy(@Nullable DestroyPolicy policy);
}

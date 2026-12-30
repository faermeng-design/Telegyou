// Telegyou JNI entry points for exteraHook by exteraSquad.
// The pinned hook-core AAR publishes a static Prefab library.
#include "exterahook.h"

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *) {
    return ExteraHookJniOnLoad(vm);
}

extern "C" JNIEXPORT void JNICALL JNI_OnUnload(JavaVM *vm, void *) {
    ExteraHookJniOnUnload(vm);
}

LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := xcertplay_i2c
LOCAL_SRC_FILES := linux_i2c_jni.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := local_hotspot_radio
LOCAL_SRC_FILES := local_hotspot_radio.c
LOCAL_CFLAGS := -Wall -Wextra -Werror
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := legacy_usb_compat
LOCAL_SRC_FILES := legacy_usb_jni.c
LOCAL_CFLAGS := -Wall -Wextra -Werror
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := legacy_fast
LOCAL_ARM_MODE := arm
LOCAL_SRC_FILES := legacy_fast_jni.c
ifeq ($(TARGET_ARCH_ABI),armeabi-v7a)
    LOCAL_SRC_FILES += legacy_fast_neon.c.neon
    LOCAL_CFLAGS := -O3 -DLEGACY_FAST_HAVE_ARM_NEON=1 -Wall -Wextra -Werror
else
    LOCAL_CFLAGS := -O3 -Wall -Wextra -Werror
endif
include $(BUILD_SHARED_LIBRARY)

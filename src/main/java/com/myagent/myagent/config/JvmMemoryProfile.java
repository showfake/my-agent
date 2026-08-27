package com.myagent.myagent.config;

public enum JvmMemoryProfile {
    SMALL(0),
    MEDIUM(1),
    LARGE(2),
    UNLIMITED(3);

    private final int sliderIndex;

    JvmMemoryProfile(int sliderIndex) {
        this.sliderIndex = sliderIndex;
    }

    public int sliderIndex() {
        return sliderIndex;
    }

    public static JvmMemoryProfile fromSliderIndex(int sliderIndex) {
        for (JvmMemoryProfile profile : values()) {
            if (profile.sliderIndex == sliderIndex) {
                return profile;
            }
        }
        return UNLIMITED;
    }

    public static JvmMemoryProfile fromName(String value) {
        for (JvmMemoryProfile profile : values()) {
            if (profile.name().equals(value)) {
                return profile;
            }
        }
        return UNLIMITED;
    }
}

package com.zane.cb360;

/** Automatic trigger cadence only; reference validity and shutter timing are independent safety limits. */
public enum AutoCalibrationLevel {
    HIGH("高频",20000,1000),
    // Low tolerates longer transient scene faults. Both ordinary levels still refresh at the
    // existing 30-second validity boundary; reducing interruptions cannot extend reference life.
    DEFAULT("默认",30000,2000),
    LOW("低频",30000,5000);

    public final String label;
    final long referenceRefreshMs,sceneFaultPersistenceMs;

    AutoCalibrationLevel(String label,long referenceRefreshMs,long sceneFaultPersistenceMs) {
        this.label=label; this.referenceRefreshMs=referenceRefreshMs; this.sceneFaultPersistenceMs=sceneFaultPersistenceMs;
    }

    public static AutoCalibrationLevel fromPreference(String stored) {
        if(stored!=null) for(AutoCalibrationLevel level:values()) if(level.name().equals(stored)) return level;
        return DEFAULT;
    }
}

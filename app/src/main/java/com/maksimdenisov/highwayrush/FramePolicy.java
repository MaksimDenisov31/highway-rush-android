package com.maksimdenisov.highwayrush;

/** Pure selection and pacing policy, independent of Android and physical display hardware. */
public final class FramePolicy {
    public static float include(float best,int width,int height,int candidateWidth,int candidateHeight,float hz) {
        if(width==candidateWidth && height==candidateHeight && Float.isFinite(hz) && hz>=24 && hz<=360)
            return Math.max(best,hz);
        return best;
    }
    public static float request(float maximum,boolean running,boolean focused,boolean economy,boolean saver,int thermal) {
        if(!running || !focused || !Float.isFinite(maximum) || maximum<24)return 0;
        return Math.min(maximum,thermal>=4?30:(economy||saver||thermal>=3)?60:maximum);
    }
    public static boolean shouldDraw(long now,long lastDraw,float target) {
        // Integer division of VSync: 120 -> 60, 90 -> 45 when the system refuses 60 Hz.
        return lastDraw==0 || target<=0 || now-lastDraw>= (long)(1_000_000_000d/target)-500_000;
    }
}

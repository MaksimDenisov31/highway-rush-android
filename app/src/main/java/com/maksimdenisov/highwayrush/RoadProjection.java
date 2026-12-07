package com.maksimdenisov.highwayrush;

/** One pinhole-style ground projection shared by asphalt, markings, lamps and traffic. */
public final class RoadProjection {
    public static final float CENTER=210, FAR_HALF=9, NEAR_HALF=280;
    public static float depth(float z){float t=1-z;return t*t;}
    public static float halfAt(float t){return FAR_HALF+(NEAR_HALF-FAR_HALF)*t;}
    public static float half(float z){return halfAt(depth(z));}
    public static float x(float roadFraction,float z){return CENTER+roadFraction*half(z);}
    public static float lane(float lane,float z){return x(lane*2f/3,z);}
    public static float y(float z,float horizon,float span){return horizon+span*depth(z);}
    public static float spriteScale(float z,float span){
        // Keep the entire opaque car/barrier hull on asphalt, even on shorter portrait screens.
        float narrowing=(NEAR_HALF-FAR_HALF)/Math.max(1,span);
        float envelope=Math.max(40,Math.max(18+73*narrowing,Math.max(31+45*narrowing,38+41*narrowing)));
        float factor=Math.min(1.70f,(NEAR_HALF-FAR_HALF)/(3*envelope));
        return depth(z)*factor;
    }
    public static float carScale(float z,float span){
        float narrowing=(NEAR_HALF-FAR_HALF)/Math.max(1,span);
        float envelope=Math.max(33,Math.max(18+73*narrowing,31+45*narrowing));
        return depth(z)*Math.min(1.70f,(NEAR_HALF-FAR_HALF)/(3*envelope));
    }
    public static float phase(float scroll,int index,int count){
        // A whole-road period keeps each physical marker's identity during wraparound.
        float z=index/(float)count-scroll%1;
        return z<0?z+1:z;
    }
}

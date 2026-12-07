package com.maksimdenisov.highwayrush;

public final class ProjectionTest {
    private static int checks;
    private static void check(boolean value,String name){if(!value)throw new AssertionError(name);checks++;}
    public static void main(String[] args){
        for(float span:new float[]{330,400,590,800}){
            float horizon=span*.4f;
            // Asphalt, kerbs, rails and lamp bases must each form a straight line in screen space.
            for(float fraction:new float[]{-1.16f,-1.09f,-1.035f,-1,-1f/3,1f/3,1,1.035f,1.09f,1.16f}){
                float top=RoadProjection.x(fraction,1),bottom=RoadProjection.x(fraction,0);
                for(int i=0;i<=200;i++){
                    float z=i/200f,t=(RoadProjection.y(z,horizon,span)-horizon)/span;
                    check(Math.abs(RoadProjection.x(fraction,z)-(top+(bottom-top)*t))<.0002f,"straight projected line");
                }
            }
            // Check the opaque vehicle/barrier envelope at every depth, including outer lanes at spawn.
            float[][] hull={{-18,-73},{18,-73},{-31,-45},{31,-45},{-38,-41},{38,-41},{-40,0},{40,0},{-33,12},{33,12}};
            for(int lane=-1;lane<=1;lane++)for(int i=0;i<=220;i++){
                float z=1-i/200f,s=RoadProjection.spriteScale(z,span),x=RoadProjection.lane(lane,z),y=RoadProjection.y(z,horizon,span);
                for(float[] corner:hull){
                    float pointX=x+corner[0]*s,pointY=y+corner[1]*s;
                    float edge=RoadProjection.halfAt((pointY-horizon)/span);
                    check(Math.abs(pointX-210)<=edge+.0002f,"complete traffic hull stays on asphalt");
                    check(pointY>=horizon-.0001f,"traffic does not spawn above road");
                }
            }
        }
        check(RoadProjection.spriteScale(1,590)==0,"vanishing size at horizon");
        // A visible marker moves toward the camera continuously, including across old short-period boundaries.
        for(int count:new int[]{8,12,16,20,30})for(int index=0;index<count;index++){
            float previous=RoadProjection.phase(0,index,count);
            for(int i=1;i<=2000;i++){
                float z=RoadProjection.phase(i*.0005f,index,count),delta=z-previous;
                check(Math.abs(delta+.0005f)<.00001f || Math.abs(delta-.9995f)<.00001f,"continuous phase, wrap only at camera");
                previous=z;
            }
        }
        System.out.println("PASS: "+checks+" perspective, asphalt containment and motion assertions");
    }
}

package com.maksimdenisov.highwayrush;

public final class FramePolicyTest {
    private static int checks;
    private static void check(boolean value,String name){if(!value)throw new AssertionError(name);checks++;}
    public static void main(String[] args){
        float hz=FramePolicy.include(60,1080,2400,1080,2400,120);
        check(hz==120,"120 Hz supported");
        check(FramePolicy.include(hz,1080,2400,1440,3200,144)==120,"never change resolution");
        check(FramePolicy.include(60,1080,2400,1080,2400,90)==90,"90 Hz");
        check(FramePolicy.include(120,1080,2400,1080,2400,144)==144,"144 Hz");
        check(FramePolicy.include(144,1080,2400,1080,2400,240)==240,"240 Hz");
        check(FramePolicy.include(hz,1080,2400,1080,2400,Float.NaN)==hz,"ignore NaN");
        check(FramePolicy.include(hz,1080,2400,1080,2400,Float.POSITIVE_INFINITY)==hz,"ignore infinite mode");
        check(FramePolicy.include(hz,1080,2400,1080,2400,0)==hz,"ignore invalid zero mode");
        check(FramePolicy.request(120,true,true,false,false,0)==120,"request native 120 Hz");
        check(FramePolicy.request(144,true,true,false,false,0)==144,"no arbitrary 120 cap on flagships");
        check(FramePolicy.request(60,true,true,false,false,0)==60,"60 Hz device");
        check(FramePolicy.request(120,true,true,true,false,0)==60,"economy capped at 60");
        check(FramePolicy.request(120,true,true,false,true,0)==60,"power saver capped at 60");
        check(FramePolicy.request(120,true,true,false,false,3)==60,"thermal severe capped at 60");
        check(FramePolicy.request(120,true,true,false,false,4)==30,"thermal critical capped at 30");
        check(FramePolicy.request(120,false,true,false,false,0)==0,"no high rate on pause");
        check(FramePolicy.request(120,true,false,false,false,0)==0,"no high rate without focus");
        check(FramePolicy.request(Float.NaN,true,true,false,false,0)==0,"invalid maximum");
        for(int vsync:new int[]{30,60,90,120,144,240}){
            long last=0;int drawn=0;
            for(int i=1;i<=vsync*10;i++){
                long now=Math.round(i*1e9/vsync);
                if(FramePolicy.shouldDraw(now,last,vsync)){drawn++;last=now;}
            }
            check(drawn==vsync*10,"no skipped frames at native "+vsync);
        }
        long last=0;int drawn=0;
        for(int i=1;i<=1200;i++){
            long now=Math.round(i*1e9/120);
            if(FramePolicy.shouldDraw(now,last,60)){drawn++;last=now;}
        }
        check(drawn==600,"120 Hz display draws 60 FPS in economy");
        // Compare actual gameplay progression across cheap and high refresh displays, with traffic removed.
        float reference=0;
        for(int fps:new int[]{30,60,90,120,144,240}){
            GameEngine game=new GameEngine(new java.util.Random(1));game.start();
            for(int i=0;i<fps*120;i++){game.obstacles.clear();game.update(1f/fps);}
            if(reference==0)reference=game.distance;
            check(Math.abs(game.distance-reference)<2,"same distance at "+fps+" FPS");
            check(game.speed()==GameEngine.MAX_SPEED,"same maximum speed at "+fps+" FPS");
        }
        System.out.println("PASS: "+checks+" display/pacing/game-speed assertions");
    }
}

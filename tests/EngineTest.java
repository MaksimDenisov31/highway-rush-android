package com.maksimdenisov.highwayrush;
import java.util.*;

public final class EngineTest {
    static int checks;
    static void check(boolean value,String name){if(!value)throw new AssertionError(name);checks++;}
    static GameEngine fresh(){GameEngine g=new GameEngine(new Random(124));g.start();return g;}
    public static void main(String[] args){
        GameEngine g=fresh();
        g.steer(-1);g.steer(-1);check(g.targetLane==-1,"left boundary");
        g.steer(1);g.steer(1);g.steer(1);check(g.targetLane==1,"right boundary");
        g.update(.08f);check(g.x>0&&g.x<1,"smooth lane transition");
        g.update(.2f);check(Math.abs(g.x-1)<.001f,"lane reached");
        g.pause();float d=g.distance,x=g.x;g.steer(-1);g.update(.2f);
        check(g.distance==d&&g.x==x&&g.targetLane==1,"pause freezes score and steering");
        g.resume();g.update(.1f);check(g.distance>d,"resume");
        g=fresh();g.obstacles.add(new GameEngine.Obstacle(0,0,.15f));g.update(.1f);
        check(g.state==GameEngine.State.CRASHED,"collision");
        d=g.distance;g.update(.1f);check(g.distance==d,"crash freezes score");
        g.start();check(g.score()==0&&g.obstacles.isEmpty()&&g.x==0,"restart clears race");
        g=fresh();g.steer(1);g.update(.2f);g.obstacles.add(new GameEngine.Obstacle(-1,0,.11f));g.update(.1f);
        check(g.state==GameEngine.State.RUNNING,"safe neighbouring lane");
        g=fresh();g.steer(1);g.obstacles.add(new GameEngine.Obstacle(0,1,.11f));g.update(.01f);
        check(g.state==GameEngine.State.CRASHED,"cannot teleport out of collision");
        GameEngine a=fresh(),b=fresh();for(int i=0;i<60;i++)a.update(1f/60);for(int i=0;i<120;i++)b.update(1f/120);
        check(Math.abs(a.distance-b.distance)<.01f,"frame rate independent distance");
        check(a.obstacles.size()==b.obstacles.size(),"frame rate independent spawning");
        g=fresh();g.update(Float.NaN);g.update(-1);check(g.distance==0,"invalid frame time ignored");
        // Inspect thousands of generated waves while removing passed traffic to avoid intentional crashes.
        g=fresh();int waves=0;float lastSpawn=-10;
        for(int i=0;i<120000;i++){
            g.obstacles.clear();g.update(1f/60);
            if(!g.obstacles.isEmpty()){
                waves++;HashSet<Integer> lanes=new HashSet<>();
                for(GameEngine.Obstacle o:g.obstacles){check(o.lane>=-1&&o.lane<=1,"valid lane");lanes.add(o.lane);}
                check(lanes.size()<=2,"always an open lane");
                // At maximum speed, spacing at the collision plane is >= .95s: enough for two lane changes (~.31s).
                if(lastSpawn>0)check(g.elapsed-lastSpawn>=1.02f,"reaction gap between waves");
                lastSpawn=g.elapsed;
            }
        }
        check(waves>1000,"long procedural race");check(g.speed()==GameEngine.MAX_SPEED,"maximum speed capped");
        check(g.score()==(int)g.distance,"one metre one point");
        g=fresh();float previousSpeed=g.speed(),previousRoad=g.roadSpeed();
        check(previousSpeed==70,"gentle starting speed");
        for(int seconds:new int[]{15,30,60,90,120}){
            g.elapsed=seconds;
            check(g.speed()>previousSpeed,"difficulty increases at "+seconds+" seconds");
            check(g.roadSpeed()>previousRoad,"actual road and traffic accelerate at "+seconds+" seconds");
            previousSpeed=g.speed();previousRoad=g.roadSpeed();
        }
        check(g.roadSpeed()>.6f,"late race is more than three times faster visually");
        GameEngine early=fresh(),late=fresh();late.elapsed=100;
        GameEngine.Obstacle earlyCar=new GameEngine.Obstacle(-1,0,.9f),lateCar=new GameEngine.Obstacle(-1,0,.9f);
        early.obstacles.add(earlyCar);late.obstacles.add(lateCar);
        for(int i=0;i<60;i++){early.update(1f/60);late.update(1f/60);}
        check(late.scroll>early.scroll*3,"actual road displacement accelerates");
        check(.9f-lateCar.z>(.9f-earlyCar.z)*3,"actual traffic approaches faster");
        check(late.distance>early.distance*3,"actual distance scoring follows speed");
        check((1-GameEngine.PLAYER_Z-.047f)/g.roadSpeed()>1.2f,"maximum speed retains visible reaction time");
        System.out.println("PASS: "+checks+" assertions, "+waves+" procedural waves");
    }
}

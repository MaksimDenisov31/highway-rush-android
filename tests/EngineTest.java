package com.maksimdenisov.highwayrush;
import java.util.*;

public final class EngineTest {
    static int checks;
    static void check(boolean value,String name){if(!value)throw new AssertionError(name);checks++;}
    static GameEngine fresh(){GameEngine g=new GameEngine(new Random(124));g.start();g.obstacles.clear();g.coins.clear();return g;}
    static void advance(GameEngine g,int frames){for(int i=0;i<frames;i++){g.obstacles.clear();g.coins.clear();g.update(1f/60);}}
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
        g.start();check(g.score()==0&&g.obstacles.size()==4&&g.coins.size()==6&&g.x==0,"restart begins with dense traffic and coins");
        g=fresh();g.steer(1);g.update(.2f);g.obstacles.add(new GameEngine.Obstacle(-1,0,.11f));g.update(.1f);
        check(g.state==GameEngine.State.RUNNING,"safe neighbouring lane");
        g=fresh();g.steer(1);g.obstacles.add(new GameEngine.Obstacle(0,1,.11f));g.update(.01f);
        check(g.state==GameEngine.State.CRASHED,"cannot teleport out of collision");
        GameEngine a=fresh(),b=fresh();for(int i=0;i<60;i++)a.update(1f/60);for(int i=0;i<120;i++)b.update(1f/120);
        check(Math.abs(a.distance-b.distance)<.01f,"frame rate independent distance");
        check(a.obstacles.size()==b.obstacles.size(),"frame rate independent spawning");
        g=fresh();g.update(Float.NaN);g.update(-1);check(g.distance==0,"invalid frame time ignored");
        // Inspect thousands of generated waves while removing passed traffic to avoid intentional crashes.
        g=fresh();int waves=0;float lastSpawn=-10;int lastRoute=4;
        for(int i=0;i<120000;i++){
            g.obstacles.clear();g.coins.clear();g.update(1f/60);
            if(!g.obstacles.isEmpty()){
                waves++;HashSet<Integer> lanes=new HashSet<>();
                for(GameEngine.Obstacle o:g.obstacles){check(o.lane>=-1&&o.lane<=1,"valid lane");lanes.add(o.lane);}
                check(lanes.size()<=2,"always an open lane");
                check(g.coins.size()==3,"coin trail with each wave");
                int route=g.coins.get(0).lane;
                for(GameEngine.Obstacle o:g.obstacles)check(o.lane!=route,"coin route is not blocked by its own wave");
                check(route!=lastRoute,"route changes to make steering necessary");lastRoute=route;
                if(lastSpawn>0)check(g.scroll-lastSpawn>=.32f&&g.scroll-lastSpawn<=.36f,"spatial wave gap stays safe under braking");
                lastSpawn=g.scroll;
            }
        }
        check(waves>1000,"long procedural race");check(g.speed()==GameEngine.MAX_SPEED,"maximum speed capped");
        check(g.score()==(int)g.distance+g.bonusScore(),"distance plus coin bonus");
        g=fresh();float previousSpeed=g.speed(),previousRoad=g.roadSpeed();
        check(previousSpeed==50,"gentle starting speed");
        for(int seconds=5;seconds<=35;seconds+=5){
            advance(g,5*60);
            check(g.speed()>previousSpeed,"difficulty increases at "+seconds+" seconds");
            check(g.roadSpeed()>previousRoad,"actual road and traffic accelerate at "+seconds+" seconds");
            previousSpeed=g.speed();previousRoad=g.roadSpeed();
        }
        check(g.speed()==180,"speed is capped at 180");
        GameEngine early=fresh(),late=fresh();advance(late,35*60);
        GameEngine.Obstacle earlyCar=new GameEngine.Obstacle(-1,0,.9f),lateCar=new GameEngine.Obstacle(-1,0,.9f);
        early.obstacles.add(earlyCar);late.obstacles.add(lateCar);
        for(int i=0;i<60;i++){early.update(1f/60);late.update(1f/60);}
        check(.9f-lateCar.z>(.9f-earlyCar.z)*2,"actual traffic approaches faster");
        check(late.distance>early.distance*3,"actual distance scoring follows speed");
        check((1-GameEngine.PLAYER_Z-.052f)/g.roadSpeed()>1.5f,"maximum speed retains visible reaction time");
        float fast=g.speed();g.tapBrake();check(g.speed()==fast-15,"tap brake immediately lowers speed");
        g.setBraking(true);advance(g,60);check(g.speed()<fast-60,"holding brake reduces speed continuously");
        advance(g,240);check(g.speed()==50,"brake never drops below 50");
        g.setBraking(false);advance(g,60);check(g.speed()>53.9f&&g.speed()<54.1f,"release resumes gradual acceleration");
        g.setBraking(true);g.pause();check(!g.isBraking(),"pause releases brake");
        float pausedSpeed=g.speed();g.tapBrake();g.update(.2f);check(g.speed()==pausedSpeed,"pause freezes speed and ignores brake pulse");
        g.resume();check(!g.isBraking(),"resume does not keep a stale brake press");
        g=fresh();g.coins.add(new GameEngine.Coin(0,.14f));g.update(.01f);
        check(g.coinsCollected==1&&g.bonusScore()==25&&g.score()==(int)g.distance+25,"coin awards 25 bonus points");
        g.update(.01f);check(g.coinsCollected==1,"coin awarded once");
        g=fresh();g.coins.add(new GameEngine.Coin(1,.14f));g.update(.1f);check(g.coinsCollected==0,"adjacent lane coin not collected");
        g=fresh();g.coins.add(new GameEngine.Coin(0,.14f));g.obstacles.add(new GameEngine.Obstacle(0,0,.14f));g.update(.01f);
        check(g.state==GameEngine.State.CRASHED&&g.coinsCollected==0,"crash does not award overlapping coin");
        g=fresh();g.coins.add(new GameEngine.Coin(0,.14f));g.pause();g.update(.1f);check(g.coinsCollected==0,"coins freeze on pause");
        g.resume();g.update(.01f);g.start();check(g.coinsCollected==0&&g.score()==0&&g.speed()==50&&!g.isBraking(),"restart clears bonuses and brake");
        GameEngine accelerating=fresh(),slowing=fresh();advance(accelerating,35*60);advance(slowing,35*60);
        float startA=accelerating.scroll,startB=slowing.scroll;slowing.setBraking(true);advance(accelerating,120);advance(slowing,120);
        check(accelerating.scroll-startA>(slowing.scroll-startB)*1.3f,"brake slows actual world displacement");
        g=new GameEngine(new Random(124));g.start();
        for(int i=0;i<180&&g.state==GameEngine.State.RUNNING;i++)g.update(1f/60);
        check(g.state==GameEngine.State.CRASHED&&g.elapsed>1.5f&&g.elapsed<3,"starting traffic promptly requires a manoeuvre with reaction time");
        System.out.println("PASS: "+checks+" assertions, "+waves+" procedural waves");
    }
}

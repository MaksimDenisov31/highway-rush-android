package com.maksimdenisov.highwayrush;

import java.util.ArrayList;
import java.util.Random;

/** Platform-independent simulation. Coordinates: lane -1..1, depth 1 (far) to 0 (near). */
public final class GameEngine {
    public enum State { READY, RUNNING, PAUSED, CRASHED }
    public static final float PLAYER_Z = .10f;
    public static final float INITIAL_SPEED=50, MAX_SPEED=180;
    public static final int COIN_VALUE=25;
    public static final class Obstacle {
        public final int lane, kind;
        public float z;
        public Obstacle(int lane, int kind, float z) { this.lane=lane; this.kind=kind; this.z=z; }
    }
    public static final class Coin {
        public final int lane;
        public float z;
        public Coin(int lane,float z){this.lane=lane;this.z=z;}
    }
    public final ArrayList<Obstacle> obstacles = new ArrayList<>(16);
    public final ArrayList<Coin> coins = new ArrayList<>(32);
    public State state = State.READY;
    public float x, distance, elapsed, scroll;
    public int targetLane;
    public int coinsCollected;
    public float coinFlash;
    private float currentSpeed=INITIAL_SPEED, spawnRemaining;
    private boolean braking;
    private int lastFreeLane;
    private final Random random;
    public GameEngine() { this(new Random()); }
    public GameEngine(Random random) { this.random=random; }
    public void start() {
        obstacles.clear();coins.clear();x=0;targetLane=0;distance=0;elapsed=0;scroll=0;
        coinsCollected=0;coinFlash=0;currentSpeed=INITIAL_SPEED;braking=false;lastFreeLane=0;
        spawnRemaining=.34f;state=State.RUNNING;
        spawnWave(.70f);spawnWave(1.04f);
    }
    public void steer(int direction) {
        if (state==State.RUNNING) targetLane=Math.max(-1,Math.min(1,targetLane+Integer.signum(direction)));
    }
    public void pause() { braking=false;if (state==State.RUNNING) state=State.PAUSED; }
    public void resume() { if (state==State.PAUSED) state=State.RUNNING; }
    public int bonusScore(){return coinsCollected*COIN_VALUE;}
    public int score() { return (int)distance+bonusScore(); }
    public float speed() { return currentSpeed; }
    public float roadSpeed() { return .22f+(currentSpeed-INITIAL_SPEED)*.0023f; }
    public boolean isBraking(){return braking;}
    public void setBraking(boolean value){braking=value && state==State.RUNNING;}
    public void tapBrake(){if(state==State.RUNNING)currentSpeed=Math.max(INITIAL_SPEED,currentSpeed-15);}
    public void update(float seconds) {
        if (state!=State.RUNNING || !Float.isFinite(seconds) || seconds<=0) return;
        // Substeps prevent tunnelling during slow frames and make steering frame-rate independent.
        float remaining=Math.min(seconds,.25f);
        while (remaining>0 && state==State.RUNNING) {
            float dt=Math.min(remaining,1f/120); tick(dt); remaining-=dt;
        }
    }
    private void tick(float dt) {
        elapsed+=dt;
        currentSpeed=Math.max(INITIAL_SPEED,Math.min(MAX_SPEED,currentSpeed+(braking?-55:4)*dt));
        coinFlash=Math.max(0,coinFlash-dt);
        float travel=dt*roadSpeed();
        distance+=speed()/3.6f*dt; scroll+=travel;
        float dx=targetLane-x;
        x+=Math.signum(dx)*Math.min(Math.abs(dx),dt*6.5f);
        // World spacing, not a wall-clock timer: braking slows new traffic and coins too.
        spawnRemaining-=travel;
        if (spawnRemaining<=0) {
            spawnWave(1.04f);
            spawnRemaining+=.34f;
        }
        for (int i=obstacles.size()-1;i>=0;i--) {
            Obstacle o=obstacles.get(i); o.z-=travel;
            // Both the car and obstacle have depth and width. A gap is never a full lane wide.
            if (Math.abs(o.z-PLAYER_Z)<.052f && Math.abs(o.lane-x)<(o.kind==1?.64f:.60f)) {state=State.CRASHED;braking=false;}
            if (o.z<-.15f) obstacles.remove(i);
        }
        for(int i=coins.size()-1;i>=0;i--){
            Coin coin=coins.get(i);coin.z-=travel;
            if(state==State.RUNNING && Math.abs(coin.z-PLAYER_Z)<.052f && Math.abs(coin.lane-x)<.40f){
                coinsCollected++;coinFlash=.28f;coins.remove(i);
            }else if(coin.z<-.15f)coins.remove(i);
        }
    }
    private void spawnWave(float z) {
        int freeLane=((lastFreeLane+1)+1+random.nextInt(2))%3-1;
        lastFreeLane=freeLane;
        // Dense from the first wave, always with a reachable free lane and a coin trail.
        int omitted=(elapsed>=8 && random.nextFloat()<.20f)?random.nextInt(2):-1;
        int index=0;
        for(int l=-1;l<=1;l++)if(l!=freeLane){if(index!=omitted)obstacles.add(new Obstacle(l,random.nextInt(3),z));index++;}
        for(int i=0;i<3;i++)coins.add(new Coin(freeLane,z+i*.08f));
    }
}

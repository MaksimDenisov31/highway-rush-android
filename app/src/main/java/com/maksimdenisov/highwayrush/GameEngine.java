package com.maksimdenisov.highwayrush;

import java.util.ArrayList;
import java.util.Random;

/** Platform-independent simulation. Coordinates: lane -1..1, depth 1 (far) to 0 (near). */
public final class GameEngine {
    public enum State { READY, RUNNING, PAUSED, CRASHED }
    public static final float PLAYER_Z = .10f;
    public static final float INITIAL_SPEED=70, MAX_SPEED=230;
    public static final class Obstacle {
        public final int lane, kind;
        public float z;
        public Obstacle(int lane, int kind, float z) { this.lane=lane; this.kind=kind; this.z=z; }
    }
    public final ArrayList<Obstacle> obstacles = new ArrayList<>(16);
    public State state = State.READY;
    public float x, distance, elapsed, scroll;
    public int targetLane;
    private float spawnTimer;
    private final Random random;
    public GameEngine() { this(new Random()); }
    public GameEngine(Random random) { this.random=random; }
    public void start() {
        obstacles.clear(); x=0; targetLane=0; distance=0; elapsed=0; scroll=0;
        spawnTimer=.8f; state=State.RUNNING;
    }
    public void steer(int direction) {
        if (state==State.RUNNING) targetLane=Math.max(-1,Math.min(1,targetLane+Integer.signum(direction)));
    }
    public void pause() { if (state==State.RUNNING) state=State.PAUSED; }
    public void resume() { if (state==State.PAUSED) state=State.RUNNING; }
    public int score() { return (int)distance; }
    public float speed() { return Math.min(MAX_SPEED,INITIAL_SPEED+elapsed*1.5f); }
    public float roadSpeed() { return .20f*speed()/INITIAL_SPEED; }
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
        float travel=dt*roadSpeed();
        distance+=speed()/3.6f*dt; scroll+=travel;
        float dx=targetLane-x;
        x+=Math.signum(dx)*Math.min(Math.abs(dx),dt*6.5f);
        spawnTimer-=dt;
        if (spawnTimer<=0) {
            spawnWave();
            spawnTimer+=Math.max(1.05f,1.8f-elapsed*.008f);
        }
        for (int i=obstacles.size()-1;i>=0;i--) {
            Obstacle o=obstacles.get(i); o.z-=travel;
            // Both the car and obstacle have depth and width. A gap is never a full lane wide.
            if (Math.abs(o.z-PLAYER_Z)<.047f && Math.abs(o.lane-x)<.59f) state=State.CRASHED;
            if (o.z<-.15f) obstacles.remove(i);
        }
    }
    private void spawnWave() {
        int freeLane=random.nextInt(3)-1;
        // No temporary collection/boxing during spawning; retain the same random sequence as 1.0.0.
        int omitted=(elapsed<12 || random.nextFloat()<.40f)?random.nextInt(2):-1;
        int index=0;
        for(int l=-1;l<=1;l++)if(l!=freeLane){if(index!=omitted)obstacles.add(new Obstacle(l,random.nextInt(3),1f));index++;}
    }
}

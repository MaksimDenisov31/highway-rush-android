package com.maksimdenisov.highwayrush;

import android.content.Context;
import android.graphics.*;
import android.view.Choreographer;
import android.view.View;

/** Original vector scenery, rendered directly on the Android hardware canvas. */
public final class RoadView extends View implements Choreographer.FrameCallback {
    final GameEngine game;
    private final Paint p=new Paint(3);
    private final Path path=new Path();
    private final RectF rect=new RectF();
    private boolean active;
    private long previous;
    private float h, horizon, bottom, visualTime;
    private Shader sky;
    Runnable onTick;
    RoadView(Context context, GameEngine game) { super(context); this.game=game; setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    void startFrames() { if(active)return; active=true;previous=0;Choreographer.getInstance().postFrameCallback(this); }
    void stopFrames() { active=false;previous=0;Choreographer.getInstance().removeFrameCallback(this); }
    @Override public void doFrame(long now) {
        if(!active)return;
        float dt=previous==0?0:Math.min(.05f,(now-previous)/1_000_000_000f);previous=now;
        game.update(dt);visualTime+=dt;
        if(onTick!=null)onTick.run();
        invalidate();Choreographer.getInstance().postFrameCallback(this);
    }
    @Override protected void onSizeChanged(int w,int height,int oldw,int oldh) {
        h=height*420f/w;horizon=h*.29f;bottom=h*.94f;
        sky=new LinearGradient(0,0,0,horizon,new int[]{0xff111c35,0xff463d60,0xffe6a183},null,Shader.TileMode.CLAMP);
    }
    private float y(float z) { return horizon+(bottom-horizon)*(1-z)*(1-z); }
    private float half(float z) { return 12+212*(1-z); }
    private float lane(float l,float z) { return 210+l*half(z)*2/3; }
    private void color(int c){p.setColor(c);p.setShader(null);p.setStyle(Paint.Style.FILL);}
    private void box(Canvas c,float x,float y,float w,float h,float r,int col){color(col);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,r,r,p);}
    private void poly(Canvas c,int col,float... coords){color(col);path.reset();path.moveTo(coords[0],coords[1]);for(int i=2;i<coords.length;i+=2)path.lineTo(coords[i],coords[i+1]);path.close();c.drawPath(path,p);}
    @Override protected void onDraw(Canvas c) {
        c.save();c.scale(getWidth()/420f,getWidth()/420f);
        p.setShader(sky);c.drawRect(0,0,420,h,p);p.setShader(null);
        color(0xffffd6a4);c.drawCircle(288,horizon-42,31,p);
        for(int i=0;i<5;i++) box(c,250,horizon-35+i*10,78,2+i,0,0xffb67d7c);
        poly(c,0xff5d566d,0,horizon,0,horizon-17,52,horizon-58,98,horizon-28,155,horizon-77,214,horizon-23,264,horizon-37,325,horizon-17,382,horizon-55,420,horizon-27,420,horizon+10);
        poly(c,0xff333d54,0,horizon+20,0,horizon-9,43,horizon-30,102,horizon-4,164,horizon-40,235,horizon-7,304,horizon-22,375,horizon-3,420,horizon-20,420,horizon+20);
        // Distant city, deterministic geometry with warm window lights.
        for(int i=0;i<23;i++) {
            float bx=i*21-20, bh=10+(i*19%39);
            box(c,bx,horizon-bh,15,bh+8,1,0xff263347);
            for(int j=0;j<3;j++) if((i+j)%3!=0)box(c,bx+4,horizon-bh+5+j*8,3,2,0,0xffbda18b);
        }
        box(c,0,horizon,420,h,0,0xff243c44);
        poly(c,0xff34444d,198,horizon,222,horizon,448,bottom,-28,bottom);
        poly(c,0xff25303e,201,horizon,219,horizon,422,bottom,-2,bottom);
        float scroll=game.scroll;
        // Depth strips and markings approach the camera continuously.
        for(int i=0;i<30;i++) {
            float z=(i/30f-scroll% (1f/30)+1)%1f;
            float z2=Math.min(1,z+.016f), yy=y(z), yy2=y(z2), hw=half(z),hw2=half(z2);
            poly(c,i%2==0?0xffe1b990:0xff485c67,210-hw-5,yy,210-hw2-3,yy2,210-hw2,yy2,210-hw,yy);
            poly(c,i%2==0?0xffe1b990:0xff485c67,210+hw,yy,210+hw2,yy2,210+hw2+3,yy2,210+hw+5,yy);
        }
        for(int i=0;i<16;i++) {
            float z=(i/16f-scroll%(1f/16)+1)%1f,z2=Math.min(1,z+.027f);
            for(int side=-1;side<=1;side+=2){
                float a=210+side*half(z)/3,b=210+side*half(z2)/3;
                poly(c,0xffb7c3c4,a-1.6f*(1-z),y(z),b-.6f,y(z2),b+.6f,y(z2),a+1.6f*(1-z),y(z));
            }
        }
        // Guardrails and regularly spaced roadside lamps.
        for(int side=-1;side<=1;side+=2) {
            poly(c,0xff8198a0,210+side*16,horizon+3,210+side*249,bottom-13,210+side*249,bottom-6,210+side*16,horizon+5);
            for(int i=7;i>=0;i--) {
                float z=(i/8f-scroll%(1f/8)+1)%1f,s=1-z,xx=210+side*(half(z)+30*s),yy=y(z),lh=105*s;
                box(c,xx,yy-lh,2.5f*s,lh,1,0xff93a4ae);
                box(c,xx-(side==1?23*s:0),yy-lh,25*s,2.5f*s,1,0xffaeb9bd);
                box(c,xx-(side==1?23*s:-17*s),yy-lh+3*s,7*s,3*s,1,0xffffdda1);
            }
        }
        for(int i=game.obstacles.size()-1;i>=0;i--) {
            GameEngine.Obstacle o=game.obstacles.get(i);if(o.z<-.1f)continue;
            float s=(1-o.z)*1.12f;
            if(o.kind==0) car(c,lane(o.lane,o.z),y(o.z),s,0xffe6c36b,false);
            else if(o.kind==1) barrier(c,lane(o.lane,o.z),y(o.z),s);
            else car(c,lane(o.lane,o.z),y(o.z),s,0xff79a7b3,false);
        }
        float playerY=y(GameEngine.PLAYER_Z);
        float bob=game.state==GameEngine.State.RUNNING?(float)Math.sin(visualTime*21)*.55f:0;
        c.save();float px=lane(game.x,GameEngine.PLAYER_Z);
        c.rotate((game.targetLane-game.x)*-7,px,playerY);
        car(c,px,playerY+bob,1.08f,0xffff603d,true);c.restore();
        // Gentle darkening under HUD and controls, leaving road centre clear.
        p.setShader(new LinearGradient(0,0,0,145,0xb5101927,0x00101927,Shader.TileMode.CLAMP));c.drawRect(0,0,420,145,p);
        p.setShader(new LinearGradient(0,h-160,0,h,0x00101927,0xff101927,Shader.TileMode.CLAMP));c.drawRect(0,h-160,420,h,p);p.setShader(null);
        c.restore();
    }
    private void car(Canvas c,float x,float y,float s,int body,boolean player) {
        c.save();c.translate(x,y);c.scale(s,s);
        color(0x65070f1b);c.drawOval(-33,0,33,12,p);
        box(c,-31,-45,8,36,3,0xff101621);box(c,23,-45,8,36,3,0xff101621);
        poly(c,0xff121e2c,-29,0,-28,-39,-18,-73,18,-73,28,-39,29,0);
        poly(c,body,-27,-3,-26,-39,-17,-70,17,-70,26,-39,27,-3);
        box(c,-24,-23,48,20,5,body);
        poly(c,0xffa3c4cb,-19,-44,-13,-63,13,-63,19,-44);
        poly(c,0xff263e53,-18,-43,-15,-24,15,-24,18,-43);
        poly(c,0xff537082,-14,-40,-12,-28,12,-28,14,-40);
        box(c,-26,-16,11,5,2,0xffff554c);box(c,15,-16,11,5,2,0xffff554c);
        box(c,-13,-8,26,4,1,0xff202d3b);box(c,-5,-9,10,3,1,0xffe2e4dc);
        box(c,-17,-69,9,3,1,0xffffe8be);box(c,8,-69,9,3,1,0xffffe8be);
        poly(c,0x35ffffff,-23,-39,-16,-67,-12,-67,-17,-39);
        if(player){box(c,-30,-24,60,3,1,0xff2b3541);box(c,-27,-26,5,7,1,0xff151f2c);box(c,22,-26,5,7,1,0xff151f2c);}
        c.restore();
    }
    private void barrier(Canvas c,float x,float y,float s) {
        c.save();c.translate(x,y);c.scale(s,s);
        color(0x6006101b);c.drawOval(-40,-1,40,9,p);
        box(c,-30,-34,5,37,1,0xff9faeb4);box(c,25,-34,5,37,1,0xff9faeb4);
        box(c,-38,-39,76,27,3,0xffff9a48);
        for(int i=0;i<4;i++){float a=-35+i*19;poly(c,0xffffefc9,a,-39,a+10,-39,a-2,-12,a-12,-12);}
        box(c,-37,-41,74,3,1,0xfff5c99d);c.restore();
    }
}

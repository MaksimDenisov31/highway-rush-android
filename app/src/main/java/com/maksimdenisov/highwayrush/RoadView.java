package com.maksimdenisov.highwayrush;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.*;
import android.view.Choreographer;
import android.view.View;

/** Cached scenery and sprites; the steady-state draw path creates no Java objects. */
public final class RoadView extends View implements Choreographer.FrameCallback {
    final GameEngine game;
    private final Paint p=new Paint(3);
    private final Path path=new Path(), lightMarks=new Path(), darkMarks=new Path(), laneMarks=new Path(), roadClip=new Path();
    private final RectF rect=new RectF();
    private final Rect[] spriteSources={new Rect(),new Rect(),new Rect(),new Rect(),new Rect()};
    private Bitmap scenery,atlas;
    private boolean foreground,scheduled,heatLimited,lowDetail;
    private final boolean lowMemory;
    private long previous,lastDraw,qualityStart;
    private int qualityFrames,lateFrames;
    private float h,horizon,bottom,visualTime,targetRate=60;
    private Shader sky,topShade,bottomShade;
    Runnable onTick;
    RoadView(Context context,GameEngine game) {
        super(context);this.game=game;
        lowMemory=context.getSystemService(ActivityManager.class).isLowRamDevice();lowDetail=lowMemory;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void startFrames(){foreground=true;syncFrames();}
    void stopFrames(){foreground=false;cancelFrame();}
    void syncFrames(){
        if(foreground && game.state==GameEngine.State.RUNNING){
            if(!scheduled){previous=0;lastDraw=0;qualityStart=0;qualityFrames=lateFrames=0;schedule();}
        }else{cancelFrame();invalidate();}
    }
    private void schedule(){scheduled=true;Choreographer.getInstance().postFrameCallback(this);}
    private void cancelFrame(){Choreographer.getInstance().removeFrameCallback(this);scheduled=false;previous=lastDraw=0;}
    void setTargetRate(float hz,boolean hot){
        if(Math.abs(targetRate-hz)>.01f){targetRate=hz;lastDraw=0;qualityStart=0;qualityFrames=lateFrames=0;}
        heatLimited=hot;
    }
    @Override public void doFrame(long now){
        // Keep scheduled true while running: state callbacks must not enqueue another frame.
        if(!foreground || game.state!=GameEngine.State.RUNNING){scheduled=false;return;}
        if(FramePolicy.shouldDraw(now,lastDraw,targetRate)){
            float dt=previous==0?0:Math.min(.25f,(now-previous)/1_000_000_000f);
            if(previous!=0 && !lowDetail){
                qualityFrames++;if(dt>1.6f/Math.max(30,targetRate))lateFrames++;
                if(qualityStart==0)qualityStart=now;
                if(now-qualityStart>3_000_000_000L){
                    // Shed decoration once per session, with hysteresis; leave gameplay and resolution intact.
                    if(lateFrames>qualityFrames*.2f)lowDetail=true;
                    qualityStart=now;qualityFrames=lateFrames=0;
                }
            }
            previous=lastDraw=now;game.update(dt);visualTime+=dt;
            if(onTick!=null)onTick.run();invalidate();
        }
        if(foreground && game.state==GameEngine.State.RUNNING)schedule();else scheduled=false;
    }
    @Override protected void onSizeChanged(int w,int height,int oldw,int oldh){
        if(w<=0||height<=0)return;
        h=height*420f/w;horizon=h*.29f;bottom=h*.94f;
        float roadEnd=RoadProjection.halfAt((h-horizon)/(bottom-horizon));
        roadClip.rewind();quad(roadClip,201,horizon,219,horizon,210+roadEnd,h,210-roadEnd,h);
        sky=new LinearGradient(0,0,0,horizon,new int[]{0xff111c35,0xff463d60,0xffe6a183},null,Shader.TileMode.CLAMP);
        topShade=new LinearGradient(0,0,0,145,0xb5101927,0x00101927,Shader.TileMode.CLAMP);
        bottomShade=new LinearGradient(0,h-160,0,h,0x00101927,0xff101927,Shader.TileMode.CLAMP);
        // Bound memory independently of a flagship's native resolution/aspect ratio.
        int bw=Math.min(w,lowMemory?480:720);
        float cap=lowMemory?600_000f:1_200_000f;
        bw=Math.min(bw,(int)Math.sqrt(cap*w/height));
        // Let RenderThread retire the prior bitmap rather than recycling an in-flight texture.
        scenery=Bitmap.createBitmap(Math.max(1,bw),Math.max(1,Math.round(height*(float)bw/w)),Bitmap.Config.ARGB_8888);
        Canvas cache=new Canvas(scenery);cache.scale(bw/420f,bw/420f);drawScenery(cache);scenery.prepareToDraw();
        if(atlas==null){
            int scale=lowMemory?2:3;atlas=Bitmap.createBitmap(96*scale*5,104*scale,Bitmap.Config.ARGB_8888);
            Canvas a=new Canvas(atlas);a.scale(scale,scale);
            for(int i=0;i<5;i++){
                a.save();a.translate(i*96+48,86);
                if(i==4)coin(a);else if(i==3)barrier(a,0,0,1);else car(a,0,0,1,i==0?0xffff603d:i==1?0xffe6c36b:0xff79a7b3,i==0);
                a.restore();spriteSources[i].set(i*96*scale,0,(i+1)*96*scale,104*scale);
            }
            atlas.prepareToDraw();
        }
    }
    private float y(float z){return RoadProjection.y(z,horizon,bottom-horizon);}
    private float half(float z){return RoadProjection.half(z);}
    private float lane(float l,float z){return RoadProjection.lane(l,z);}
    private void color(int c){p.setColor(c);p.setShader(null);p.setStyle(Paint.Style.FILL);}
    private void box(Canvas c,float x,float y,float w,float h,float r,int col){color(col);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,r,r,p);}
    // Used only while creating/resizing caches, never on a running frame.
    private void poly(Canvas c,int col,float... coords){color(col);path.rewind();path.moveTo(coords[0],coords[1]);for(int i=2;i<coords.length;i+=2)path.lineTo(coords[i],coords[i+1]);path.close();c.drawPath(path,p);}
    private void quad(Path dest,float ax,float ay,float bx,float by,float cx,float cy,float dx,float dy){
        dest.moveTo(ax,ay);dest.lineTo(bx,by);dest.lineTo(cx,cy);dest.lineTo(dx,dy);dest.close();
    }
    private void drawScenery(Canvas c){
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
        float end=RoadProjection.halfAt((h-horizon)/(bottom-horizon));
        poly(c,0xff34444d,210-9*1.12f,horizon,210+9*1.12f,horizon,210+end*1.12f,h,210-end*1.12f,h);
        color(0xff25303e);c.drawPath(roadClip,p);
        for(int side=-1;side<=1;side+=2)
            poly(c,0xff8198a0,210+side*9*1.08f,horizon,210+side*end*1.08f,h,210+side*end*1.09f,h,210+side*9*1.09f,horizon);
    }
    @Override protected void onDraw(Canvas c){
        if(scenery==null)return;
        rect.set(0,0,getWidth(),getHeight());color(0xffffffff);c.drawBitmap(scenery,null,rect,p);
        c.save();c.scale(getWidth()/420f,getWidth()/420f);
        boolean lite=lowDetail||heatLimited;
        lightMarks.rewind();darkMarks.rewind();laneMarks.rewind();
        float scroll=game.scroll;
        // One path per paint instead of a separate draw call for every marking.
        int edges=lite?20:30;
        for(int i=0;i<edges;i++){
            float z=RoadProjection.phase(scroll,i,edges),z2=Math.min(1,z+.48f/edges);
            float yy=y(z),yy2=y(z2),hw=half(z),hw2=half(z2);
            Path marks=i%2==0?lightMarks:darkMarks;
            quad(marks,210-hw*1.035f,yy,210-hw2*1.035f,yy2,210-hw2,yy2,210-hw,yy);
            quad(marks,210+hw,yy,210+hw2,yy2,210+hw2*1.035f,yy2,210+hw*1.035f,yy);
        }
        int dashes=lite?12:16;
        for(int i=0;i<dashes;i++){
            float z=RoadProjection.phase(scroll,i,dashes),z2=Math.min(1,z+.43f/dashes);
            for(int side=-1;side<=1;side+=2){
                float a=210+side*half(z)/3,b=210+side*half(z2)/3;
                float wa=.007f*half(z),wb=.007f*half(z2);
                quad(laneMarks,a-wa,y(z),b-wb,y(z2),b+wb,y(z2),a+wa,y(z));
            }
        }
        color(0xffe1b990);c.drawPath(lightMarks,p);color(0xff485c67);c.drawPath(darkMarks,p);color(0xffb7c3c4);c.drawPath(laneMarks,p);
        int lamps=lite?4:8;
        for(int side=-1;side<=1;side+=2)for(int i=lamps-1;i>=0;i--){
            float z=RoadProjection.phase(scroll,i,lamps),s=RoadProjection.depth(z),xx=RoadProjection.x(side*1.16f,z),yy=y(z),lh=105*s;
            box(c,xx,yy-lh,2.5f*s,lh,1,0xff93a4ae);
            box(c,xx-(side==1?23*s:0),yy-lh,25*s,2.5f*s,1,0xffaeb9bd);
            box(c,xx-(side==1?23*s:-17*s),yy-lh+3*s,7*s,3*s,1,0xffffdda1);
        }
        color(0xffffffff);
        c.save();c.clipPath(roadClip);
        int oi=game.obstacles.size()-1,ci=game.coins.size()-1;
        while(oi>=0 || ci>=0){
            if(ci>=0 && (oi<0 || game.coins.get(ci).z>game.obstacles.get(oi).z)){
                GameEngine.Coin coin=game.coins.get(ci--);if(coin.z<-.1f || coin.z>1)continue;
                sprite(c,4,lane(coin.lane,coin.z),y(coin.z),RoadProjection.carScale(coin.z,bottom-horizon));
            }else{
                GameEngine.Obstacle o=game.obstacles.get(oi--);if(o.z<-.1f || o.z>1)continue;
                float scale=o.kind==1?RoadProjection.spriteScale(o.z,bottom-horizon):RoadProjection.carScale(o.z,bottom-horizon);
                sprite(c,o.kind==0?1:o.kind==1?3:2,lane(o.lane,o.z),y(o.z),scale);
            }
        }
        float playerY=y(GameEngine.PLAYER_Z),px=lane(game.x,GameEngine.PLAYER_Z);
        float bob=game.state==GameEngine.State.RUNNING?(float)Math.sin(visualTime*21)*.55f:0;
        c.save();c.rotate((game.targetLane-game.x)*-7,px,playerY);sprite(c,0,px,playerY+bob,RoadProjection.carScale(GameEngine.PLAYER_Z,bottom-horizon));c.restore();
        if(game.coinFlash>0){
            color(0xffffd66b);p.setAlpha((int)(255*game.coinFlash/.28f));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(20);
            c.drawText("+25",px,playerY-112-(.28f-game.coinFlash)*50,p);p.setAlpha(255);p.setTextAlign(Paint.Align.LEFT);
        }
        c.restore();
        p.setShader(topShade);c.drawRect(0,0,420,145,p);
        p.setShader(bottomShade);c.drawRect(0,h-160,420,h,p);p.setShader(null);c.restore();
    }
    @Override public boolean isOpaque(){return true;}
    private void sprite(Canvas c,int index,float x,float y,float s){
        rect.set(x-48*s,y-86*s,x+48*s,y+18*s);c.drawBitmap(atlas,spriteSources[index],rect,p);
    }
    private void coin(Canvas c){
        color(0x45071019);c.drawOval(-13,0,13,6,p);
        color(0xffc48a24);c.drawOval(-15,-37,15,-5,p);
        color(0xffffce4d);c.drawOval(-13,-37,13,-8,p);
        color(0xffffed9b);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);c.drawOval(-9,-33,9,-12,p);p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);p.setTextSize(12);c.drawText("25",0,-18,p);p.setTextAlign(Paint.Align.LEFT);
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

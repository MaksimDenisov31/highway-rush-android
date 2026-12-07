package com.maksimdenisov.highwayrush;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.graphics.Bitmap;
import java.lang.reflect.*;
import java.io.*;

/** Real button/multi-touch, coin and high-score checks in a separate signed test APK. */
public final class GameplayProbe extends Instrumentation {
    private Activity activity;
    private GameEngine game;
    private RoadView road;
    private int checks;
    private long downTime;
    private File directory;
    private static Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    private void main(Runnable task){Throwable[] error={null};runOnMainSync(()->{try{task.run();}catch(Throwable t){error[0]=t;}});if(error[0]!=null)throw new AssertionError(error[0]);}
    private View find(View view,String label){
        if(view instanceof TextView && label.equals(((TextView)view).getText().toString()))return view;
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){View v=find(group.getChildAt(i),label);if(v!=null)return v;}}
        return null;
    }
    private void click(String label){main(()->{View v=find(activity.getWindow().getDecorView(),label);check(v!=null,"button "+label);v.performClick();});}
    private float[] center(String label){float[] result=new float[2];main(()->{View v=find(activity.getWindow().getDecorView(),label);int[] location=new int[2];v.getLocationOnScreen(location);result[0]=location[0]+v.getWidth()/2f;result[1]=location[1]+v.getHeight()/2f;});return result;}
    private void touch(int action,float[] first,float[] second){
        int count=second==null?1:2;long now=SystemClock.uptimeMillis();if(action==MotionEvent.ACTION_DOWN)downTime=now;
        MotionEvent.PointerProperties[] properties=new MotionEvent.PointerProperties[count];MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[count];
        for(int i=0;i<count;i++){properties[i]=new MotionEvent.PointerProperties();properties[i].id=i;properties[i].toolType=MotionEvent.TOOL_TYPE_FINGER;coords[i]=new MotionEvent.PointerCoords();float[] point=i==0?first:second;coords[i].x=point[0];coords[i].y=point[1];coords[i].pressure=1;coords[i].size=1;}
        MotionEvent event=MotionEvent.obtain(downTime,now,action,count,properties,coords,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        check(getUiAutomation().injectInputEvent(event,true),"touch injection");event.recycle();
    }
    private void capture(String name)throws Exception{
        Thread.sleep(200);Bitmap shot=getUiAutomation().takeScreenshot();check(shot!=null,"screenshot "+name);
        try(FileOutputStream stream=new FileOutputStream(new File(directory,name))){shot.compress(Bitmap.CompressFormat.PNG,100,stream);}shot.recycle();
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            getUiAutomation();
            activity=startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(getTargetContext().getPackageName(),getTargetContext().getPackageName()+".MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            game=(GameEngine)field(activity,"game");road=(RoadView)field(activity,"road");
            directory=new File(getTargetContext().getExternalFilesDir(null),"gameplay-1.3.0");directory.mkdirs();
            capture("01-menu.png");click("Поехали");Thread.sleep(150);check(game.speed()>=50&&game.speed()<55,"starts near 50 km/h");
            capture("02-road-and-coins.png");
            Field velocity=GameEngine.class.getDeclaredField("currentSpeed");velocity.setAccessible(true);
            Runnable refresh=road.onTick;
            main(()->{game.obstacles.clear();game.coins.clear();game.x=game.targetLane=0;game.coins.add(new GameEngine.Coin(0,.14f));
                try{velocity.setFloat(game,140);}catch(Exception e){throw new AssertionError(e);}
                road.onTick=()->{game.obstacles.clear();refresh.run();};
            });
            Thread.sleep(250);check(game.coinsCollected>=1&&game.bonusScore()>=25,"coin collected by actual simulation");
            check(game.score()==(int)game.distance+game.bonusScore(),"bonus included in total score");capture("03-coin-bonus.png");
            float[] brake=center("Тормоз"),right=center("ВПРАВО");float before=game.speed();
            touch(MotionEvent.ACTION_DOWN,brake,null);Thread.sleep(100);check(game.isBraking(),"brake held");
            touch(MotionEvent.ACTION_POINTER_DOWN|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),brake,right);
            touch(MotionEvent.ACTION_POINTER_UP|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),brake,right);
            Thread.sleep(250);check(game.targetLane==1&&game.x>.8f,"steer while holding brake");check(game.isBraking(),"steering finger release does not release brake");
            Thread.sleep(500);check(game.speed()<before-45,"held brake lowers real speed");capture("04-braking.png");
            touch(MotionEvent.ACTION_UP,brake,null);check(!game.isBraking(),"brake releases");float reduced=game.speed();Thread.sleep(500);check(game.speed()>reduced,"acceleration resumes after release");
            float beforeTap=game.speed();click("Тормоз");float tapped=game.speed();check(Math.abs(tapped-Math.max(50,beforeTap-15))<1,"accessible brake click reduces speed with 50 km/h floor");
            main(()->{game.pause();refresh.run();});check(!game.isBraking(),"pause clears brake");capture("05-pause.png");
            click("Продолжить");
            int previous=getTargetContext().getSharedPreferences("highway",0).getInt("best",0);
            main(()->{road.onTick=refresh;game.distance=previous+20;game.coins.clear();game.obstacles.clear();game.obstacles.add(new GameEngine.Obstacle(game.targetLane,0,GameEngine.PLAYER_Z));});
            Thread.sleep(300);check(game.state==GameEngine.State.CRASHED,"collision still ends race");
            check(getTargetContext().getSharedPreferences("highway",0).getInt("best",0)==game.score(),"new total score saved as record");capture("06-result.png");
            click("Ехать ещё");check(game.coinsCollected==0&&game.speed()<51&&!game.isBraking(),"restart resets speed, coins and brake");
            result.putString("directory",directory.getAbsolutePath());result.putInt("checks",checks);result.putString("status","PASS");
        }catch(Throwable failure){result.putString("status","FAIL: "+failure);}
        finish("PASS".equals(result.getString("status"))?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}

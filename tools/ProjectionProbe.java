package com.maksimdenisov.highwayrush;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.graphics.Bitmap;
import java.lang.reflect.*;
import java.io.*;

/** Controlled perspective captures in the separate instrumentation APK. */
public final class ProjectionProbe extends Instrumentation {
    private static Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            getUiAutomation();
            Activity activity=startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(getTargetContext().getPackageName(),getTargetContext().getPackageName()+".MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            GameEngine game=(GameEngine)field(activity,"game");RoadView road=(RoadView)field(activity,"road");
            ViewGroup root=(ViewGroup)field(activity,"root");
            runOnMainSync(()->{
                game.start();game.pause();road.onTick.run();root.removeView((View)root.getChildAt(root.getChildCount()-1));
                game.obstacles.clear();
                for(int lane=-1;lane<=1;lane++)for(float z:new float[]{.90f,.65f,.35f})game.obstacles.add(new GameEngine.Obstacle(lane,lane==0?1:0,z));
                // Match the normal far-to-near list order after the renderer reverses the array.
                game.obstacles.sort((a,b)->Float.compare(a.z,b.z));
            });
            File dir=new File(getTargetContext().getExternalFilesDir(null),"perspective-1.2.0");dir.mkdirs();
            float[] phases={0,.035f,.09f,.18f};
            for(int i=0;i<phases.length;i++){
                final float phase=phases[i];runOnMainSync(()->{game.scroll=phase;road.invalidate();});Thread.sleep(300);
                Bitmap shot=getUiAutomation().takeScreenshot();
                if(shot==null)throw new AssertionError("Screenshot unavailable");
                try(FileOutputStream stream=new FileOutputStream(new File(dir,"perspective-"+i+".png"))){shot.compress(Bitmap.CompressFormat.PNG,100,stream);}shot.recycle();
            }
            result.putString("directory",dir.getAbsolutePath());result.putString("status","PASS");
        }catch(Throwable failure){result.putString("status","FAIL: "+failure);}
        finish("PASS".equals(result.getString("status"))?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}

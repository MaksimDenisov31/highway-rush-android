package com.maksimdenisov.highwayrush;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;
import java.io.*;

/** Hardware-policy integration checks in a disposable emulator, not part of the game APK. */
public final class DisplayProbe extends Instrumentation {
    private Activity activity;
    private GameEngine game;
    private RoadView road;
    private Runnable refresh;
    private int checks;
    private float maximum;
    private int step;
    private void onMain(Runnable task){
        Throwable[] error={null};
        super.runOnMainSync(()->{try{task.run();}catch(Throwable t){error[0]=t;}});
        if(error[0]!=null)throw new AssertionError(error[0]);
    }
    private void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    private static Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private View find(View view,String label){
        if(view instanceof TextView && label.equals(((TextView)view).getText().toString()))return view;
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){View v=find(group.getChildAt(i),label);if(v!=null)return v;}}
        return null;
    }
    private void click(String label){onMain(()->{View v=find(activity.getWindow().getDecorView(),label);if(v==null)throw new AssertionError("Missing button "+label);v.performClick();});}
    private void rate(float expected)throws Exception {
        Thread.sleep(500);
        Bundle snapshot=new Bundle();snapshot.putInt("step",++step);snapshot.putFloat("expected",expected);
        onMain(()->{snapshot.putFloat("window",activity.getWindow().getAttributes().preferredRefreshRate);snapshot.putString("game",game.state.toString());snapshot.putBoolean("focus",activity.hasWindowFocus());});
        sendStatus(0,snapshot);
        onMain(()->{
            check(Math.abs(activity.getWindow().getAttributes().preferredRefreshRate-expected)<.1f,"window vote "+expected);
            if(Build.VERSION.SDK_INT>=35)check(Math.abs(road.getRequestedFrameRate()-expected)<.1f,"animated View vote "+expected);
        });
    }
    private void restoreForeground()throws Exception{
        // Emulator power/display transitions can briefly revoke focus; the app must pause in that case.
        shell("input keyevent KEYCODE_WAKEUP");shell("wm dismiss-keyguard");
        for(int i=0;i<20;i++){
            boolean[] focused={false};onMain(()->focused[0]=activity.hasWindowFocus());
            if(focused[0]){if(game.state==GameEngine.State.PAUSED)click("Продолжить");return;}
            Thread.sleep(100);
        }
        throw new AssertionError("Window focus not restored after power transition; Activity destroyed="+activity.isDestroyed());
    }
    private String shell(String command)throws Exception{
        try(ParcelFileDescriptor fd=getUiAutomation().executeShellCommand(command);InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
            ByteArrayOutputStream output=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int read;
            while((read=in.read(buffer))!=-1)output.write(buffer,0,read);
            return output.toString("UTF-8");
        }
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try {
            getUiAutomation();
            getTargetContext().getSharedPreferences("highway",0).edit().putBoolean("economy",false).commit();
            activity=startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(getTargetContext().getPackageName(),getTargetContext().getPackageName()+".MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            game=(GameEngine)field(activity,"game");road=(RoadView)field(activity,"road");refresh=road.onTick;
            rate(0);
            maximum=(float)field(field(activity,"displayController"),"maximum");result.putFloat("supported_maximum",maximum);
            check(maximum>=119,"120 Hz virtual display configured");
            check(getTargetContext().getSharedPreferences("highway",0).getInt("best",0)>=173,"record preserved across upgrade");
            click("Плавность: максимум · авто");
            check(getTargetContext().getSharedPreferences("highway",0).getBoolean("economy",false),"economy selection saved");
            onMain(()->{
                road.onTick=()->{if(game.state==GameEngine.State.CRASHED)game.state=GameEngine.State.RUNNING;refresh.run();};
            });
            click("Поехали");rate(60);
            onMain(()->{game.pause();refresh.run();});rate(0);
            check(!(boolean)field(road,"scheduled"),"no scheduled loop on pause");
            click("Плавность: 60 FPS · экономия");click("Продолжить");rate(maximum);
            check(!getTargetContext().getSharedPreferences("highway",0).getBoolean("economy",true),"maximum selection saved");
            shell("dumpsys battery unplug");shell("cmd power set-mode 1");restoreForeground();rate(60);
            shell("cmd power set-mode 0");restoreForeground();rate(maximum);
            shell("cmd thermalservice override-status 3");restoreForeground();rate(60);
            check((boolean)field(road,"heatLimited"),"thermal load reduces decoration");
            shell("cmd thermalservice override-status 4");restoreForeground();rate(30);
            shell("cmd thermalservice override-status 0");restoreForeground();rate(maximum);
            shell("input keyevent KEYCODE_HOME");rate(0);
            check(game.state==GameEngine.State.PAUSED,"background auto-pause");
            check(!(boolean)field(road,"scheduled"),"no scheduled loop in background");
            check(!(boolean)field(field(activity,"displayController"),"listening"),"background listeners detached");
            result.putString("status","PASS");result.putInt("checks",checks);
        }catch(Throwable failure){result.putString("status","FAIL: "+failure);try{StringBuilder info=new StringBuilder();for(String line:shell("dumpsys window").split("\n"))if(line.contains("mCurrentFocus")||line.contains("mFocusedApp")||line.contains("mTopFocusedDisplayId"))info.append(line.trim()).append(';');result.putString("focus_info",info.toString());}catch(Exception ignored){}}
        finally{
            try{shell("cmd power set-mode 0");shell("dumpsys battery reset");shell("cmd thermalservice reset");}catch(Exception ignored){}
        }
        finish("PASS".equals(result.getString("status"))?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}

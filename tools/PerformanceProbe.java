package com.maksimdenisov.highwayrush;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.CountDownLatch;

/** Separate signed instrumentation APK. Never packaged in the distributed game. */
public final class PerformanceProbe extends Instrumentation {
    private volatile boolean recording;
    private int frames;
    private long callbacks;
    private final long[] total=new long[8192],draw=new long[8192];
    private Activity activity;
    private GameEngine game;
    private RoadView road;
    private Runnable refresh;
    private static long runtime(String name){String s=Debug.getRuntimeStat(name);return s==null?0:Long.parseLong(s);}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();HandlerThread metrics=new HandlerThread("frame-metrics");metrics.start();Handler handler=new Handler(metrics.getLooper());
        try{
            activity=startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(getTargetContext().getPackageName(),getTargetContext().getPackageName()+".MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Field g=activity.getClass().getDeclaredField("game");g.setAccessible(true);game=(GameEngine)g.get(activity);
            Field r=activity.getClass().getDeclaredField("road");r.setAccessible(true);road=(RoadView)r.get(activity);refresh=road.onTick;
            Window.OnFrameMetricsAvailableListener listener=(w,m,dropped)->{
                if(recording && frames<total.length){total[frames]=m.getMetric(FrameMetrics.TOTAL_DURATION);draw[frames]=m.getMetric(FrameMetrics.DRAW_DURATION);frames++;}
            };
            runOnMainSync(()->{
                activity.getWindow().addOnFrameMetricsAvailableListener(listener,handler);
                game.start();
                for(int i=0;i<4000;i++){game.obstacles.clear();game.coins.clear();game.state=GameEngine.State.RUNNING;game.update(1f/120);}
                game.elapsed=80;
                // Sustained worst-speed traffic and steering; bypass crashes only inside this separate test harness.
                road.onTick=()->{if(recording)callbacks++;if(game.state==GameEngine.State.CRASHED)game.state=GameEngine.State.RUNNING;game.targetLane=((int)game.elapsed/2)%3-1;refresh.run();};
                refresh.run();
            });
            Thread.sleep(3000);
            runOnMainSync(()->{
                result.putFloat("active_window_rate",activity.getWindow().getAttributes().preferredRefreshRate);
                if(Build.VERSION.SDK_INT>=35)result.putFloat("active_view_rate",road.getRequestedFrameRate());
                result.putFloat("actual_display_rate",road.getDisplay().getRefreshRate());
            });
            long allocations=runtime("art.gc.bytes-allocated"),gc=runtime("art.gc.gc-count"),start=SystemClock.elapsedRealtime();
            recording=true;Thread.sleep(10000);recording=false;
            result.putLong("sample_ms",SystemClock.elapsedRealtime()-start);
            result.putLong("allocated_bytes",runtime("art.gc.bytes-allocated")-allocations);
            result.putLong("gc_count",runtime("art.gc.gc-count")-gc);
            CountDownLatch drained=new CountDownLatch(1);handler.post(drained::countDown);drained.await();
            result.putInt("frames",frames);
            result.putLong("simulation_callbacks",callbacks);
            Arrays.sort(total,0,frames);Arrays.sort(draw,0,frames);
            if(frames>0){
                result.putDouble("total_p50_ms",total[frames/2]/1e6);result.putDouble("total_p95_ms",total[(int)(frames*.95)]/1e6);result.putDouble("total_p99_ms",total[(int)(frames*.99)]/1e6);
                result.putDouble("draw_p50_ms",draw[frames/2]/1e6);result.putDouble("draw_p95_ms",draw[(int)(frames*.95)]/1e6);
            }
            runOnMainSync(()->{
                game.pause();road.onTick=refresh;refresh.run();
                if(Build.VERSION.SDK_INT>=35)result.putFloat("paused_view_rate",road.getRequestedFrameRate());
                result.putFloat("paused_window_rate",activity.getWindow().getAttributes().preferredRefreshRate);
            });
            // Count idle rendering after ripple/card creation has settled.
            Thread.sleep(1000);int before=frames;recording=true;Thread.sleep(2000);recording=false;
            result.putInt("paused_frames",frames-before);
            runOnMainSync(()->activity.getWindow().removeOnFrameMetricsAvailableListener(listener));
            result.putString("version",getTargetContext().getPackageManager().getPackageInfo(getTargetContext().getPackageName(),0).versionName);
            result.putString("status","PASS");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){result.putString("status","FAIL: "+failure);finish(Activity.RESULT_CANCELED,result);}
        finally{metrics.quitSafely();}
    }
}

package com.maksimdenisov.highwayrush;

import android.content.*;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.view.*;

/** Display hints are changed only on state/policy changes, never once per frame. */
final class DisplayController implements DisplayManager.DisplayListener {
    private final Window window;
    private final RoadView road;
    private final DisplayManager displays;
    private final PowerManager power;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean listening,running,focused,economy;
    private float maximum=60;
    private int thermal;
    private ThermalWatcher thermalWatcher;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){apply();}
    };
    DisplayController(Window window,RoadView road,boolean economy) {
        this.window=window;this.road=road;this.economy=economy;
        displays=road.getContext().getSystemService(DisplayManager.class);
        power=road.getContext().getSystemService(PowerManager.class);
    }
    void resume() {
        if(listening)return;listening=true;
        displays.registerDisplayListener(this,handler);
        Context context=road.getContext();IntentFilter filter=new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        if(Build.VERSION.SDK_INT>=33)context.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);
        else context.registerReceiver(receiver,filter);
        if(Build.VERSION.SDK_INT>=29){thermalWatcher=new ThermalWatcher();thermalWatcher.start();}
        readDisplay();apply();
    }
    void pause() {
        focused=false;
        if(listening){listening=false;displays.unregisterDisplayListener(this);road.getContext().unregisterReceiver(receiver);}
        if(Build.VERSION.SDK_INT>=29 && thermalWatcher!=null){thermalWatcher.stop();thermalWatcher=null;}
        apply();
    }
    void state(boolean running,boolean focused){this.running=running;this.focused=focused;apply();}
    void economy(boolean value){economy=value;apply();}
    private void readDisplay() {
        Display display=road.getDisplay();if(display==null)return;
        Display.Mode current=display.getMode();maximum=0;
        for(Display.Mode mode:display.getSupportedModes()) {
            maximum=FramePolicy.include(maximum,current.getPhysicalWidth(),current.getPhysicalHeight(),mode.getPhysicalWidth(),mode.getPhysicalHeight(),mode.getRefreshRate());
            if(Build.VERSION.SDK_INT>=31)for(float rate:mode.getAlternativeRefreshRates())
                maximum=FramePolicy.include(maximum,current.getPhysicalWidth(),current.getPhysicalHeight(),mode.getPhysicalWidth(),mode.getPhysicalHeight(),rate);
        }
        if(maximum==0)maximum=current.getRefreshRate();
    }
    private void apply() {
        float rate=FramePolicy.request(maximum,running,listening&&focused,economy,power.isPowerSaveMode(),thermal);
        WindowManager.LayoutParams attrs=window.getAttributes();
        if(Math.abs(attrs.preferredRefreshRate-rate)>.01f){attrs.preferredRefreshRate=rate;window.setAttributes(attrs);}
        // Vote on the actual animated View; ViewGroup preferences do not propagate to children.
        if(Build.VERSION.SDK_INT>=35 && Float.compare(road.getRequestedFrameRate(),rate)!=0)road.setRequestedFrameRate(rate);
        road.setTargetRate(rate,thermal>=3);
    }
    @Override public void onDisplayChanged(int id){Display d=road.getDisplay();if(d!=null&&d.getDisplayId()==id){readDisplay();apply();}}
    @Override public void onDisplayAdded(int id){}
    @Override public void onDisplayRemoved(int id){}
    // Keep references to newer platform interfaces out of the API 26 class-loading path.
    private final class ThermalWatcher implements PowerManager.OnThermalStatusChangedListener {
        void start(){thermal=power.getCurrentThermalStatus();power.addThermalStatusListener(this);}
        void stop(){power.removeThermalStatusListener(this);}
        @Override public void onThermalStatusChanged(int value){thermal=value;apply();}
    }
}

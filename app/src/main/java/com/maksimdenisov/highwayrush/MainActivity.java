package com.maksimdenisov.highwayrush;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.*;
import android.widget.*;

public final class MainActivity extends Activity {
    private final GameEngine game=new GameEngine();
    private RoadView road;
    private FrameLayout root;
    private LinearLayout overlay,controls;
    private TextView score,bestLabel,speed;
    private Button pause,left,right,brake;
    private SharedPreferences prefs;
    private DisplayController displayController;
    private boolean economy;
    private long lastHudUpdate;
    private int best,displayedScore=-1;
    private GameEngine.State shownState;
    private final int white=0xfff5f4ed, muted=0xffa5b5c7, accent=0xffff724c;
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs=getSharedPreferences("highway",MODE_PRIVATE);best=prefs.getInt("best",0);economy=prefs.getBoolean("economy",false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root=new FrameLayout(this);setContentView(root);
        root.setSystemUiVisibility(5894);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            int top=insets.getSystemWindowInsetTop(),bottom=insets.getSystemWindowInsetBottom();
            if(android.os.Build.VERSION.SDK_INT>=28 && insets.getDisplayCutout()!=null)top=Math.max(top,insets.getDisplayCutout().getSafeInsetTop());
            v.setPadding(insets.getSystemWindowInsetLeft(),top,insets.getSystemWindowInsetRight(),bottom);return insets;
        });
        road=new RoadView(this,game);root.addView(road,new FrameLayout.LayoutParams(-1,-1));road.onTick=this::refresh;
        displayController=new DisplayController(getWindow(),road,economy);
        LinearLayout hud=new LinearLayout(this);hud.setOrientation(LinearLayout.VERTICAL);hud.setPadding(dp(23),dp(17),dp(23),0);
        TextView brand=text("HIGHWAY / RUSH",13,muted);brand.setLetterSpacing(.18f);hud.addView(brand);
        LinearLayout stats=new LinearLayout(this);stats.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout values=new LinearLayout(this);values.setOrientation(LinearLayout.VERTICAL);
        score=text("0 очк.",34,white);score.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));values.addView(score);
        bestLabel=text("РЕКОРД  "+best+" очк.",13,muted);values.addView(bestLabel);
        stats.addView(values,new LinearLayout.LayoutParams(0,-2,1));
        pause=button("II",0x70314156,white);pause.setContentDescription("Пауза");pause.setTextSize(20);
        stats.addView(pause,new LinearLayout.LayoutParams(dp(48),dp(48)));pause.setOnClickListener(v->{if(game.state==GameEngine.State.RUNNING){game.pause();refresh();}});
        hud.addView(stats);root.addView(hud,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        LinearLayout footer=new LinearLayout(this);footer.setOrientation(LinearLayout.VERTICAL);footer.setPadding(dp(22),0,dp(22),dp(22));
        speed=text("",14,muted);speed.setLines(2);speed.setGravity(Gravity.CENTER);speed.setPadding(0,0,0,dp(13));footer.addView(speed);
        controls=new LinearLayout(this);controls.setMotionEventSplittingEnabled(true);
        left=button("ВЛЕВО",0xcc293d52,white);right=button("ВПРАВО",0xcc293d52,white);brake=button("Тормоз",0xff724a2c,0xffffe0ac);
        left.setTextSize(14);right.setTextSize(14);brake.setTextSize(16);
        left.setContentDescription("Перестроиться влево");right.setContentDescription("Перестроиться вправо");
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(74),1);lp.setMargins(0,0,dp(5),0);controls.addView(left,lp);
        lp=new LinearLayout.LayoutParams(0,dp(74),1.25f);lp.setMargins(dp(5),0,dp(5),0);controls.addView(brake,lp);
        lp=new LinearLayout.LayoutParams(0,dp(74),1);lp.setMargins(dp(5),0,0,0);controls.addView(right,lp);
        left.setOnClickListener(v->steer(-1));right.setOnClickListener(v->steer(1));
        immediateTouch(left);immediateTouch(right);footer.addView(controls);
        brake.setContentDescription("Притормозить. Удерживайте для снижения скорости");
        brake.setOnClickListener(v->game.tapBrake());
        brake.setOnTouchListener((v,e)->{
            if(!v.isEnabled())return false;
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){v.setPressed(true);v.performClick();game.setBraking(true);}
            else if(e.getActionMasked()==MotionEvent.ACTION_UP || e.getActionMasked()==MotionEvent.ACTION_CANCEL){v.setPressed(false);game.setBraking(false);}
            return true;
        });
        root.addView(footer,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        refresh();
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setFontFeatureSettings("tnum");return t;}
    private GradientDrawable shape(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private Button button(String label,int color,int foreground){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(16);b.setTextColor(foreground);b.setTypeface(Typeface.create("sans-serif-medium",0));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x45ffffff),shape(color,20),null));b.setStateListAnimator(null);b.setMinHeight(0);b.setMinimumHeight(0);b.setMinWidth(0);b.setMinimumWidth(0);return b;
    }
    private void steer(int direction){game.steer(direction);}
    private void immediateTouch(Button b){
        // Act on press, not release; performClick preserves native accessibility actions.
        b.setOnTouchListener((v,e)->{
            if(!v.isEnabled())return false;
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){v.setPressed(true);v.performClick();}
            else if(e.getActionMasked()==MotionEvent.ACTION_UP || e.getActionMasked()==MotionEvent.ACTION_CANCEL)v.setPressed(false);
            return true;
        });
    }
    private void refresh(){
        boolean stateChanged=shownState!=game.state;
        long now=SystemClock.uptimeMillis();
        if(stateChanged || now-lastHudUpdate>=100){
            lastHudUpdate=now;
            if(game.score()!=displayedScore){displayedScore=game.score();score.setText(displayedScore+" очк.");}
            speed.setText((int)game.speed()+" км/ч · "+(int)game.distance+" м\nМонеты: "+game.coinsCollected+" · Бонус: +"+game.bonusScore());
        }
        if(game.state==GameEngine.State.CRASHED && game.score()>best){best=game.score();prefs.edit().putInt("best",best).apply();}
        if(stateChanged){shownState=game.state;bestLabel.setText("РЕКОРД  "+best+" очк.");showState();road.syncFrames();displayController.state(game.state==GameEngine.State.RUNNING,hasWindowFocus());}
    }
    private void showState(){
        if(overlay!=null){root.removeView(overlay);overlay=null;}
        boolean running=game.state==GameEngine.State.RUNNING;
        left.setEnabled(running);right.setEnabled(running);left.setAlpha(running?1:.45f);right.setAlpha(running?1:.45f);pause.setVisibility(running?View.VISIBLE:View.INVISIBLE);
        brake.setEnabled(running);brake.setAlpha(running?1:.45f);if(!running)brake.setPressed(false);
        if(running)return;
        overlay=new LinearLayout(this);overlay.setOrientation(LinearLayout.VERTICAL);overlay.setPadding(dp(25),dp(27),dp(25),dp(25));overlay.setGravity(Gravity.CENTER_HORIZONTAL);
        overlay.setBackground(shape(0xf219293e,26));overlay.setElevation(dp(16));
        boolean ready=game.state==GameEngine.State.READY,paused=game.state==GameEngine.State.PAUSED;
        TextView eyebrow=text(ready?"БЕСКОНЕЧНЫЙ ЗАЕЗД":paused?"МОЖНО ВЫДОХНУТЬ":"ЕЩЁ ОДНА ПОПЫТКА?",12,accent);eyebrow.setLetterSpacing(.1f);overlay.addView(eyebrow);
        TextView title=text(ready?"Твоя дорога.\nТвой рекорд.":paused?"Пауза":"Заезд окончен",30,white);title.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));title.setGravity(Gravity.CENTER);title.setPadding(0,dp(12),0,dp(12));overlay.addView(title);
        String message=ready?"Объезжай препятствия. Монеты: +25.\nУдерживай тормоз, чтобы замедлиться.\nСкорость: от 50 до 180 км/ч.":paused?"Продолжишь, когда будешь готов.\nТормоз помогает снизить скорость.":game.score()+" очков · "+(int)game.distance+" м\nМонеты: "+game.coinsCollected+" · Бонус: +"+game.bonusScore()+"\nРекорд: "+best+" очков";
        TextView desc=text(message,16,muted);desc.setGravity(Gravity.CENTER);desc.setLineSpacing(dp(5),1);overlay.addView(desc);
        Button action=button(ready?"Поехали":paused?"Продолжить":"Ехать ещё",accent,0xff172335);
        LinearLayout.LayoutParams blp=new LinearLayout.LayoutParams(-1,dp(56));blp.topMargin=dp(23);overlay.addView(action,blp);
        action.setOnClickListener(v->{if(paused)game.resume();else game.start();refresh();});
        Button smooth=button(economy?"Плавность: 60 FPS · экономия":"Плавность: максимум · авто",0xff293c53,white);smooth.setTextSize(14);
        LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(-1,dp(46));slp.topMargin=dp(12);overlay.addView(smooth,slp);
        smooth.setOnClickListener(v->{economy=!economy;prefs.edit().putBoolean("economy",economy).apply();displayController.economy(economy);smooth.setText(economy?"Плавность: 60 FPS · экономия":"Плавность: максимум · авто");});
        FrameLayout.LayoutParams card=new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels-dp(40),dp(360)),-2,Gravity.CENTER);card.bottomMargin=dp(16);root.addView(overlay,card);
        if(!ready)overlay.announceForAccessibility(paused?"Игра на паузе":"Заезд окончен. "+game.score()+" очков");
    }
    @Override protected void onResume(){super.onResume();displayController.resume();road.startFrames();}
    @Override protected void onPause(){game.pause();refresh();road.stopFrames();displayController.pause();super.onPause();}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(!focus&&road!=null){game.pause();refresh();}if(focus&&root!=null)root.setSystemUiVisibility(5894);if(displayController!=null)displayController.state(game.state==GameEngine.State.RUNNING,focus);}
    @Override public void onBackPressed(){if(game.state==GameEngine.State.RUNNING){game.pause();refresh();}else super.onBackPressed();}
    @Override public boolean onKeyDown(int key,KeyEvent event){
        if(key==KeyEvent.KEYCODE_S || key==KeyEvent.KEYCODE_DPAD_DOWN){if(event.getRepeatCount()==0)game.tapBrake();game.setBraking(true);return true;}
        if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_A){if(event.getRepeatCount()==0)steer(-1);return true;}
        if(key==KeyEvent.KEYCODE_DPAD_RIGHT||key==KeyEvent.KEYCODE_D){if(event.getRepeatCount()==0)steer(1);return true;}
        return super.onKeyDown(key,event);
    }
    @Override public boolean onKeyUp(int key,KeyEvent event){if(key==KeyEvent.KEYCODE_S || key==KeyEvent.KEYCODE_DPAD_DOWN){game.setBraking(false);return true;}return super.onKeyUp(key,event);}
}

package com.crucibleworks.earnings;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import java.io.*;
import java.nio.file.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=34, qualifiers="w411dp-h891dp-xxhdpi")
public class RenderTest {
 final String out="/workspace/admob_widget/android/screenshots";

 @Before public void setup() throws Exception {
   new File(out).mkdirs();
   try { androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(RuntimeEnvironment.getApplication()); } catch (Throwable t) {}
   String json = new String(Files.readAllBytes(Paths.get("/workspace/admob_widget/sample_response.json")));
   Context c = RuntimeEnvironment.getApplication();
   Api.prefs(c).edit().putString("json", json).putLong("fetched_at", System.currentTimeMillis()-4*60*1000).commit();
 }

 void save(View v,int width,int height,String name,int bg) throws Exception {
   v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
             View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
   v.layout(0,0,width,height);
   Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
   Canvas c=new Canvas(b);c.drawColor(bg);v.draw(c);
   try(FileOutputStream f=new FileOutputStream(new File(out,name))){b.compress(Bitmap.CompressFormat.PNG,100,f);}
 }

 void dump(View v,int depth){
   String t = v instanceof TextView ? ((TextView)v).getText()+" sz="+((TextView)v).getTextSize() : "";
   System.out.println("DUMP "+"  ".repeat(depth)+v.getClass().getSimpleName()+" "+v.getWidth()+"x"+v.getHeight()+" vis="+v.getVisibility()+" "+t);
   if(v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++) dump(((ViewGroup)v).getChildAt(i),depth+1);
 }

 void widget(String name,int size,int wdp,int hdp) throws Exception {
   Context c=RuntimeEnvironment.getApplication();
   RemoteViews rv=EarningsWidget.build(c,size,Api.cached(c));
   View v=rv.apply(c,new FrameLayout(c));
   float d=c.getResources().getDisplayMetrics().density;
   save(v,Math.round(wdp*d),Math.round(hdp*d),name,Color.rgb(30,40,60));
   dump(v,0);
 }

 @Test public void widgets() throws Exception {
   assertEquals(0, EarningsWidget.sizeClass(160,160));
   assertEquals(1, EarningsWidget.sizeClass(330,170));
   assertEquals(2, EarningsWidget.sizeClass(330,340));
   widget("widget-small.png",0,160,160);
   widget("widget-medium.png",1,340,190);
   widget("widget-large.png",2,340,380);
   assertEquals("$0.0003", Fmt.money(0.000306));
   assertEquals("$0.05", Fmt.money(0.05118));
 }

 @Test public void activity() throws Exception {
   ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
   MainActivity a = ctl.get();
   View v = a.getWindow().getDecorView();
   float d=a.getResources().getDisplayMetrics().density;
   v.measure(View.MeasureSpec.makeMeasureSpec(Math.round(411*d),View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
   save(v, Math.round(411*d), Math.min(v.getMeasuredHeight(), Math.round(1600*d)), "app-screen.png", Color.BLACK);
 }
}

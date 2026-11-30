package local.sony.home;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.net.Uri;
import android.util.Log;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.bluetooth.BluetoothAdapter;
import java.time.Instant;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.*;
import org.json.JSONObject;
import android.provider.Settings;
import android.view.*;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
 static final String[] PACKAGES={"com.google.android.youtube.tv","com.vk.tv","ru.rt.video.app.tv","com.phlox.tvwebbrowser"};
 static final String[] NAMES={"YouTube","VK Видео","RUTUBE","Браузер"};
 private HomeView home;
 private boolean resumed;
 private final ArrayList<String> recent=new ArrayList<>();
 private List<ContinueRow.Item> history=Collections.emptyList();
 private final Map<String,Bitmap> art=new HashMap<>();
 private String temperature="—";
 private int weatherCode=-1;
 private boolean wifiActive=false,bluetoothActive=false;
 private long weatherAt=0;
 private boolean fetching=false;
 private void refreshInfo(){
  if(fetching)return;fetching=true;
  final boolean weather=weatherAt==0||SystemClock.elapsedRealtime()-weatherAt>1800000;
  new Thread(()->{
   List<ContinueRow.Item> items=WatchNextReader.read(this);
   Map<String,Bitmap> images=new HashMap<>();
   for(ContinueRow.Item item:items.subList(0,Math.min(24,items.size()))) {
    if(item.art==null)continue;
    try {
     Uri u=Uri.parse(item.art);String scheme=u.getScheme();byte[] bytes;
     if("content".equals(scheme)||"android.resource".equals(scheme)){
      try(InputStream in=getContentResolver().openInputStream(u)){bytes=readBounded(in,3000000);}
     }else if("https".equals(scheme)){
      HttpURLConnection h=(HttpURLConnection)new URL(item.art).openConnection();h.setConnectTimeout(2500);h.setReadTimeout(2500);
      try(InputStream in=h.getInputStream()){bytes=readBounded(in,3000000);}finally{h.disconnect();}
     }else continue;
     if(bytes==null)continue;
     BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);
     int sample=1;while(o.outWidth/sample>960||o.outHeight/sample>540)sample*=2;
     o.inJustDecodeBounds=false;o.inSampleSize=sample;Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(b!=null)images.put(item.pkg+"\n"+item.uri,b);
    }catch(Exception|OutOfMemoryError ignored){}
   }
   String t=null;int wc=-1;
   if(weather)try{
    HttpURLConnection h=(HttpURLConnection)new URL("https://api.open-meteo.com/v1/forecast?latitude=55.75&longitude=37.62&current=temperature_2m,weather_code&timezone=Europe%2FMoscow").openConnection();h.setConnectTimeout(4000);h.setReadTimeout(4000);
    try(InputStream in=h.getInputStream()){byte[] raw=readBounded(in,65536);if(raw!=null){JSONObject current=new JSONObject(new String(raw,java.nio.charset.StandardCharsets.UTF_8)).getJSONObject("current");long v=Math.round(current.getDouble("temperature_2m"));wc=current.optInt("weather_code",-1);t=(v>0?"+":"")+v+"°";}}finally{h.disconnect();}
   }catch(Exception ignored){}
   final String temp=t;final int code=wc;
   runOnUiThread(()->{if(isFinishing()||isDestroyed())return;fetching=false;history=items;art.clear();art.putAll(images);if(weather)weatherAt=SystemClock.elapsedRealtime();if(temp!=null){temperature=temp;weatherCode=code;}if(home!=null){home.historyOffset=Math.min(home.historyOffset,Math.max(0,history.size()-3));if(home.focus>=4+home.visibleCount())home.focus=4;home.invalidate();}});
  },"flower-data").start();
 }
 private static byte[] readBounded(InputStream in,int max)throws IOException{
  if(in==null)return null;ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>max)return null;out.write(buf,0,n);}return out.toByteArray();
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==41)refreshInfo();}

 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
  immersive();
  String saved=getPreferences(0).getString("recent","");
  for(String p:saved.split(","))if(Arrays.asList(PACKAGES).contains(p)&&!recent.contains(p))recent.add(p);
  home=new HomeView();setContentView(home);home.requestFocus();
  if(checkSelfPermission(WatchNextReader.PERMISSION)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("historyAsked",false)){getPreferences(0).edit().putBoolean("historyAsked",true).apply();requestPermissions(new String[]{WatchNextReader.PERMISSION},41);}
 }
 private void refreshStatus(){
  try{ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);wifiActive=false;if(cm!=null)for(android.net.Network n:cm.getAllNetworks()){NetworkCapabilities cap=cm.getNetworkCapabilities(n);if(cap!=null&&cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){wifiActive=true;break;}}}catch(Exception ignored){}
  try{BluetoothAdapter a=BluetoothAdapter.getDefaultAdapter();bluetoothActive=a!=null&&a.isEnabled();}catch(Exception ignored){}
 }
 private void immersive(){getWindow().getDecorView().setSystemUiVisibility(5894);}
 @Override public void onResume(){super.onResume();resumed=true;immersive();if(home!=null){home.refresh();home.startFrames();refreshInfo();refreshStatus();}}
 @Override public void onPause(){resumed=false;if(home!=null)home.stopFrames();super.onPause();}
 @Override public void onNewIntent(Intent i){super.onNewIntent(i);if(home!=null){home.page=0;home.focus=4;home.offset=0;home.invalidate();}}
 @Override public void onWindowFocusChanged(boolean has){super.onWindowFocusChanged(has);if(has){immersive();if(home!=null)home.invalidate();}}
 @Override public void onBackPressed(){if(home!=null){home.page=0;home.focus=4;home.offset=0;home.invalidate();}}
 private void notice(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 private boolean launch(Intent i){try{if(i==null)throw new IllegalArgumentException();startActivity(i);return true;}catch(Exception e){notice("Недоступно на этом телевизоре");return false;}}
 private void openPackage(String p){
  PackageManager m=getPackageManager();Intent i=m.getLeanbackLaunchIntentForPackage(p);if(i==null)i=m.getLaunchIntentForPackage(p);
  if(launch(i)&&Arrays.asList(PACKAGES).contains(p)){
   recent.remove(p);recent.add(0,p);while(recent.size()>3)recent.remove(3);
   getPreferences(0).edit().putString("recent",String.join(",",recent)).apply();
  }
 }
 private List<TvInputInfo> inputs(){
  TvInputManager m=(TvInputManager)getSystemService(TV_INPUT_SERVICE);ArrayList<TvInputInfo> out=new ArrayList<>();
  if(m!=null)for(TvInputInfo i:m.getTvInputList())if(i.isPassthroughInput())out.add(i);return out;
 }
 private String inputName(TvInputInfo i){try{CharSequence s=i.loadCustomLabel(this);if(s!=null&&!s.toString().isEmpty())return s.toString();}catch(Exception ignored){}return i.loadLabel(this).toString();}
 private void openInput(TvInputInfo i){launch(new Intent(Intent.ACTION_VIEW,TvContract.buildChannelUriForPassthroughInput(i.getId())));}
 private void playstation(){for(TvInputInfo i:inputs()){String n=inputName(i).toLowerCase(Locale.ROOT);if(n.contains("playstation")||n.contains("ps5")){openInput(i);return;}}home.switchPage(2);notice("Выберите вход PlayStation");}
 private void clean(){
  ActivityManager am=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
  if(am==null){notice("Очистка недоступна");return;}
  int requests=0;
  // Only media/browser packages. Never kill VPN, launcher, system or TV input.
  for(String name:PACKAGES)try{am.killBackgroundProcesses(name);requests++;}catch(SecurityException ignored){}
  notice(requests>0?"Запрос на закрытие фоновых медиаприложений отправлен":"Очистка недоступна");
 }
 private class HomeView extends SurfaceView implements SurfaceHolder.Callback {
  final Paint p=new Paint(7); final Map<Integer,Bitmap> logoCache=new HashMap<>(); Typeface uiFont=Typeface.create("sans-serif-medium",Typeface.NORMAL); final RectF rect=new RectF(); Bitmap bg,glassTexture; boolean night=false,surfaceReady=false;
  final ArrayList<ResolveInfo> apps=new ArrayList<>(); final ArrayList<Drawable> appIcons=new ArrayList<>(); final ArrayList<TvInputInfo> sources=new ArrayList<>();
  final String[] rail={"Главная","Приложения","Входы","Настройки"};
  final Runnable tick=new Runnable(){public void run(){if(!resumed||!surfaceReady)return;long before=SystemClock.uptimeMillis();renderFrame();if(resumed&&surfaceReady)postDelayed(this,Math.max(1,42-(SystemClock.uptimeMillis()-before)));}};
  long postedFrames=0,frameWindowStart=0,frameWindowCount=0,lastStatus=0;boolean softwareCanvas=false;
  LinearGradient dayRidges,nightRidges;final Matrix ridgeMatrix=new Matrix();
  double frameOffset=0;
  final long started=SystemClock.uptimeMillis(); long focusAt=started; int prevFocus=4,page=0,focus=4,offset=0,historyOffset=0;
  final float[] mesh=new float[(MotionSpec.MESH_COLUMNS+1)*2*2]; int activeW=0,activeH=0;
  HomeView(){
   super(MainActivity.this);try{uiFont=Typeface.createFromAsset(getAssets(),"Manrope.ttf");if(android.os.Build.VERSION.SDK_INT>=28)uiFont=Typeface.create(uiFont,500,false);}catch(Exception ignored){}setFocusable(true);setFocusableInTouchMode(true);getHolder().addCallback(this);
   getHolder().setFixedSize(3840,2160);
   float[] stops={0f,.12f,.29f,.48f,.65f,.82f,1f};
   dayRidges=new LinearGradient(0,0,MotionSpec.RIDGE_PITCH,0,new int[]{0x10000000,0x02ffffff,0x20ffffff,0x03ffffff,0x0d000000,0x03000000,0x10000000},stops,Shader.TileMode.REPEAT);
   nightRidges=new LinearGradient(0,0,MotionSpec.RIDGE_PITCH,0,new int[]{0x0d000000,0x02ffffff,0x16bda2a8,0x02ffffff,0x0a000000,0x03000000,0x0d000000},stops,Shader.TileMode.REPEAT);
   loadTheme(ThemeSchedule.isNight(Instant.now()));
  }
  void loadTheme(boolean n){
   night=n;
   if(bg!=null)bg.recycle();if(glassTexture!=null)glassTexture.recycle();
   BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=1;o.inScaled=false;
   try{bg=BitmapFactory.decodeResource(getResources(),n?R.drawable.flower_night:R.drawable.flower_day,o);glassTexture=BitmapFactory.decodeResource(getResources(),n?R.drawable.glass_night:R.drawable.glass_day,o);}catch(OutOfMemoryError e){bg=null;glassTexture=null;Log.e("FlowerGlass","Texture memory unavailable",e);}
  }
  @Override public void surfaceCreated(SurfaceHolder h){surfaceReady=true;softwareCanvas=false;frameWindowStart=0;frameWindowCount=0;startFrames();}
  @Override public void surfaceChanged(SurfaceHolder h,int format,int w,int he){activeW=w;activeH=he;Log.i("FlowerGlass","Surface "+w+"x"+he);startFrames();}
  @Override public void surfaceDestroyed(SurfaceHolder h){surfaceReady=false;stopFrames();}
  void startFrames(){removeCallbacks(tick);if(resumed&&surfaceReady){frameWindowStart=SystemClock.uptimeMillis();frameWindowCount=0;post(tick);}}
  void stopFrames(){removeCallbacks(tick);}
  void renderFrame(){
   long clock=SystemClock.uptimeMillis();if(clock-lastStatus>30000){refreshStatus();lastStatus=clock;if(weatherAt==0||SystemClock.elapsedRealtime()-weatherAt>1800000)refreshInfo();}boolean next=ThemeSchedule.isNight(Instant.now());if(next!=night)loadTheme(next);
   Canvas c=null;boolean drawn=false;frameOffset=MotionSpec.ridgeOffset(SystemClock.uptimeMillis()-started,night);
   try{
    if(!softwareCanvas)try{c=getHolder().lockHardwareCanvas();}catch(RuntimeException e){softwareCanvas=true;Log.w("FlowerGlassMotion","Hardware canvas unavailable; using software",e);}
    if(c==null&&softwareCanvas)c=getHolder().lockCanvas();
    if(c!=null){drawScene(c);drawn=true;}
   }catch(RuntimeException e){Log.e("FlowerGlassMotion","Frame draw failed",e);}
   finally{if(c!=null)try{getHolder().unlockCanvasAndPost(c);if(drawn){postedFrames++;frameWindowCount++;}}catch(RuntimeException e){Log.e("FlowerGlassMotion","Frame post failed",e);}}
   long now=SystemClock.uptimeMillis();if(frameWindowStart>0&&now-frameWindowStart>=4000){
    Log.i("FlowerGlassMotion",String.format(Locale.ROOT,"posted=%d fps=%.1f offset=%.2f buffer=%dx%d software=%s",postedFrames,frameWindowCount*1000.0/(now-frameWindowStart),frameOffset,activeW,activeH,softwareCanvas));
    frameWindowStart=now;frameWindowCount=0;
   }
  }
  void refresh(){
   PackageManager pm=getPackageManager();apps.clear();appIcons.clear();Set<String> seen=new HashSet<>();
   for(String category:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER}){
    for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category),0)){
     String pkg=r.activityInfo.packageName;
     if(pkg.equals(getPackageName())||pkg.startsWith("local.sony.home")||pkg.equals("com.google.android.tvlauncher"))continue;
     if(seen.add(pkg))apps.add(r);
    }
   }
   apps.sort((a,b)->a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
   for(ResolveInfo r:apps){Drawable d=null;try{d=r.loadIcon(pm);}catch(Exception ignored){}appIcons.add(d);}
   sources.clear();sources.addAll(inputs());if(offset>=total())offset=0;if(focus>=4+visibleCount())focus=page;
  }
  int total(){return page==1?apps.size():page==2?sources.size():0;}
  int visibleCount(){return page==0?7+Math.min(3,history.size()):Math.min(12,Math.max(0,total()-offset));}
  int[] rows(){if(page==0)return new int[]{4,3,Math.min(3,history.size())};int n=visibleCount();return new int[]{Math.min(4,n),Math.min(4,Math.max(0,n-4)),Math.min(4,Math.max(0,n-8))};}
  void switchPage(int n){if(n==3){launch(new Intent(Settings.ACTION_SETTINGS));return;}page=n;offset=0;focus=n;refresh();invalidate();}
  void solid(int c){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(c);p.setStrokeWidth(1);p.setFilterBitmap(true);}
  void line(int c,float w){solid(c);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
  void text(Canvas c,String s,float x,float y,float size,int color,Paint.Align a){solid(color);p.setTypeface(uiFont);p.setTextAlign(a);p.setTextSize(size);c.drawText(s,x,y,p);}
  void fit(Canvas c,String s,float x,float y,float size,float width,int color){solid(color);p.setTypeface(uiFont);p.setTextSize(size);if(p.measureText(s)>width){while(s.length()>1&&p.measureText(s+"…")>width)s=s.substring(0,s.length()-1);s+="…";}text(c,s,x,y,size,color,Paint.Align.CENTER);}
  void round(Canvas c,float x,float y,float w,float h,float r,int col){solid(col);c.drawRoundRect(x,y,x+w,y+h,r,r,p);}
  void tile(Canvas c,float x,float y,float w,float h,int n){
   boolean f=n==focus;
   double ease=MotionSpec.easing(SystemClock.uptimeMillis()-focusAt);
   float lift=(float)(f?ease:n==prevFocus?1-ease:0);
   float d=w*.01f*lift,e=h*.01f*lift;x-=d;y-=e;w+=2*d;h+=2*e;
   float radius=32;
   solid(night?0xe42c2026:0xd19c90a6);
   c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);
   if(glassTexture!=null){
    BitmapShader sh=new BitmapShader(glassTexture,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
    Matrix m=new Matrix();m.setScale(1920f/glassTexture.getWidth(),1080f/glassTexture.getHeight());m.postTranslate((float)(frameOffset*.075),0);sh.setLocalMatrix(m);
    solid(Color.argb(night?178:198,255,255,255));p.setShader(sh);c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);p.setShader(null);
   }
   solid(-1);p.setShader(new LinearGradient(x,y,x+w*.25f,y+h,new int[]{night?0x227e5d60:0x30ffffff,0x06ffffff,night?0x38201218:0x323d314c},new float[]{0,.45f,1},Shader.TileMode.CLAMP));c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);
   line(Color.argb((int)(43+69*lift),255,255,255),1.0f+1.0f*lift);c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);solid(-1);
  }
  void path(Canvas c,float[] a){Path q=new Path();q.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)q.lineTo(a[i],a[i+1]);c.drawPath(q,p);}
  void symbol(Canvas c,int kind,float x,float y,float scale){
   c.save();c.translate(x,y);c.scale(scale,scale);line(0xffe6e2de,3.8f);
   switch(kind){
    case 0:solid(0xfff0ecee);Path house=new Path();house.moveTo(-21,0);house.lineTo(0,-19);house.lineTo(21,0);house.lineTo(15,0);house.lineTo(15,19);house.lineTo(5,19);house.lineTo(5,6);house.quadTo(5,3,2,3);house.lineTo(-2,3);house.quadTo(-5,3,-5,6);house.lineTo(-5,19);house.lineTo(-15,19);house.lineTo(-15,0);house.close();c.drawPath(house,p);break;
    case 1:for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++){solid(0xffe6e2de);c.drawRoundRect(a*13-3,b*13-3,a*13+3,b*13+3,2,2,p);}break;
    case 2:path(c,new float[]{-21,-13,21,-13,21,8,7,8,7,15,-7,15,-7,8,-21,8,-21,-13});c.drawLine(-10,0,10,0,p);break;
    case 3:for(int i=0;i<8;i++){c.save();c.rotate(i*45);c.drawLine(0,-15,0,-22,p);c.restore();}c.drawCircle(0,0,15,p);c.drawCircle(0,0,6,p);break;
    case 4:c.drawRoundRect(-26,-15,26,15,9,9,p);c.drawLine(-17,0,-5,0,p);c.drawLine(-11,-6,-11,6,p);c.drawCircle(12,-5,2,p);c.drawCircle(19,3,2,p);break;
    case 5:solid(0xfff0ecee);Path layer=new Path();layer.moveTo(0,-24);layer.lineTo(26,-11);layer.lineTo(0,2);layer.lineTo(-26,-11);layer.close();c.drawPath(layer,p);line(0xfff0ecee,5);path(c,new float[]{-24,0,0,12,24,0});path(c,new float[]{-24,11,0,23,24,11});break;
    case 6:line(0xfff0ecee,3.2f);c.drawCircle(0,0,23,p);c.drawOval(-10,-23,10,23,p);c.drawLine(-23,0,23,0,p);c.drawLine(-19,-11,19,-11,p);c.drawLine(-19,11,19,11,p);break;
    case 7:c.drawArc(-23,-17,23,29,220,100,false,p);c.drawArc(-15,-8,15,20,220,100,false,p);c.drawArc(-6,1,6,12,220,100,false,p);solid(0xffe6e2de);c.drawCircle(0,13,2.4f,p);break;
   }c.restore();
  }
  void brand(Canvas c,int i,float x,float y,float s){
   c.save();c.translate(x,y);c.scale(s,s);
   if(i==0){round(c,-40,-27,80,54,15,0xffff1433);solid(-1);Path t=new Path();t.moveTo(-8,-13);t.lineTo(16,0);t.lineTo(-8,13);t.close();c.drawPath(t,p);}
   else if(i==1){round(c,-33,-33,66,66,17,0xff0077ff);solid(-1);Path v=new Path();v.moveTo(-25,-14);v.lineTo(-16,-14);v.cubicTo(-15,0,-10,6,-3,8);v.lineTo(-3,-14);v.lineTo(5,-14);v.lineTo(5,-2);v.cubicTo(12,-3,17,-8,20,-14);v.lineTo(29,-14);v.cubicTo(25,-3,19,1,14,4);v.cubicTo(21,8,25,12,30,17);v.lineTo(20,17);v.cubicTo(15,10,10,7,5,7);v.lineTo(5,17);v.lineTo(-2,17);v.cubicTo(-16,17,-25,4,-25,-14);v.close();c.drawPath(v,p);}
   else if(i==2){text(c,"R",0,23,67,-1,Paint.Align.CENTER);solid(0xfff23154);c.drawCircle(25,-25,7,p);}
   else symbol(c,6,0,0,1.35f);
   c.restore();
  }
  void lighting(Canvas c){
   if(bg==null)return;
   final int cols=MotionSpec.MESH_COLUMNS;
   for(int i=0;i<=cols;i++){
    float xx=(float)MotionSpec.refractionX(1920.0*i/cols,frameOffset);
    mesh[2*i]=xx;mesh[2*i+1]=0;
    int idx=2*(cols+1+i);mesh[idx]=xx;mesh[idx+1]=1080;
   }
   solid(-1);c.drawBitmapMesh(bg,cols,1,mesh,0,null,0,p);
   // A continuous optical ridge profile moves with the refraction, not over a static set of lines.
   LinearGradient ridge=night?nightRidges:dayRidges;
   ridgeMatrix.setTranslate((float)frameOffset,0);ridge.setLocalMatrix(ridgeMatrix);
   solid(-1);p.setShader(ridge);c.drawRect(0,0,1920,1080,p);p.setShader(null);
  }
  void sidebar(Canvas c){
   tile(c,54,252,116,500,-100);
   for(int i=0;i<4;i++){float y=337+i*111;if(focus==i||page==i){solid(focus==i?0x60ffffff:0x28ffffff);c.drawCircle(112,y,46,p);}symbol(c,i,112,y,1.05f);}
  }
  void clock(Canvas c){
   java.time.ZonedDateTime now=Instant.now().atZone(java.time.ZoneId.of("Europe/Moscow"));
   String tm=String.format(Locale.ROOT,"%02d:%02d",now.getHour(),now.getMinute());
   String[] digits={"111101101101111","010110010010111","111001111100111","111001111001111","101101111001001","111100111001111","111100111101111","111001001001001","111101111101111","111101111001111"};
   float x=108;for(char ch:tm.toCharArray()){if(ch==':'){solid(0xffe9e2e5);c.drawCircle(x+4,94,4,p);c.drawCircle(x+4,117,4,p);x+=22;continue;}String d=digits[ch-'0'];for(int r=0;r<5;r++)for(int k=0;k<3;k++)if(d.charAt(r*3+k)=='1'){solid(0xffe9e2e5);c.drawCircle(x+k*13,80+r*13,4.2f,p);}x+=54;}
   line(0x88ffffff,1.5f);c.drawLine(356,77,356,148,p);
   if(weatherCode>=0){
    line(0xffe7e0e4,2.4f);
    if(weatherCode==0){c.drawCircle(408,94,12,p);for(int k=0;k<8;k++){double a=k*Math.PI/4;c.drawLine(408+(float)Math.cos(a)*16,94+(float)Math.sin(a)*16,408+(float)Math.cos(a)*21,94+(float)Math.sin(a)*21,p);}}
    else{Path cloud=new Path();cloud.moveTo(389,105);cloud.cubicTo(375,105,378,86,392,86);cloud.cubicTo(396,70,417,73,421,87);cloud.cubicTo(439,84,444,105,429,105);cloud.close();c.drawPath(cloud,p);if(weatherCode>=51){c.drawLine(397,111,394,118,p);c.drawLine(413,111,410,118,p);c.drawLine(427,111,424,118,p);}}
   }
   text(c,temperature,weatherCode<0?390:449,104,34,0xffeee8eb,Paint.Align.LEFT);
   String date=now.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMMM",new Locale("ru")));
   text(c,date,390,147,24,0xffe7e0e4,Paint.Align.LEFT);
   status(c);
  }
  void status(Canvas c){
   c.save();c.translate(1772,77);line(wifiActive?0xffe7e0e4:0x65e7e0e4,2.5f);
   for(int r=10;r<=26;r+=8)c.drawArc(-r,-r,r,r,220,100,false,p);
   solid(wifiActive?0xffe7e0e4:0x65e7e0e4);c.drawCircle(0,0,2.5f,p);c.restore();
   c.save();c.translate(1840,77);line(bluetoothActive?0xffe7e0e4:0x65e7e0e4,2.5f);
   path(c,new float[]{-9,-11,9,10,0,18,0,-18,9,-10,-9,11});c.restore();
  }
  void playLogo(Canvas c,float x,float y){
   c.save();c.translate(x,y);solid(0xfff4eef2);Path a=new Path();a.moveTo(-92,-32);a.lineTo(-92,28);a.lineTo(-78,33);a.lineTo(-78,-10);a.cubicTo(-78,-21,-63,-17,-63,-4);a.lineTo(-63,8);a.cubicTo(-47,12,-43,-4,-48,-16);a.cubicTo(-52,-26,-68,-31,-92,-32);a.close();c.drawPath(a,p);
   line(0xfff4eef2,6);c.drawOval(-115,10,-43,27,p);text(c,"PS5",35,16,46,0xfff4eef2,Paint.Align.CENTER);c.restore();
  }
  void googlePlay(Canvas c,float x,float y){
   c.save();c.translate(x-99,y);float[] top={-22,-30,18,-8,0,0};float[] bottom={-22,30,18,8,0,0};
   solid(0xff26c7e9);Path t=new Path();t.moveTo(-22,-30);t.lineTo(0,0);t.lineTo(-22,30);t.close();c.drawPath(t,p);
   solid(0xff33d477);Path a=new Path();a.moveTo(-22,-30);a.lineTo(18,-8);a.lineTo(0,0);a.close();c.drawPath(a,p);
   solid(0xffffcc39);Path b=new Path();b.moveTo(18,-8);b.lineTo(31,0);b.lineTo(18,8);b.lineTo(0,0);b.close();c.drawPath(b,p);
   solid(0xfff34d57);Path e=new Path();e.moveTo(-22,30);e.lineTo(18,8);e.lineTo(0,0);e.close();c.drawPath(e,p);
   text(c,"Google Play",117,12,33,0xfff4eef2,Paint.Align.CENTER);c.restore();
  }
  boolean logo(Canvas c,int res,float x,float y,float maxW,float maxH){
   Bitmap b=logoCache.get(res);if(b==null){try{BitmapFactory.Options o=new BitmapFactory.Options();o.inScaled=false;b=BitmapFactory.decodeResource(getResources(),res,o);if(b!=null)logoCache.put(res,b);}catch(Exception|OutOfMemoryError ignored){}}
   if(b==null||b.getWidth()<2)return false;float k=Math.min(maxW/b.getWidth(),maxH/b.getHeight()),w=b.getWidth()*k,h=b.getHeight()*k;solid(-1);c.drawBitmap(b,null,new RectF(x-w/2,y-h/2,x+w/2,y+h/2),p);return true;
  }
  void home(Canvas c){
   int n=4;float left=212,gap=24,w=390;
   for(int i=0;i<4;i++){float x=left+i*(w+gap);tile(c,x,296,w,186,n++);
    if(i==0){if(!logo(c,R.drawable.brand_youtube,x+195,389,255,68)){brand(c,0,x+100,389,.95f);text(c,"YouTube",x+245,404,45,0xfff4eef2,Paint.Align.CENTER);}}
    else if(i==1){if(!logo(c,R.drawable.brand_vk,x+96,389,64,64))brand(c,1,x+96,389,.95f);text(c,"VK Видео",x+241,404,39,0xfff4eef2,Paint.Align.CENTER);}
    else if(i==2){if(!logo(c,R.drawable.brand_rutube,x+195,389,265,54)){text(c,"RUTUBE",x+190,405,48,0xfff4eef2,Paint.Align.CENTER);solid(0xffed244c);c.drawCircle(x+303,365,6,p);}}
    else symbol(c,6,x+195,389,1.85f);
   }
   for(int i=0;i<3;i++){float x=left+i*(w+gap);tile(c,x,528,w,143,n++);if(i==0){if(!logo(c,R.drawable.brand_ps5,x+195,600,228,65))playLogo(c,x+195,600);}else if(i==1){if(!logo(c,R.drawable.brand_googleplay,x+195,600,255,65))googlePlay(c,x+195,600);}else symbol(c,5,x+195,600,1.5f);}
   List<ContinueRow.Item> row=ContinueRow.visible(history,historyOffset);
   if(!row.isEmpty()){
    text(c,"Н Е Д А В Н О   П Р О С М О Т Р Е Н Н О Е",left,749,22,0xffece6ea,Paint.Align.LEFT);
    float rw=531;for(int i=0;i<row.size();i++){ContinueRow.Item item=row.get(i);float x=left+i*(rw+22),y=788;tile(c,x,y,rw,211,n++);
     Bitmap b=art.get(item.pkg+"\n"+item.uri);
     if(b!=null){c.save();Path clip=new Path();clip.addRoundRect(new RectF(x,y,x+rw,y+211),29,29,Path.Direction.CW);c.clipPath(clip);solid(-1);
      float sc=Math.max(rw/b.getWidth(),211f/b.getHeight());float bw=b.getWidth()*sc,bh=b.getHeight()*sc;c.drawBitmap(b,null,new RectF(x+(rw-bw)/2,y+(211-bh)/2,x+(rw+bw)/2,y+(211+bh)/2),p);solid(-1);p.setShader(new LinearGradient(x,y+70,x,y+211,0x00000000,0xd9000000,Shader.TileMode.CLAMP));c.drawRect(x,y,x+rw,y+211,p);c.restore();}
     fit(c,item.title,x+rw/2,y+165,27,rw-40,0xfff2edf0);
     if(item.progress()>=0){round(c,x+32,y+187,rw-64,5,3,0x66ffffff);round(c,x+32,y+187,(float)((rw-64)*item.progress()),5,3,0xffeae2e5);}if(n-1==focus){line(0x99ffffff,2);c.drawRoundRect(x,y,x+rw,y+211,29,29,p);solid(-1);}
    }
   }
  }
  void grid(Canvas c){
   text(c,page==1?"Все приложения":"Источники сигнала",242,190,47,-1,Paint.Align.LEFT);
   int n=visibleCount();
   if(n==0){text(c,"Нет доступных элементов",242,310,30,0xffbbb6b1,Paint.Align.LEFT);return;}
   for(int j=0;j<n;j++){int i=offset+j;float x=242+(j%4)*412,y=245+(j/4)*228;tile(c,x,y,390,202,j+4);
    if(page==1){ResolveInfo a=apps.get(i);int k=Arrays.asList(PACKAGES).indexOf(a.activityInfo.packageName);
     if(k>=0)brand(c,k,x+195,y+75,.92f);else{Drawable d=appIcons.get(i);if(d!=null){d.setBounds((int)x+151,(int)y+31,(int)x+239,(int)y+119);d.draw(c);}else symbol(c,1,x+195,y+75,1.3f);}
     fit(c,a.loadLabel(getPackageManager()).toString(),x+195,y+166,26,350,-1);
    }else{String label=inputName(sources.get(i));symbol(c,label.toLowerCase(Locale.ROOT).contains("playstation")?4:2,x+195,y+75,1.5f);fit(c,label,x+195,y+166,26,350,-1);}
   }
   if(total()>12)text(c,(offset/12+1)+" / "+((total()+11)/12)+"   •   Вверх / вниз",1870,1000,23,0xffbcb5ae,Paint.Align.RIGHT);
  }
  void drawScene(Canvas c){
   c.drawColor(night?0xff171116:0xff9a8d9f);c.save();float scale=Math.min(c.getWidth()/1920f,c.getHeight()/1080f);c.translate((c.getWidth()-1920*scale)/2,(c.getHeight()-1080*scale)/2);c.scale(scale,scale);
   lighting(c);sidebar(c);clock(c);
   if(page==0)home(c);else grid(c);c.restore();
  }
  void activate(){
   if(focus<4){switchPage(focus);return;}int n=focus-4;
   if(page==0){if(n<4)openPackage(PACKAGES[n]);else if(n==4)playstation();else if(n==5)openPackage("com.android.vending");else if(n==6)clean();else{List<ContinueRow.Item> row=ContinueRow.visible(history,historyOffset);if(n-7<row.size()){ContinueRow.Item item=row.get(n-7);launch(WatchNextReader.intentFor(item.pkg,item.uri));}}}
   else if(page==1){int i=offset+n;if(i<apps.size())openPackage(apps.get(i).activityInfo.packageName);}
   else if(page==2){int i=offset+n;if(i<sources.size())openInput(sources.get(i));}
  }
  @Override public boolean onKeyDown(int k,KeyEvent e){
   if(k>=19&&k<=22){
    if(page==0&&focus>=11){if(k==22&&focus==10+Math.min(3,history.size())&&historyOffset+3<history.size()){historyOffset++;return true;}if(k==21&&focus==11&&historyOffset>0){historyOffset--;return true;}}
    int next=Navigation.move(focus,k,rows(),page);
    if(next==focus&&page!=0&&focus>=4){
     if(k==20&&offset+12<total()){offset+=12;focus=4;invalidate();return true;}
     if(k==19&&offset>0){offset-=12;focus=4+Math.max(0,visibleCount()-4);invalidate();return true;}
    }
    if(next!=focus){prevFocus=focus;focus=next;focusAt=SystemClock.uptimeMillis();if(page==0&&focus>=4&&focus<=10)setContentDescription(new String[]{"YouTube","VK Видео","RUTUBE","Браузер","PlayStation 5","Google Play","Очистить память"}[focus-4]);}invalidate();return true;
   }
   if(k==23||k==66||k==160){if(e.getRepeatCount()==0)activate();return true;}
   return super.onKeyDown(k,e);
  }
 }
}
package local.sony.home;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.database.ContentObserver;
import android.os.SystemClock;
import android.net.Uri;
import android.util.Log;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothProfile;
import java.time.Instant;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.*;
import org.json.JSONObject;
import android.provider.Settings;
import android.view.*;
import android.widget.Toast;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.util.LruCache;
import java.util.*;

public class MainActivity extends Activity {
 static final String[] PACKAGES={"com.google.android.youtube.tv","com.vk.tv","ru.rt.video.app.tv","com.phlox.tvwebbrowser"};
 static final String[] NAMES={"YouTube","VK Видео","RUTUBE","Браузер"};
 private HomeView home;
 private boolean resumed;
 private static final ZoneId MOSCOW=ZoneId.of("Europe/Moscow");
 private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("EEE, d MMMM",new Locale("ru"));
 private final ExecutorService dataWorker=Executors.newFixedThreadPool(2);
 private final ExecutorService historyWorker=Executors.newSingleThreadExecutor();
 private final ExecutorService cleanupWorker=Executors.newSingleThreadExecutor();
 private final HistoryRefreshGate historyGate=new HistoryRefreshGate();
 private boolean historyObserving,cleaning;
 private final Runnable historyChange=()->refreshInfo();
 private final Runnable historyPoll=new Runnable(){
  @Override public void run(){if(!resumed||isDestroyed())return;refreshInfo();home.postDelayed(this,8000);}
 };
 private final ContentObserver historyObserver=new ContentObserver(new Handler(Looper.getMainLooper())){
  @Override public void onChange(boolean selfChange){if(resumed&&home!=null){home.removeCallbacks(historyChange);home.postDelayed(historyChange,350);}}
 };
 private void observeHistory(){
  if(!resumed||historyObserving||checkSelfPermission(WatchNextReader.PERMISSION)!=PackageManager.PERMISSION_GRANTED)return;
  try{getContentResolver().registerContentObserver(WatchNextReader.CONTENT_URI,true,historyObserver);historyObserving=true;}catch(RuntimeException ignored){}
 }
 private void stopHistory(){
  home.removeCallbacks(historyChange);home.removeCallbacks(historyPoll);historyGate.cancelPending();
  if(historyObserving){try{getContentResolver().unregisterContentObserver(historyObserver);}catch(RuntimeException ignored){}historyObserving=false;}
 }
 private final Runnable statusUpdate=new Runnable(){
  @Override public void run(){
   if(!resumed)return;
   refreshStatus();
   refreshWeather();
   home.updateClock();
   home.checkTheme();
   home.postDelayed(this,5000);
  }
 };
 private List<ContinueRow.Item> history=Collections.emptyList();
 private final LruCache<String,Bitmap> art=new LruCache<String,Bitmap>(9*1024*1024){
  @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
 };
 private String temperature="—";
 private int weatherCode=-1;
 private boolean wifiActive,bluetoothActive,bluetoothConnected,bluetoothBroadcastConnected,loadingArt;
 private final BroadcastReceiver bluetoothUpdates=new BroadcastReceiver(){
  @Override public void onReceive(Context context,Intent intent){
   bluetoothBroadcastConnected=intent.getIntExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE,
       BluetoothProfile.STATE_DISCONNECTED)==BluetoothProfile.STATE_CONNECTED;
   refreshStatus();
   if(home!=null)home.invalidate();
  }
 };
 private long weatherRetryAt;
 private void refreshInfo(){
  if(!resumed||home==null||isDestroyed()||!historyGate.begin())return;
  historyWorker.execute(()->{
   List<ContinueRow.Item> items=WatchNextReader.read(this);
   runOnUiThread(()->{
    boolean again=historyGate.finish();
    if(isDestroyed()||!resumed)return;
    if(items!=null&&!ContinueRow.sameContents(history,items)){
     history=items;
     home.historyOffset=Math.min(home.historyOffset,Math.max(0,items.size()-3));
     if(home.focus>=4+home.visibleCount())home.focus=home.page==0?4:home.page;
     home.invalidate();
    }
    loadVisibleArt();
    if(again)refreshInfo();
   });
  });
 }
 private void loadVisibleArt(){
  if(loadingArt||!resumed||isDestroyed()||home.page!=0)return;
  int start=Math.max(0,home.historyOffset-1);
  int end=Math.min(history.size(),home.historyOffset+4);
  if(end<=start)return;
  List<ContinueRow.Item> missing=new ArrayList<>();
  for(ContinueRow.Item item:history.subList(start,end)){
   if(item.art!=null&&art.get(item.art)==null)missing.add(item);
  }
  if(missing.isEmpty())return;
  loadingArt=true;
  final int requestedOffset=home.historyOffset;
  final List<ContinueRow.Item> requestedHistory=history;
  dataWorker.execute(()->{
   for(ContinueRow.Item item:missing){
    if(Thread.currentThread().isInterrupted())break;
    Bitmap image=loadArt(item.art);
    if(image!=null)art.put(item.art,image);
   }
   runOnUiThread(()->{
    if(isDestroyed())return;
    loadingArt=false;
    home.invalidate();
    if(requestedOffset!=home.historyOffset||requestedHistory!=history)loadVisibleArt();
   });
  });
 }
 private Bitmap loadArt(String address){
  try {
   Uri uri=Uri.parse(address);
   byte[] bytes;
   if("content".equals(uri.getScheme())||"android.resource".equals(uri.getScheme())){
    try(InputStream in=getContentResolver().openInputStream(uri)){bytes=readBounded(in,3000000);}
   }else if("https".equals(uri.getScheme())){
    HttpURLConnection connection=(HttpURLConnection)new URL(address).openConnection();
    connection.setConnectTimeout(2200);connection.setReadTimeout(2200);
    try(InputStream in=connection.getInputStream()){bytes=readBounded(in,3000000);}finally{connection.disconnect();}
   }else return null;
   if(bytes==null)return null;
   BitmapFactory.Options options=new BitmapFactory.Options();
   options.inJustDecodeBounds=true;
   BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
   int sample=1;
   while(options.outWidth/sample>960||options.outHeight/sample>540)sample*=2;
   options.inJustDecodeBounds=false;
   options.inSampleSize=sample;
   return BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
  }catch(IOException|RuntimeException ignored){return null;}
 }
 private void refreshWeather(){
  long now=SystemClock.elapsedRealtime();
  if(now<weatherRetryAt||isDestroyed())return;
  weatherRetryAt=now+120000;
  dataWorker.execute(()->{
   String text=null;
   int weather=-1;
   try{
    HttpURLConnection connection=(HttpURLConnection)new URL("https://api.open-meteo.com/v1/forecast?latitude=55.75&longitude=37.62&current=temperature_2m,weather_code&timezone=Europe%2FMoscow").openConnection();
    connection.setConnectTimeout(4000);connection.setReadTimeout(4000);
    try(InputStream in=connection.getInputStream()){
     byte[] raw=readBounded(in,65536);
     if(raw!=null){
      JSONObject current=new JSONObject(new String(raw,java.nio.charset.StandardCharsets.UTF_8)).getJSONObject("current");
      long value=Math.round(current.getDouble("temperature_2m"));
      weather=current.optInt("weather_code",-1);
      text=(value>0?"+":"")+value+"°";
     }
    }finally{connection.disconnect();}
   }catch(Exception ignored){}
   final String result=text;
   final int code=weather;
   runOnUiThread(()->{
    if(isDestroyed()||result==null)return;
    weatherRetryAt=SystemClock.elapsedRealtime()+30*60000;
    temperature=result;
    weatherCode=code;
    home.invalidate();
   });
  });
 }
 private static byte[] readBounded(InputStream in,int max)throws IOException{
  if(in==null)return null;ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>max)return null;out.write(buf,0,n);}return out.toByteArray();
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==41){observeHistory();refreshInfo();}}

 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
  immersive();
  registerReceiver(bluetoothUpdates,new IntentFilter(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED));
  home=new HomeView();setContentView(home);home.requestFocus();
  if(checkSelfPermission(WatchNextReader.PERMISSION)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("historyAsked",false)){getPreferences(0).edit().putBoolean("historyAsked",true).apply();requestPermissions(new String[]{WatchNextReader.PERMISSION},41);}
 }
 private void refreshStatus(){
  try{ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);wifiActive=false;if(cm!=null)for(android.net.Network n:cm.getAllNetworks()){NetworkCapabilities cap=cm.getNetworkCapabilities(n);if(cap!=null&&cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){wifiActive=true;break;}}}catch(Exception ignored){}
  try{
   BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
   bluetoothActive=adapter!=null&&adapter.isEnabled();
   bluetoothConnected=bluetoothActive&&(bluetoothBroadcastConnected
      ||adapter.getProfileConnectionState(BluetoothProfile.A2DP)==BluetoothProfile.STATE_CONNECTED
      ||adapter.getProfileConnectionState(BluetoothProfile.HEADSET)==BluetoothProfile.STATE_CONNECTED);
   if(!bluetoothActive)bluetoothBroadcastConnected=false;
  }catch(SecurityException ignored){bluetoothActive=false;bluetoothConnected=false;}
 }
 private void immersive(){getWindow().getDecorView().setSystemUiVisibility(5894);}
 @Override public void onResume(){
  super.onResume();
  resumed=true;
  immersive();
  home.refresh();
  statusUpdate.run();
  observeHistory();
  home.removeCallbacks(historyPoll);
  home.postDelayed(historyPoll,8000);
  refreshInfo();
  home.startFrames();
 }
 @Override public void onPause(){
  resumed=false;
  home.removeCallbacks(statusUpdate);
  stopHistory();
  home.stopFrames();
  super.onPause();
 }
 @Override public void onDestroy(){
  unregisterReceiver(bluetoothUpdates);
  dataWorker.shutdownNow();
  historyWorker.shutdownNow();
  cleanupWorker.shutdownNow();
  if(home!=null)home.textureWorker.shutdownNow();
  art.evictAll();
  super.onDestroy();
 }
 @Override public void onNewIntent(Intent intent){super.onNewIntent(intent);resetHome();}
 @Override public void onWindowFocusChanged(boolean has){
  super.onWindowFocusChanged(has);
  if(home==null)return;
  if(has){immersive();home.startFrames();refreshInfo();}else home.stopFrames();
 }
 @Override public boolean dispatchKeyEvent(KeyEvent event){
  if(event.getKeyCode()==KeyEvent.KEYCODE_HOME){
   if(event.getAction()==KeyEvent.ACTION_UP)resetHome();
   return true;
  }
  return super.dispatchKeyEvent(event);
 }
 @Override public void onBackPressed(){resetHome();}
 private void resetHome(){
  if(home==null)return;
  home.page=0;
  home.focus=4;
  home.prevFocus=4;
  home.offset=0;
  home.historyOffset=0;
  home.choosePlaystationInput=false;
  refreshInfo();
  loadVisibleArt();
  home.invalidate();
 }
 private void notice(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 private boolean launch(Intent i){try{if(i==null)throw new IllegalArgumentException();startActivity(i);return true;}catch(Exception e){notice("Недоступно на этом телевизоре");return false;}}
 private void openPackage(String pkg){
  PackageManager manager=getPackageManager();
  Intent i=manager.getLeanbackLaunchIntentForPackage(pkg);
  if(i==null)i=manager.getLaunchIntentForPackage(pkg);
  if(i==null&&pkg.equals(PACKAGES[3]))i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/"));
  launch(i);
 }
 private List<TvInputInfo> inputs(){
  TvInputManager manager=(TvInputManager)getSystemService(TV_INPUT_SERVICE);
  ArrayList<TvInputInfo> out=new ArrayList<>();
  if(manager!=null)for(TvInputInfo input:manager.getTvInputList()){
   if(input.isPassthroughInput())out.add(input);
  }
  out.sort(Comparator.comparing(this::inputName,String.CASE_INSENSITIVE_ORDER));
  return out;
 }
 private String inputName(TvInputInfo input){
  CharSequence label=input.loadCustomLabel(this);
  if(label==null||label.length()==0)label=input.loadLabel(this);
  return label==null?"HDMI":label.toString();
 }
 private boolean openInput(TvInputInfo input){
  return launch(new Intent(Intent.ACTION_VIEW,TvContract.buildChannelUriForPassthroughInput(input.getId())));
 }
 private void playstation(){
  String saved=getPreferences(0).getString("playstationInput","");
  for(TvInputInfo input:inputs()){
   String name=inputName(input).toLowerCase(Locale.ROOT);
   if(name.contains("playstation")||name.contains("ps5")||input.getId().equals(saved)){
    if(openInput(input))return;
    break;
   }
  }
  home.choosePlaystationInput=true;
  home.switchPage(2);
  notice("Выберите HDMI для PlayStation");
 }
 private List<ActivityManager.RunningAppProcessInfo> running(ActivityManager am){
  try{return am.getRunningAppProcesses();}catch(RuntimeException denied){return null;}
 }
 private Set<String> visiblePackages(List<ActivityManager.RunningAppProcessInfo> processes,Set<String> targets){
  if(processes==null)return null;
  Set<String> result=new HashSet<>();
  for(ActivityManager.RunningAppProcessInfo p:processes){
   if(p.pkgList!=null)for(String pkg:p.pkgList)if(targets.contains(pkg))result.add(pkg);
  }
  return result;
 }
 private long availableMemory(ActivityManager am){
  try{ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();am.getMemoryInfo(info);return info.availMem;}catch(RuntimeException denied){return -1;}
 }
 private void clean(){
  if(cleaning){notice("Очистка уже выполняется");return;}
  ActivityManager am=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
  if(am==null){notice("Очистка недоступна");return;}
  cleaning=true;notice("Закрытие фоновых медиаприложений…");
  cleanupWorker.execute(()->{
   String report;
   try{
    Set<String> targets=new HashSet<>();
    PackageManager pm=getPackageManager();
    for(String name:PACKAGES)try{if(pm.getApplicationInfo(name,0).enabled)targets.add(name);}catch(PackageManager.NameNotFoundException ignored){}
    List<ActivityManager.RunningAppProcessInfo> processes=running(am);
    // Keep visible activities and foreground services, plus all non-allowlisted packages.
    if(processes!=null)for(ActivityManager.RunningAppProcessInfo p:processes)
     if(p.importance<=ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE&&p.pkgList!=null)
      targets.removeAll(Arrays.asList(p.pkgList));
    long before=availableMemory(am);
    int attempts=0;Set<String> requested=new HashSet<>();
    for(String name:targets)try{am.killBackgroundProcesses(name);requested.add(name);attempts++;}catch(RuntimeException ignored){}
    Set<String> seenBefore=visiblePackages(processes,requested);
    if(attempts>0)Thread.sleep(1200);
    Set<String> seenAfter=visiblePackages(running(am),requested);
    report=attempts==0&&!targets.isEmpty()?"Android не разрешил закрыть приложения":
      CleanupReport.message(attempts,seenBefore,seenAfter,before,availableMemory(am));
   }catch(InterruptedException interrupted){Thread.currentThread().interrupt();report="Очистка прервана";}
    catch(RuntimeException denied){report="Очистка недоступна";}
   final String result=report;
   runOnUiThread(()->{cleaning=false;if(!isDestroyed()){if(resumed)Toast.makeText(this,result,Toast.LENGTH_LONG).show();refreshInfo();}});
  });
 }
 private class HomeView extends View {
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
  final Map<Integer,Bitmap> logoCache=new HashMap<>();
  final RectF rect=new RectF();
  final Path path=new Path();
  final Matrix shaderMatrix=new Matrix();
  final Typeface uiFont;
  final ExecutorService textureWorker=Executors.newSingleThreadExecutor();
  final ArrayList<ResolveInfo> apps=new ArrayList<>();
  final ArrayList<Drawable> appIcons=new ArrayList<>();
  final ArrayList<String> appLabels=new ArrayList<>();
  final ArrayList<TvInputInfo> sources=new ArrayList<>();
  final LinearGradient dayRidges=ridges(false),nightRidges=ridges(true);
  final LinearGradient dayFrost=frost(false),nightFrost=frost(true);
  final LinearGradient thumbnailShade=new LinearGradient(0,.2f,0,1,0x00000000,0xe9000000,Shader.TileMode.CLAMP);
  final float[] mesh=new float[(MotionSpec.MESH_COLUMNS+1)*4];
  final Runnable tick=()->{if(canAnimate())invalidate();};
  ThemeTextures currentTheme,previousTheme;
  boolean night=ThemeSchedule.isNight(Instant.now()),loadingTheme,choosePlaystationInput;
  long themeAt,completedMotionTime,motionStarted,lastFrame,lastProfile;
  int profiledFrames,slowFrames,quality;
  double frameOffset;
  final long started=SystemClock.uptimeMillis();
  long focusAt=started;
  int prevFocus=4,page=0,focus=4,offset=0,historyOffset=0;
  String time="",date="";
  final String[] digits={
   "01110100011000110001100011000101110","00100011000010000100001000010001110",
   "01110100010000100010001000100011111","11110000010000101110000010000111110",
   "00010001100101010010111110001000010","11111100001000011110000010000111110",
   "01110100001000011110100011000101110","11111000010001000100010000100001000",
   "01110100011000101110100011000101110","01110100011000101111000010000101110"
  };
  HomeView(){
   super(MainActivity.this);
   Typeface base=Typeface.createFromAsset(getAssets(),"Manrope.ttf");
   uiFont=android.os.Build.VERSION.SDK_INT>=28?Typeface.create(base,500,false):base;
   setFocusable(true);
   setFocusableInTouchMode(true);
   updateClock();
   checkTheme();
  }
  final class ThemeTextures {
   final Bitmap flower;
   final BitmapShader glass;
   final boolean dark;
   ThemeTextures(boolean dark){
    this.dark=dark;
    BitmapFactory.Options options=new BitmapFactory.Options();
    options.inScaled=false;
    flower=BitmapFactory.decodeResource(getResources(),dark?R.drawable.flower_night:R.drawable.flower_day,options);
    Bitmap frosted=BitmapFactory.decodeResource(getResources(),dark?R.drawable.glass_night:R.drawable.glass_day,options);
    if(flower==null||frosted==null)throw new IllegalStateException("Missing Flower Glass textures");
    glass=new BitmapShader(frosted,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
   }
  }
  LinearGradient ridges(boolean dark){
   return new LinearGradient(0,0,MotionSpec.RIDGE_PITCH,0,
    dark?new int[]{0x0313070b,0x00ffffff,0x0deac6cc,0x00ffffff,0x060c030a,0x0313070b}
        :new int[]{0x040c0018,0x00ffffff,0x19eee4ff,0x00ffffff,0x080e031c,0x040c0018},
    new float[]{0,.34f,.41f,.50f,.74f,1},Shader.TileMode.REPEAT);
  }
  LinearGradient frost(boolean dark){
   return new LinearGradient(0,0,.12f,1,
    dark?new int[]{0x37c6adac,0x181e1418,0x2c10090e,0x29928382}
        :new int[]{0x60eee7f7,0x549a8caa,0x4f574163,0x62b9acc9},
    new float[]{0,.37f,.83f,1},Shader.TileMode.CLAMP);
  }
  void updateClock(){
   ZonedDateTime now=ZonedDateTime.now(MOSCOW);
   time=String.format(Locale.ROOT,"%02d:%02d",now.getHour(),now.getMinute());
   date=now.format(DATE);
   invalidate();
  }
  void checkTheme(){
   boolean wanted=ThemeSchedule.isNight(Instant.now());
   if(loadingTheme||(currentTheme!=null&&currentTheme.dark==wanted))return;
   loadingTheme=true;
   textureWorker.execute(()->{
    try{
     ThemeTextures next=new ThemeTextures(wanted);
     runOnUiThread(()->{
      if(isDestroyed())return;
      loadingTheme=false;
      if(canAnimate())previousTheme=currentTheme;
      else previousTheme=null;
      if(currentTheme!=null&&night!=next.dark){
       long now=SystemClock.uptimeMillis();
       long elapsed=completedMotionTime+(motionStarted==0?0:now-motionStarted);
       completedMotionTime=next.dark?2*elapsed:elapsed/2;
       if(motionStarted!=0)motionStarted=now;
      }
      currentTheme=next;
      night=next.dark;
      themeAt=SystemClock.uptimeMillis();
      invalidate();
     });
    }catch(OutOfMemoryError|RuntimeException error){
     Log.e("FlowerGlass","Unable to load theme",error);
     runOnUiThread(()->loadingTheme=false);
    }
   });
  }
  boolean canAnimate(){
   return resumed&&hasWindowFocus()&&getWindowVisibility()==View.VISIBLE&&isShown();
  }
  void startFrames(){
   if(!canAnimate())return;
   removeCallbacks(tick);
   if(motionStarted==0)motionStarted=SystemClock.uptimeMillis();
   lastFrame=0;
   lastProfile=0;
   profiledFrames=0;
   postInvalidateOnAnimation();
  }
  void stopFrames(){
   removeCallbacks(tick);
   if(motionStarted!=0)completedMotionTime+=SystemClock.uptimeMillis()-motionStarted;
   motionStarted=0;
   lastFrame=0;
   previousTheme=null;
  }
  @Override protected void onWindowVisibilityChanged(int visibility){
   super.onWindowVisibilityChanged(visibility);
   if(visibility==View.VISIBLE)startFrames();else stopFrames();
  }
  @Override protected void onDraw(Canvas canvas){
   long now=SystemClock.uptimeMillis();
   long motionTime=completedMotionTime+(motionStarted==0?0:now-motionStarted);
   frameOffset=MotionSpec.ridgeOffset(motionTime,night);
   if(lastFrame!=0&&now-lastFrame>2L*frameInterval()&&++slowFrames>=8){
    quality=Math.min(quality+1,2);
    slowFrames=0;
   }
   drawScene(canvas,now);
   if(canAnimate()){
    lastFrame=now;
    if(lastProfile==0)lastProfile=now;
    profiledFrames++;
    if(now-lastProfile>=5000){
     Log.i("FlowerGlassMotion","draws="+profiledFrames+" elapsedMs="+(now-lastProfile)
       +" quality="+quality+" view="+getWidth()+"x"+getHeight()+" hardware="+canvas.isHardwareAccelerated());
     lastProfile=now;
     profiledFrames=0;
     slowFrames=0;
    }
    removeCallbacks(tick);
    postDelayed(tick,Math.max(1,frameInterval()-(SystemClock.uptimeMillis()-now)));
   }
  }
  int frameInterval(){return quality==0?33:quality==1?42:66;}
  void refresh(){
   PackageManager pm=getPackageManager();apps.clear();appIcons.clear();appLabels.clear();Set<String> seen=new HashSet<>();
   for(String category:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER}){
    for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category),0)){
     String pkg=r.activityInfo.packageName;
     if(pkg.equals(getPackageName())||pkg.startsWith("local.sony.home")||pkg.equals("com.google.android.tvlauncher"))continue;
     if(seen.add(pkg))apps.add(r);
    }
   }
   apps.sort((a,b)->a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
   for(ResolveInfo r:apps){Drawable d=null;try{d=r.loadIcon(pm);}catch(Exception ignored){}appIcons.add(d);appLabels.add(r.loadLabel(pm).toString());}
   sources.clear();sources.addAll(inputs());if(offset>=total())offset=0;if(focus>=4+visibleCount())focus=page;
  }
  int total(){return page==1?apps.size():page==2?sources.size():0;}
  int visibleCount(){return page==0?7+Math.min(3,history.size()):Math.min(12,Math.max(0,total()-offset));}
  int[] rows(){if(page==0)return new int[]{4,3,Math.min(3,history.size())};int n=visibleCount();return new int[]{Math.min(4,n),Math.min(4,Math.max(0,n-4)),Math.min(4,Math.max(0,n-8))};}
  void switchPage(int n){if(n==3){launch(new Intent(Settings.ACTION_SETTINGS));return;}page=n;offset=0;focus=n;prevFocus=n;if(n!=2)choosePlaystationInput=false;refresh();loadVisibleArt();invalidate();}
  void solid(int c){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(c);p.setStrokeWidth(1);p.setFilterBitmap(true);}
  void line(int c,float w){solid(c);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
  void text(Canvas c,String s,float x,float y,float size,int color,Paint.Align a){solid(color);p.setTypeface(uiFont);p.setTextAlign(a);p.setTextSize(size);c.drawText(s,x,y,p);}
  void fit(Canvas c,String s,float x,float y,float size,float width,int color){solid(color);p.setTypeface(uiFont);p.setTextSize(size);if(p.measureText(s)>width){while(s.length()>1&&p.measureText(s+"…")>width)s=s.substring(0,s.length()-1);s+="…";}text(c,s,x,y,size,color,Paint.Align.CENTER);}
  void round(Canvas c,float x,float y,float w,float h,float r,int col){solid(col);c.drawRoundRect(x,y,x+w,y+h,r,r,p);}
  void scaledShader(Shader shader,float w,float h,float x,float y){
   shaderMatrix.setScale(w,h);
   shaderMatrix.postTranslate(x,y);
   shader.setLocalMatrix(shaderMatrix);
   p.setShader(shader);
  }
  void tile(Canvas c,float x,float y,float w,float h,int n){
   float lift=n<0?0:(float)(n==focus?focusEase:n==prevFocus?1-focusEase:0);
   float d=w*.01f*lift,e=h*.01f*lift;
   x-=d;y-=e;w+=2*d;h+=2*e;
   float radius=n<0?w/2:38;
   solid(0xff27222e);
   c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);
   if(previousTheme!=null)drawGlass(c,previousTheme,x,y,w,h,radius,255);
   if(currentTheme!=null)drawGlass(c,currentTheme,x,y,w,h,radius,Math.round(255*themeMix));
   solid(Color.argb(Math.round(22*lift),255,248,252));
   c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);
   line(Color.argb(Math.round(52+90*lift),241,236,244),1.15f+.6f*lift);
   c.drawRoundRect(x+.65f,y+.65f,x+w-.65f,y+h-.65f,radius,radius,p);
  }
  void drawGlass(Canvas c,ThemeTextures theme,float x,float y,float w,float h,float radius,int alpha){
   solid(Color.argb(alpha,255,255,255));
   // Same scene coordinates as the background, with a small inset lens displacement.
   scaledShader(theme.glass,2.02f,2.03f,-9+(float)frameOffset*.057f,-9);
   c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);
   solid(Color.argb(alpha,255,255,255));
   scaledShader(theme.dark?nightFrost:dayFrost,w,h,x,y);
   c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);
   solid(Color.argb(Math.round(alpha*(theme.dark?.34f:.30f)),theme.dark?31:82,theme.dark?17:66,theme.dark?23:100));
   c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);
  }
  void path(Canvas c,float... points){
   path.rewind();
   path.moveTo(points[0],points[1]);
   for(int i=2;i<points.length;i+=2)path.lineTo(points[i],points[i+1]);
   c.drawPath(path,p);
  }
  void symbol(Canvas c,int kind,float x,float y,float scale){
   c.save();c.translate(x,y);c.scale(scale,scale);line(0xffe6e2de,3.8f);
   switch(kind){
    case 0:solid(0xfff0ecee);Path house=path;house.rewind();house.moveTo(-21,0);house.lineTo(0,-19);house.lineTo(21,0);house.lineTo(15,0);house.lineTo(15,19);house.lineTo(5,19);house.lineTo(5,6);house.quadTo(5,3,2,3);house.lineTo(-2,3);house.quadTo(-5,3,-5,6);house.lineTo(-5,19);house.lineTo(-15,19);house.lineTo(-15,0);house.close();c.drawPath(house,p);break;
    case 1:for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++){solid(0xffe6e2de);c.drawRoundRect(a*13-3,b*13-3,a*13+3,b*13+3,2,2,p);}break;
    case 2:path(c,-21,-13,21,-13,21,8,7,8,7,15,-7,15,-7,8,-21,8,-21,-13);c.drawLine(-10,0,10,0,p);break;
    case 3:gear(c);break;
    case 4:c.drawRoundRect(-26,-15,26,15,9,9,p);c.drawLine(-17,0,-5,0,p);c.drawLine(-11,-6,-11,6,p);c.drawCircle(12,-5,2,p);c.drawCircle(19,3,2,p);break;
    case 5:solid(0xfff0ecee);Path layer=path;layer.rewind();layer.moveTo(0,-24);layer.lineTo(26,-11);layer.lineTo(0,2);layer.lineTo(-26,-11);layer.close();c.drawPath(layer,p);line(0xfff0ecee,5);path(c,-24,0,0,12,24,0);path(c,-24,11,0,23,24,11);break;
    case 6:line(0xfff0ecee,3.2f);c.drawCircle(0,0,23,p);c.drawOval(-10,-23,10,23,p);c.drawLine(-23,0,23,0,p);c.drawLine(-19,-11,19,-11,p);c.drawLine(-19,11,19,11,p);break;
    case 7:c.drawArc(-23,-17,23,29,220,100,false,p);c.drawArc(-15,-8,15,20,220,100,false,p);c.drawArc(-6,1,6,12,220,100,false,p);solid(0xffe6e2de);c.drawCircle(0,13,2.4f,p);break;
   }c.restore();
  }
  final Path gearOutline=new Path();
  void gear(Canvas c){
   if(gearOutline.isEmpty()){
    for(int i=0;i<32;i++){
     double angle=(i-1)*Math.PI/16;
     float radius=(i%4==1||i%4==2)?21:16;
     float x=(float)Math.cos(angle)*radius,y=(float)Math.sin(angle)*radius;
     if(i==0)gearOutline.moveTo(x,y);else gearOutline.lineTo(x,y);
    }
    gearOutline.close();
   }
   line(0xffede8ed,2.5f);
   c.drawPath(gearOutline,p);
   c.drawCircle(0,0,6,p);
  }
  void lighting(Canvas c,ThemeTextures theme,int alpha){
   if(theme==null||alpha==0)return;
   int columns=quality==2?240:MotionSpec.MESH_COLUMNS;
   for(int i=0;i<=columns;i++){
    float x=(float)MotionSpec.refractionX(1920.0*i/columns,frameOffset);
    mesh[2*i]=x;
    mesh[2*i+1]=0;
    int bottom=2*(columns+1+i);
    mesh[bottom]=x;
    mesh[bottom+1]=1080;
   }
   solid(Color.argb(alpha,255,255,255));
   c.drawBitmapMesh(theme.flower,columns,1,mesh,0,null,0,p);
  }
  void reflection(Canvas c,LinearGradient ridge,int alpha){
   solid(Color.argb(alpha,255,255,255));
   scaledShader(ridge,1,1,(float)frameOffset,0);
   c.drawRect(0,0,1920,1080,p);
  }
  void sidebar(Canvas c){
   tile(c,53,254,122,498,-100);
   for(int i=0;i<4;i++){
    float y=340+i*110;
    if(focus==i||page==i){
     solid(focus==i?0x47ffffff:0x32ffffff);
     c.drawCircle(114,y,46,p);
    }
    symbol(c,i,114,y,1.02f);
   }
  }
  void clock(Canvas c){
   solid(0xfff2edf2);
   float x=108;
   for(int i=0;i<time.length();i++){
    char ch=time.charAt(i);
    if(ch==':'){
     c.drawCircle(x+4,106,3,p);
     c.drawCircle(x+4,129,3,p);
     x+=20;
    }else{
     String dots=digits[ch-'0'];
     for(int row=0;row<7;row++)for(int column=0;column<5;column++){
      if(dots.charAt(row*5+column)=='1')c.drawCircle(x+column*8.6f,88+row*8.7f,2.9f,p);
     }
     x+=49;
    }
   }
   line(0xa9ffffff,1.35f);
   c.drawLine(358,79,358,157,p);
   drawWeather(c);
   text(c,temperature,469,112,39,0xfff0eaf0,Paint.Align.LEFT);
   text(c,date,403,154,26,0xffece6ee,Paint.Align.LEFT);
   status(c);
  }
  void drawWeather(Canvas c){
   line(0xffeee8ee,2.8f);
   if(weatherCode==0){
    c.drawCircle(427,98,11,p);
    for(int index=0;index<8;index++){
     double a=index*Math.PI/4;
     c.drawLine(427+(float)Math.cos(a)*15,98+(float)Math.sin(a)*15,427+(float)Math.cos(a)*20,98+(float)Math.sin(a)*20,p);
    }
    return;
   }
   path.rewind();
   path.moveTo(416,113);
   path.cubicTo(397,113,400,92,416,92);
   path.cubicTo(419,78,437,80,443,92);
   path.cubicTo(456,93,454,113,443,113);
   path.close();
   c.drawPath(path,p);
   boolean snow=weatherCode>=71&&weatherCode<=77||weatherCode==85||weatherCode==86;
   if(snow){
    solid(0xffeee8ee);
    for(int x=420;x<=442;x+=11)c.drawCircle(x,121,1.7f,p);
   }else if(weatherCode>=51){
    for(int x=420;x<=442;x+=11)c.drawLine(x,118,x-3,123,p);
   }else if(weatherCode>=45){
    c.drawLine(416,120,442,120,p);
   }
  }
  void status(Canvas c){
   c.save();c.translate(1781,77);line(wifiActive?0xffe7e0e4:0x65e7e0e4,2.5f);
   for(int r=10;r<=26;r+=8)c.drawArc(-r,-r,r,r,220,100,false,p);
   solid(wifiActive?0xffe7e0e4:0x65e7e0e4);c.drawCircle(0,0,2.5f,p);c.restore();
   c.save();c.translate(1846,70);line(bluetoothConnected?0xffe7e0e4:bluetoothActive?0xc0e7e0e4:0x65e7e0e4,2.5f);
   path(c,-9,-11,9,10,0,18,0,-18,9,-10,-9,11);c.restore();
  }
  void logo(Canvas c,int res,float x,float y,float maxW,float maxH){
   Bitmap bitmap=logoCache.get(res);
   if(bitmap==null){
    bitmap=BitmapFactory.decodeResource(getResources(),res);
    if(bitmap==null)return;
    logoCache.put(res,bitmap);
   }
   float k=Math.min(maxW/bitmap.getWidth(),maxH/bitmap.getHeight());
   float w=bitmap.getWidth()*k,h=bitmap.getHeight()*k;
   rect.set(x-w/2,y-h/2,x+w/2,y+h/2);
   solid(night?0xdfffffff:Color.WHITE);
   c.drawBitmap(bitmap,null,rect,p);
  }
  final float[] firstX={212,639,1062,1487},firstW={400,399,398,377};
  final float[] secondX={212,631,1062},secondW={395,407,351};
  final String[] actionLabels={"YouTube","VK Видео","RUTUBE","Браузер","PlayStation 5","Google Play","Закрыть фоновые медиаприложения"};
  final int[] appMarks={R.drawable.brand_youtube,R.drawable.brand_vk,R.drawable.brand_rutube};
  void home(Canvas c){
   for(int i=0;i<4;i++){
    float x=firstX[i],w=firstW[i],center=x+w/2;
    tile(c,x,298,w,187,4+i);
    if(i==0)logo(c,appMarks[0],center,389,254,63);
    else if(i==1){
     logo(c,appMarks[1],x+112,389,80,80);
     text(c,"VK Видео",x+169,404,43,0xfff0eaf0,Paint.Align.LEFT);
    }else if(i==2)logo(c,appMarks[2],center,389,275,52);
    else symbol(c,6,center,391,1.95f);
   }
   for(int i=0;i<3;i++){
    float x=secondX[i],w=secondW[i],center=x+w/2;
    tile(c,x,531,w,144,8+i);
    if(i==0)logo(c,R.drawable.brand_ps5,center,602,225,65);
    else if(i==1)logo(c,R.drawable.brand_googleplay,center,602,259,63);
    else symbol(c,5,center,602,1.54f);
   }
   int count=Math.min(3,history.size()-historyOffset);
   if(count<=0)return;
   text(c,"Н Е Д А В Н О   П Р О С М О Т Р Е Н Н О Е",212,748,21,0xfff2ecf1,Paint.Align.LEFT);
   for(int i=0;i<count;i++){
    ContinueRow.Item item=history.get(historyOffset+i);
    drawHistory(c,item,211+i*554,788,531,211,11+i);
   }
  }
  void drawHistory(Canvas c,ContinueRow.Item item,float x,float y,float w,float h,int n){
   float lift=(float)(n==focus?focusEase:n==prevFocus?1-focusEase:0);
   float d=w*.01f*lift,e=h*.01f*lift;
   x-=d;y-=e;w+=2*d;h+=2*e;
   round(c,x,y,w,h,28,night?0xff21191e:0xff5c5268);
   Bitmap thumbnail=item.art==null?null:art.get(item.art);
   if(thumbnail!=null){
    c.save();
    path.rewind();
    rect.set(x,y,x+w,y+h);
    path.addRoundRect(rect,28,28,Path.Direction.CW);
    c.clipPath(path);
    float scale=Math.max(w/thumbnail.getWidth(),h/thumbnail.getHeight());
    float width=thumbnail.getWidth()*scale,height=thumbnail.getHeight()*scale;
    rect.set(x+(w-width)/2,y+(h-height)/2,x+(w+width)/2,y+(h+height)/2);
    solid(night?0xe0ffffff:Color.WHITE);
    c.drawBitmap(thumbnail,null,rect,p);
    solid(Color.WHITE);
    scaledShader(thumbnailShade,w,h,x,y);
    c.drawRect(x,y,x+w,y+h,p);
    c.restore();
   }
   solid(0xfff5eff5);
   p.setTypeface(uiFont);p.setTextSize(23);p.setTextAlign(Paint.Align.LEFT);
   String title=item.title;
   int count=p.breakText(title,true,w-77,null);
   if(count<title.length())title=title.substring(0,count)+"…";
   c.drawText(title,x+33,y+h-44,p);
   if(item.progress()>=0){
    round(c,x+33,y+h-25,w-66,7,3.5f,0x57ffffff);
    round(c,x+33,y+h-25,(float)((w-66)*item.progress()),7,3.5f,0xfff1edf0);
   }
   line(Color.argb(Math.round(79+83*lift),231,223,234),1.4f);
   c.drawRoundRect(x+.7f,y+.7f,x+w-.7f,y+h-.7f,28,28,p);
  }
  void grid(Canvas c){
   text(c,page==1?"Все приложения":"Источники сигнала",242,190,47,-1,Paint.Align.LEFT);
   int n=visibleCount();
   if(n==0){text(c,"Нет доступных элементов",242,310,30,0xffbbb6b1,Paint.Align.LEFT);return;}
   for(int j=0;j<n;j++){int i=offset+j;float x=242+(j%4)*412,y=245+(j/4)*228;tile(c,x,y,390,202,j+4);
    if(page==1){ResolveInfo a=apps.get(i);int k=Arrays.asList(PACKAGES).indexOf(a.activityInfo.packageName);
     if(k>=0&&k<3)logo(c,appMarks[k],x+195,y+75,156,76);else{Drawable d=appIcons.get(i);if(d!=null){d.setBounds((int)x+151,(int)y+31,(int)x+239,(int)y+119);d.draw(c);}else symbol(c,1,x+195,y+75,1.3f);}
     fit(c,appLabels.get(i),x+195,y+166,26,350,-1);
    }else{String label=inputName(sources.get(i));symbol(c,label.toLowerCase(Locale.ROOT).contains("playstation")?4:2,x+195,y+75,1.5f);fit(c,label,x+195,y+166,26,350,-1);}
   }
   if(total()>12)text(c,(offset/12+1)+" / "+((total()+11)/12)+"   •   Вверх / вниз",1870,1000,23,0xffbcb5ae,Paint.Align.RIGHT);
  }
  float themeMix=1;
  double focusEase=1;
  void drawScene(Canvas c,long now){
   focusEase=MotionSpec.easing(now-focusAt);
   themeMix=previousTheme==null?1:Math.min(1,(now-themeAt)/1300f);
   themeMix=themeMix*themeMix*(3-2*themeMix);
   if(themeMix>=1)previousTheme=null;
   c.drawColor(night?0xff171116:0xff9a8d9f);c.save();float scale=Math.min(c.getWidth()/1920f,c.getHeight()/1080f);c.translate((c.getWidth()-1920*scale)/2,(c.getHeight()-1080*scale)/2);c.scale(scale,scale);
   lighting(c,previousTheme,255);
   lighting(c,currentTheme,Math.round(themeMix*255));
   if(previousTheme!=null)reflection(c,previousTheme.dark?nightRidges:dayRidges,Math.round((1-themeMix)*255));
   reflection(c,night?nightRidges:dayRidges,Math.round(themeMix*255));
   sidebar(c);clock(c);
   if(page==0)home(c);else grid(c);c.restore();
  }
  void activate(){
   if(focus<4){switchPage(focus);return;}int n=focus-4;
   if(page==0){if(n<4)openPackage(PACKAGES[n]);else if(n==4)playstation();else if(n==5)openPackage("com.android.vending");else if(n==6)clean();else{List<ContinueRow.Item> row=ContinueRow.visible(history,historyOffset);if(n>=7&&n-7<row.size()){ContinueRow.Item item=row.get(n-7);launch(WatchNextReader.intentFor(item.pkg,item.uri));}}}
   else if(page==1){int i=offset+n;if(i<apps.size()){ResolveInfo app=apps.get(i);launch(new Intent(Intent.ACTION_MAIN).setClassName(app.activityInfo.packageName,app.activityInfo.name));}}
   else if(page==2){int i=offset+n;if(i<sources.size()){
    TvInputInfo input=sources.get(i);
    if(openInput(input)&&choosePlaystationInput){
     getPreferences(0).edit().putString("playstationInput",input.getId()).apply();
     choosePlaystationInput=false;
    }
   }}
  }
  @Override public boolean onKeyDown(int k,KeyEvent e){
   if(k>=19&&k<=22){
    if(page==0&&focus>=11){if(k==22&&focus==10+Math.min(3,history.size())&&historyOffset+3<history.size()){historyOffset++;loadVisibleArt();invalidate();return true;}if(k==21&&focus==11&&historyOffset>0){historyOffset--;loadVisibleArt();invalidate();return true;}}
    int next=Navigation.move(focus,k,rows(),page);
    if(next==focus&&page!=0&&focus>=4){
     if(k==20&&offset+12<total()){offset+=12;focus=4;invalidate();return true;}
     if(k==19&&offset>0){offset-=12;focus=4+Math.max(0,visibleCount()-4);invalidate();return true;}
    }
    if(next!=focus){prevFocus=focus;focus=next;focusAt=SystemClock.uptimeMillis();if(page==0&&focus>=4&&focus<=10)setContentDescription(actionLabels[focus-4]);}invalidate();return true;
   }
   if(k==23||k==66||k==160){if(e.getRepeatCount()==0)activate();return true;}
   return super.onKeyDown(k,e);
  }
 }
}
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
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
  immersive();
  String saved=getPreferences(0).getString("recent","");
  for(String p:saved.split(","))if(Arrays.asList(PACKAGES).contains(p)&&!recent.contains(p))recent.add(p);
  home=new HomeView();setContentView(home);home.requestFocus();
 }
 private void immersive(){getWindow().getDecorView().setSystemUiVisibility(5894);}
 @Override public void onResume(){super.onResume();resumed=true;immersive();if(home!=null){home.refresh();home.invalidate();}}
 @Override public void onPause(){resumed=false;if(home!=null)home.removeCallbacks(home.tick);super.onPause();}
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
 private class HomeView extends View {
  final Paint p=new Paint(3); final RectF rect=new RectF(); final Bitmap bg;
  final ArrayList<ResolveInfo> apps=new ArrayList<>(); final ArrayList<Drawable> appIcons=new ArrayList<>(); final ArrayList<TvInputInfo> sources=new ArrayList<>();
  final String[] rail={"Главная","Приложения","Входы","Настройки"};
  final Runnable tick=()->{if(resumed&&hasWindowFocus())invalidate();};
  final long started=SystemClock.uptimeMillis(); int page=0,focus=4,offset=0;
  HomeView(){
   super(MainActivity.this);setFocusable(true);setFocusableInTouchMode(true);
   BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=getResources().getDisplayMetrics().widthPixels>=3000?1:2;o.inScaled=false;
   Bitmap b=null;try{b=BitmapFactory.decodeResource(getResources(),R.drawable.scene4k,o);}catch(OutOfMemoryError ignored){}bg=b;
  }
  void refresh(){
   PackageManager pm=getPackageManager();apps.clear();appIcons.clear();Set<String> seen=new HashSet<>();
   for(String category:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER}){
    for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category),0)){
     String pkg=r.activityInfo.packageName;
     if(pkg.equals(getPackageName())||pkg.equals("local.sony.home")||pkg.equals("com.google.android.tvlauncher"))continue;
     if(seen.add(pkg))apps.add(r);
    }
   }
   apps.sort((a,b)->a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
   for(ResolveInfo r:apps){Drawable d=null;try{d=r.loadIcon(pm);}catch(Exception ignored){}appIcons.add(d);}
   sources.clear();sources.addAll(inputs());if(offset>=total())offset=0;if(focus>=4+visibleCount())focus=page;
  }
  int total(){return page==1?apps.size():page==2?sources.size():0;}
  int visibleCount(){return page==0?4+recent.size()+2:Math.min(12,Math.max(0,total()-offset));}
  int[] rows(){if(page==0)return new int[]{4,recent.size(),2};int n=visibleCount();return new int[]{Math.min(4,n),Math.min(4,Math.max(0,n-4)),Math.min(4,Math.max(0,n-8))};}
  void switchPage(int n){if(n==3){launch(new Intent(Settings.ACTION_SETTINGS));return;}page=n;offset=0;focus=n;refresh();invalidate();}
  void solid(int c){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(c);p.setStrokeWidth(1);}
  void line(int c,float w){solid(c);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
  void text(Canvas c,String s,float x,float y,float size,int color,Paint.Align a){solid(color);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));p.setTextAlign(a);p.setTextSize(size);c.drawText(s,x,y,p);}
  void fit(Canvas c,String s,float x,float y,float size,float width,int color){solid(color);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));p.setTextSize(size);if(p.measureText(s)>width){while(s.length()>1&&p.measureText(s+"…")>width)s=s.substring(0,s.length()-1);s+="…";}text(c,s,x,y,size,color,Paint.Align.CENTER);}
  void round(Canvas c,float x,float y,float w,float h,float r,int col){solid(col);c.drawRoundRect(x,y,x+w,y+h,r,r,p);}
  void tile(Canvas c,float x,float y,float w,float h,int n){
   boolean f=n==focus;
   if(f){for(int i=12;i>=2;i-=2){line(Color.argb(7+(12-i)*2,245,209,174),i*2);c.drawRoundRect(x,y,x+w,y+h,28,28,p);}}
   solid(-1);p.setShader(new LinearGradient(x,y,x+w,y+h,f?0xe0524942:0xb72d2b2b,f?0xe0242427:0xd017181b,Shader.TileMode.CLAMP));c.drawRoundRect(x,y,x+w,y+h,28,28,p);
   line(f?0xffffe6ce:0x335e5e62,f?3:1.3f);c.drawRoundRect(x,y,x+w,y+h,28,28,p);solid(-1);
  }
  void path(Canvas c,float[] a){Path q=new Path();q.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)q.lineTo(a[i],a[i+1]);c.drawPath(q,p);}
  void symbol(Canvas c,int kind,float x,float y,float scale){
   c.save();c.translate(x,y);c.scale(scale,scale);line(0xffe6e2de,3.8f);
   switch(kind){
    case 0:path(c,new float[]{-19,0,0,-18,19,0,15,0,15,19,5,19,5,7,-5,7,-5,19,-15,19,-15,0,-19,0});break;
    case 1:for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++){solid(0xffe6e2de);c.drawRoundRect(a*13-3,b*13-3,a*13+3,b*13+3,2,2,p);}break;
    case 2:c.drawRoundRect(-21,-14,21,11,4,4,p);c.drawLine(-10,18,10,18,p);c.drawLine(0,11,0,18,p);break;
    case 3:for(int i=0;i<8;i++){c.save();c.rotate(i*45);c.drawLine(0,-15,0,-22,p);c.restore();}c.drawCircle(0,0,15,p);c.drawCircle(0,0,6,p);break;
    case 4:c.drawRoundRect(-26,-15,26,15,9,9,p);c.drawLine(-17,0,-5,0,p);c.drawLine(-11,-6,-11,6,p);c.drawCircle(12,-5,2,p);c.drawCircle(19,3,2,p);break;
    case 5:path(c,new float[]{-19,-7,18,-7,13,19,-14,19,-19,-7});c.drawLine(-10,-13,10,-13,p);c.drawLine(0,-13,0,-20,p);c.drawLine(-6,0,-4,12,p);c.drawLine(6,0,4,12,p);break;
    case 6:c.drawCircle(0,0,23,p);c.drawOval(-10,-23,10,23,p);c.drawLine(-23,0,23,0,p);break;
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
   if(bg!=null){solid(-1);c.drawBitmap(bg,null,new RectF(0,0,1920,1080),p);}
   float phase=(SystemClock.uptimeMillis()-started)%80000L/80000f;double a=phase*Math.PI*2;
   float x=(float)(1040+420*Math.sin(a)),y=(float)(145+42*Math.sin(a+.8));
   float strength=(float)(.65+.35*Math.cos(a));
   glow(c,x,y,340,(int)(57*strength));glow(c,1660-(x-1040)*.35f,882,310,(int)(42*(1.15-strength*.5)));
  }
  void glow(Canvas c,float x,float y,float r,int alpha){
   solid(-1);p.setShader(new RadialGradient(x,y,r,new int[]{Color.argb(alpha,244,189,136),Color.argb(alpha/4,244,189,136),0},new float[]{0,.45f,1},Shader.TileMode.CLAMP));c.drawCircle(x,y,r,p);p.setShader(null);
  }
  void sidebar(Canvas c){
   round(c,38,190,108,700,45,0xa9141517);
   for(int i=0;i<4;i++){float y=242+i*114;if(focus==i||page==i){round(c,53,y-37,78,78,20,focus==i?0xff78665a:0x66544c45);if(focus==i){line(0xffeedac4,2);c.drawRoundRect(53,y-37,131,y+41,20,20,p);}}symbol(c,i,92,y+2,1.12f);}
   text(c,rail[Math.min(3,focus<4?focus:page)],92,858,14,0xffddd7d0,Paint.Align.CENTER);
  }
  void home(Canvas c){
   int n=4;float left=242, gap=22, w=390;
   for(int i=0;i<4;i++){float x=left+i*(w+gap);tile(c,x,222,w,218,n++);brand(c,i,x+w/2,304,1.04f);text(c,NAMES[i],x+w/2,400,29,0xfff3efeb,Paint.Align.CENTER);}
   text(c,"Н Е Д А В Н Е Е",left,497,19,0xffb7afa8,Paint.Align.LEFT);
   if(recent.isEmpty()){text(c,"Последние запущенные приложения появятся здесь",left,605,27,0xffa6a09b,Paint.Align.LEFT);}
   else{float rw=527;for(int i=0;i<recent.size();i++){float x=left+i*(rw+22);tile(c,x,524,rw,192,n++);int k=Arrays.asList(PACKAGES).indexOf(recent.get(i));if(k>=0){brand(c,k,x+rw/2,594,.95f);text(c,NAMES[k],x+rw/2,672,28,-1,Paint.Align.CENTER);}}}
   text(c,"Б Ы С Т Р Ы Й   Д О С Т У П",left,783,19,0xffb7afa8,Paint.Align.LEFT);
   tile(c,left,811,278,132,n++);symbol(c,4,left+139,853,1.05f);text(c,"PlayStation 5",left+139,917,24,-1,Paint.Align.CENTER);
   tile(c,left+300,811,278,132,n);symbol(c,5,left+439,853,1.05f);text(c,"Очистить память",left+439,917,23,-1,Paint.Align.CENTER);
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
  @Override protected void onDraw(Canvas c){
   super.onDraw(c);c.drawColor(0xff101113);c.save();float scale=Math.min(getWidth()/1920f,getHeight()/1080f);c.translate((getWidth()-1920*scale)/2,(getHeight()-1080*scale)/2);c.scale(scale,scale);
   lighting(c);sidebar(c);text(c,new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date()),1870,103,37,0xffe9e5e1,Paint.Align.RIGHT);
   if(page==0)home(c);else grid(c);c.restore();
   removeCallbacks(tick);if(resumed&&hasWindowFocus())postDelayed(tick,67);
  }
  void activate(){
   if(focus<4){switchPage(focus);return;}int n=focus-4;
   if(page==0){if(n<4)openPackage(PACKAGES[n]);else if(n<4+recent.size())openPackage(recent.get(n-4));else if(n==4+recent.size())playstation();else clean();}
   else if(page==1){int i=offset+n;if(i<apps.size())openPackage(apps.get(i).activityInfo.packageName);}
   else if(page==2){int i=offset+n;if(i<sources.size())openInput(sources.get(i));}
  }
  @Override public boolean onKeyDown(int k,KeyEvent e){
   if(k>=19&&k<=22){
    int next=Navigation.move(focus,k,rows(),page);
    if(next==focus&&page!=0&&focus>=4){
     if(k==20&&offset+12<total()){offset+=12;focus=4;invalidate();return true;}
     if(k==19&&offset>0){offset-=12;focus=4+Math.max(0,visibleCount()-4);invalidate();return true;}
    }
    focus=next;invalidate();return true;
   }
   if(k==23||k==66||k==160){if(e.getRepeatCount()==0)activate();return true;}
   return super.onKeyDown(k,e);
  }
 }
}
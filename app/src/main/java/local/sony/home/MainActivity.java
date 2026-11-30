package local.sony.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
 private static final String[] PACKAGES={"com.google.android.youtube.tv","com.vk.tv","ru.rt.video.app.tv","com.phlox.tvwebbrowser"};
 private HomeView home;
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);getWindow().getDecorView().setSystemUiVisibility(5894);home=new HomeView();setContentView(home);home.requestFocus();}
 @Override public void onResume(){super.onResume();if(home!=null){home.reloadIcons();home.invalidate();}}
 @Override public boolean onKeyDown(int k,KeyEvent e){if(k==KeyEvent.KEYCODE_BACK){home.focus=0;home.invalidate();return true;}return super.onKeyDown(k,e);}
 private void notice(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 private void launch(Intent i){try{if(i==null)throw new IllegalArgumentException();startActivity(i);}catch(Exception e){notice("Приложение или функция недоступны");}}
 private void openPackage(String p){PackageManager m=getPackageManager();Intent i=m.getLeanbackLaunchIntentForPackage(p);if(i==null)i=m.getLaunchIntentForPackage(p);launch(i);}
 private void allApps(){Intent q=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);PackageManager m=getPackageManager();List<ResolveInfo> list=m.queryIntentActivities(q,0);list.sort((a,b)->a.loadLabel(m).toString().compareToIgnoreCase(b.loadLabel(m).toString()));ArrayList<ResolveInfo> filtered=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();for(ResolveInfo r:list){if(!r.activityInfo.packageName.equals(getPackageName())){filtered.add(r);labels.add(r.loadLabel(m).toString());}}new AlertDialog.Builder(this).setTitle("Приложения").setItems(labels.toArray(new String[0]),(d,n)->{ResolveInfo r=filtered.get(n);launch(new Intent(Intent.ACTION_MAIN).setClassName(r.activityInfo.packageName,r.activityInfo.name).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER));}).show();}
 private void inputs(){TvInputManager m=(TvInputManager)getSystemService(TV_INPUT_SERVICE);if(m==null){notice("Входы недоступны");return;}ArrayList<TvInputInfo> list=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();for(TvInputInfo info:m.getTvInputList()){if(info.isPassthroughInput()){list.add(info);labels.add(info.loadLabel(this).toString());}}if(list.isEmpty()){notice("HDMI-входы не найдены");return;}new AlertDialog.Builder(this).setTitle("Входы").setItems(labels.toArray(new String[0]),(d,n)->launch(new Intent(Intent.ACTION_VIEW,TvContract.buildChannelUriForPassthroughInput(list.get(n).getId())))).show();}
 private void activate(int n){if(n<4)openPackage(PACKAGES[n]);else if(n==4)inputs();else if(n==5)openPackage("com.android.vending");else if(n==6)allApps();else launch(new Intent(Settings.ACTION_SETTINGS));}
 private class HomeView extends View {
  private final Paint p=new Paint(3); private final RectF rect=new RectF(); private final Drawable[] icons=new Drawable[3]; private final Bitmap background; int focus=0;
  private final String[] labels={"YouTube","VK Видео","RUTUBE","Браузер","HDMI","Google Play","Приложения","Настройки"};
  HomeView(){super(MainActivity.this);setFocusable(true);setFocusableInTouchMode(true);background=BitmapFactory.decodeResource(getResources(),local.sony.home.R.drawable.backdrop);reloadIcons();}
  void reloadIcons(){for(int i=0;i<3;i++){try{icons[i]=getPackageManager().getApplicationIcon(PACKAGES[i]);}catch(Exception e){icons[i]=null;}}}
  private void fill(int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);}
  private void text(Canvas c,String s,float x,float y,float size,int color,Paint.Align a){fill(color);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextAlign(a);p.setTextSize(size);c.drawText(s,x,y,p);}
  @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();float scale=Math.min(getWidth()/1920f,getHeight()/1080f);c.drawColor(0xff141517);c.translate((getWidth()-1920*scale)/2,(getHeight()-1080*scale)/2);c.scale(scale,scale);fill(-1);if(background!=null)c.drawBitmap(background,null,new RectF(0,0,1920,1080),p);text(c,new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date()),1818,105,43,0xffeeeeee,Paint.Align.RIGHT);
   text(c,"Приложения",96,339,28,0xffc1c3c6,Paint.Align.LEFT);
   for(int i=0;i<8;i++){float x=96+(i%4)*440,y=i<4?380:750,w=i<4?408:408,h=i<4?240:126;boolean selected=focus==i;rect.set(x,y,x+w,y+h);fill(selected?0xe0444548:0xbf24262a);c.drawRoundRect(rect,26,26,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(selected?3:1.2f);p.setColor(selected?0xfff0f0f0:0xff54565a);c.drawRoundRect(rect,26,26,p);p.setStyle(Paint.Style.FILL);
    if(i<4){float cx=x+w/2;if(i<3&&icons[i]!=null){icons[i].setBounds((int)cx-54,(int)y+33,(int)cx+54,(int)y+141);icons[i].draw(c);}else if(i==3){globe(c,cx,y+86);}else text(c,labels[i].substring(0,1),cx,y+119,82,0xfff4f4f4,Paint.Align.CENTER);text(c,labels[i],cx,y+192,34,0xfff5f5f5,Paint.Align.CENTER);}else{text(c,labels[i],x+w/2,y+77,30,0xffe6e6e6,Paint.Align.CENTER);}
   }c.restore();postInvalidateDelayed(30000);}
  private void globe(Canvas c,float x,float y){fill(0xffeeeeee);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);c.drawCircle(x,y,47,p);c.drawOval(x-21,y-47,x+21,y+47,p);c.drawLine(x-47,y,x+47,y,p);p.setStyle(Paint.Style.FILL);}
  @Override public boolean onKeyDown(int k,KeyEvent e){if(k>=19&&k<=22){focus=Navigation.move(focus,k);invalidate();return true;}if(k==23||k==66||k==160){if(e.getRepeatCount()==0)activate(focus);return true;}return super.onKeyDown(k,e);}
 }
}
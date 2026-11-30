package local.sony.home;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import java.util.*;
/** Run read() on a worker thread. No fabricated history or external service. */
final class WatchNextReader {
 static final Uri CONTENT_URI=Uri.parse("content://android.media.tv/watch_next_program");
 static final String PERMISSION="android.permission.READ_TV_LISTINGS";
 private static final Set<String> ALLOWED=new HashSet<>(Arrays.asList("com.google.android.youtube.tv","com.vk.tv","ru.rt.video.app.tv"));
 static List<ContinueRow.Item> read(Context c){
  ArrayList<ContinueRow.Item> out=new ArrayList<>();
  if(c.checkSelfPermission(PERMISSION)!=PackageManager.PERMISSION_GRANTED)return out;
  try(Cursor q=c.getContentResolver().query(CONTENT_URI,null,null,null,null)){
   if(q==null)return null;
   while(q.moveToNext()){
    String pkg=str(q,"package_name"),uri=str(q,"intent_uri"),title=str(q,"title");
    if(!ALLOWED.contains(pkg)||num(q,"browsable",1)==0||num(q,"watch_next_type",-1)!=0)continue;
    if(uri==null||title==null||intentFor(pkg,uri)==null)continue;
    String art=str(q,"thumbnail_uri");if(art==null)art=str(q,"poster_art_uri");
    out.add(new ContinueRow.Item(pkg,uri,title,art,num(q,"last_engagement_time_utc_millis",0),num(q,"last_playback_position_millis",-1),num(q,"duration_millis",-1)));
   }
  }catch(RuntimeException ignored){return null;}
  return ContinueRow.sorted(out);
 }
 static Intent intentFor(String pkg,String uri){
  if(!ALLOWED.contains(pkg)||uri==null)return null;
  try{
   Intent i=Intent.parseUri(uri,Intent.URI_INTENT_SCHEME);
   if(i.getComponent()!=null&&!pkg.equals(i.getComponent().getPackageName()))return null;
   if(i.getPackage()!=null&&!pkg.equals(i.getPackage()))return null;
   i.setSelector(null);i.setClipData(null);i.setPackage(pkg);i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);return i;
  }catch(Exception e){return null;}
 }
 private static String str(Cursor c,String n){int i=c.getColumnIndex(n);return i<0||c.isNull(i)?null:c.getString(i);}
 private static long num(Cursor c,String n,long fallback){int i=c.getColumnIndex(n);return i<0||c.isNull(i)?fallback:c.getLong(i);}
}
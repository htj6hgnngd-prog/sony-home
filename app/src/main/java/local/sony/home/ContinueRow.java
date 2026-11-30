package local.sony.home;
import java.util.*;
final class ContinueRow {
 static final int WINDOW=3;
 static final class Item {
  final String pkg,uri,title,art; final long time,position,duration;
  Item(String pkg,String uri,String title,String art,long time,long position,long duration){this.pkg=pkg;this.uri=uri;this.title=title;this.art=art;this.time=time;this.position=position;this.duration=duration;}
  double progress(){return duration<=0||position<0?-1:Math.min(1,position/(double)duration);}
 }
 static List<Item> sorted(Collection<Item> raw){
  ArrayList<Item> items=new ArrayList<>(raw);items.sort((a,b)->Long.compare(b.time,a.time));
  Set<String> seen=new HashSet<>();ArrayList<Item> result=new ArrayList<>();
  for(Item i:items)if(i.pkg!=null&&i.uri!=null&&!i.uri.isEmpty()&&i.title!=null&&!i.title.trim().isEmpty()&&seen.add(i.pkg+"\n"+i.uri))result.add(i);
  return Collections.unmodifiableList(result);
 }
 static boolean sameContents(List<Item> a,List<Item> b){
  if(a.size()!=b.size())return false;
  for(int n=0;n<a.size();n++){Item x=a.get(n),y=b.get(n);
   if(!Objects.equals(x.pkg,y.pkg)||!Objects.equals(x.uri,y.uri)||!Objects.equals(x.title,y.title)||!Objects.equals(x.art,y.art)||x.time!=y.time||x.position!=y.position||x.duration!=y.duration)return false;
  }
  return true;
 }
 static List<Item> visible(List<Item> items,int offset){int start=Math.max(0,Math.min(offset,Math.max(0,items.size()-WINDOW)));return items.subList(start,Math.min(items.size(),start+WINDOW));}
}
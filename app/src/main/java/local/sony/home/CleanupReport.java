package local.sony.home;
import java.util.Set;
final class CleanupReport {
 static int noLongerVisible(Set<String> before,Set<String> after){
  if(before==null||after==null||before.isEmpty())return -1;
  int count=0;for(String pkg:before)if(!after.contains(pkg))count++;return count;
 }
 static String message(int attempts,Set<String> before,Set<String> after,long memoryBefore,long memoryAfter){
  if(attempts==0)return "Нет доступных для закрытия приложений: нечего закрывать";
  int gone=noLongerVisible(before,after);
  String result=gone>0?"Приложений больше не видно: "+gone+" из "+before.size():
      gone==0?"Видимые приложения остались запущены":"Закрытие процессов не подтверждено системой";
  if(memoryBefore>=0&&memoryAfter>=0)
   result+=". Доступно ОЗУ: "+(memoryBefore/1048576)+" → "+(memoryAfter/1048576)+" МБ";
  return result;
 }
}

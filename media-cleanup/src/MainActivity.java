package local.sony.mediacleanup;
import android.app.Activity;
import android.app.ActivityManager;
import android.os.Bundle;
import android.content.pm.ApplicationInfo;
import android.widget.Toast;
import java.util.*;
public final class MainActivity extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        String report="Очистка недоступна";
        try{
            ActivityManager am=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
            List<String> installed=new ArrayList<>();
            for(ApplicationInfo info:getPackageManager().getInstalledApplications(0))if(info.enabled)installed.add(info.packageName);
            Set<String> visible=new HashSet<>();
            List<ActivityManager.RunningAppProcessInfo> running=am.getRunningAppProcesses();
            if(running!=null)for(ActivityManager.RunningAppProcessInfo p:running)
                if(p.importance<=ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE&&p.pkgList!=null)visible.addAll(Arrays.asList(p.pkgList));
            Set<String> targets=Targets.select(installed,visible);
            int attempts=0;
            for(String target:targets)try{am.killBackgroundProcesses(target);attempts++;}catch(RuntimeException ignored){}
            report=attempts==0&&!targets.isEmpty()?"Android не разрешил закрыть приложения":Targets.report(attempts);
        }catch(RuntimeException e){android.util.Log.e("MediaCleanup","Cleanup unavailable",e);}
        Toast.makeText(this,report,Toast.LENGTH_LONG).show();
        finish();
    }
}
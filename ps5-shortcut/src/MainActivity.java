package local.sony.ps5shortcut;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.media.tv.TvInputManager;
import android.media.tv.TvInputInfo;
import android.media.tv.TvContract;
import android.widget.Toast;
import java.util.*;
public final class MainActivity extends Activity {
    private static String text(CharSequence s){return s==null?"":s.toString();}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        try {
            TvInputManager manager=(TvInputManager)getSystemService(TV_INPUT_SERVICE);
            List<PortSelector.Input> ports=new ArrayList<>();
            for(TvInputInfo info:manager.getTvInputList()){
                if(info.getType()!=TvInputInfo.TYPE_HDMI || info.getParentId()!=null)continue;
                ports.add(new PortSelector.Input(info.getId(),text(info.loadLabel(this)),text(info.loadCustomLabel(this)),info.isHidden(this)));
            }
            String id=PortSelector.choose(ports);
            if(id==null)Toast.makeText(this,"Не удалось однозначно определить HDMI 3",Toast.LENGTH_LONG).show();
            else startActivity(new Intent(Intent.ACTION_VIEW,TvContract.buildChannelUriForPassthroughInput(id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }catch(Exception e){
            android.util.Log.e("PS5Shortcut","HDMI 3 unavailable",e);
            Toast.makeText(this,"Не удалось открыть HDMI 3",Toast.LENGTH_LONG).show();
        }finally{finish();}
    }
}

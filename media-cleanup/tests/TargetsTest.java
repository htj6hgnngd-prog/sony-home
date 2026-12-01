package local.sony.mediacleanup;
import java.util.*;
class TargetsTest {
    public static void main(String[] args){
        Set<String> selected=Targets.select(Arrays.asList("com.google.android.youtube.tv","ru.rutube.app.tv","com.phlox.tvwebbrowser","com.vk.tv","com.android.tv.settings","io.github.mdrzn.cleanframetv.ru","com.android.vending","ru.rt.video.app.tv"),Arrays.asList("com.google.android.youtube.tv"));
        if(!selected.equals(new HashSet<>(Arrays.asList("ru.rutube.app.tv","com.phlox.tvwebbrowser","com.vk.tv"))))throw new AssertionError(selected);
        if(!Targets.select(Collections.emptyList(),Collections.emptyList()).isEmpty())throw new AssertionError();
        if(!Targets.report(2).contains("2"))throw new AssertionError();
        System.out.println("Media-only allowlist, visible app protection, truthful reporting passed");
    }
}
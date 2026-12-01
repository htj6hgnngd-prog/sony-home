package local.sony.mediacleanup;
import java.util.*;
final class Targets {
    private static final Set<String> MEDIA=new LinkedHashSet<>(Arrays.asList("com.google.android.youtube.tv","org.smarttube.stable","org.smarttube.beta","com.teamsmart.videomanager.tv","com.vk.tv","ru.rutube.app.tv","ru.rutube.app","com.phlox.tvwebbrowser"));
    static Set<String> select(Collection<String> installed,Collection<String> visible){
        Set<String> result=new LinkedHashSet<>(MEDIA);
        result.retainAll(installed);result.removeAll(visible);return result;
    }
    static String report(int attempts){
        return attempts==0?"Нет приложений для очистки":"Запрошено закрытие фоновых приложений: "+attempts;
    }
}
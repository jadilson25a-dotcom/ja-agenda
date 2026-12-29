import android.app.AlarmManager;
import android.app.PendingIntent;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** O Robolectric 3.5 não simula setAlarmClock; este registra os horários marcados. */
@Implements(AlarmManager.class)
public class AlarmeShadow {
    public static final java.util.List<Long> marcados = new java.util.ArrayList<Long>();

    @Implementation
    public void setAlarmClock(AlarmManager.AlarmClockInfo info, PendingIntent operation) {
        marcados.add(info.getTriggerTime());
    }

    @Implementation
    public void set(int tipo, long quando, PendingIntent operation) {
    }

    @Implementation
    public void cancel(PendingIntent operation) {
    }
}

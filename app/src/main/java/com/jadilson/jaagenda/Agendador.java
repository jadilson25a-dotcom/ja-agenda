package com.jadilson.jaagenda;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

/** Cuida dos alarmes e do que acontece quando a hora chega. */
public final class Agendador {
    public static final String EXTRA_ID = "id";

    private Agendador() {}

    public static boolean podeAlarmeExato(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am.canScheduleExactAlarms();
    }

    private static PendingIntent alarme(Context c, String id) {
        Intent i = new Intent(c, AlarmeReceiver.class);
        i.setData(Uri.parse("jaagenda://item/" + id));
        i.putExtra(EXTRA_ID, id);
        return PendingIntent.getBroadcast(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void marcar(Context c, Agendamento a) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = alarme(c, a.id);
        // O Android (Samsung, principalmente) limita a 500 alarmes por app. Aviso de vencimento
        // distante só ganha alarme quando chegar perto; a conferência diária cuida disso.
        if (a.origem.startsWith("vence:") && a.quando - System.currentTimeMillis() > HORIZONTE_MS) {
            am.cancel(pi);
            return;
        }
        if (podeAlarmeExato(c)) {
            PendingIntent ver = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                    PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(a.quando, ver), pi);
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.quando, pi);
        }
    }

    private static final long HORIZONTE_MS = 45L * 86400000L;

    public static final String ACAO_DIARIA = "com.jadilson.jaagenda.DIARIA";

    /** Marca a conferência dos clientes sumidos para as próximas 9h. */
    public static void marcarDiaria(Context c) {
        java.util.Calendar d = java.util.Calendar.getInstance();
        d.set(java.util.Calendar.HOUR_OF_DAY, 9);
        d.set(java.util.Calendar.MINUTE, 0);
        d.set(java.util.Calendar.SECOND, 0);
        if (d.getTimeInMillis() <= System.currentTimeMillis()) d.add(java.util.Calendar.DAY_OF_MONTH, 1);
        Intent i = new Intent(c, AlarmeReceiver.class).setAction(ACAO_DIARIA);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE))
                .set(AlarmManager.RTC_WAKEUP, d.getTimeInMillis(), pi);
    }

    public static void desmarcar(Context c, String id) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(alarme(c, id));
    }

    /** Remarca tudo (boot, atualização, troca de hora) e avisa o que passou do horário. */
    public static void reconciliar(Context c) {
        Negocio.passarParaMensal(c);
        long agora = System.currentTimeMillis();
        marcarDiaria(c);
        for (Agendamento a : Banco.todos(c)) {
            if (a.situacao != Agendamento.PENDENTE) continue;
            if (a.quando > agora) marcar(c, a);
            else chegouHora(c, a.id);
        }
    }

    public static synchronized void chegouHora(Context c, String id) {
        Agendamento a = Banco.buscar(c, id);
        long agora = System.currentTimeMillis();
        if (a == null || a.situacao != Agendamento.PENDENTE) return;
        if (a.quando > agora + 60000L) {  // alarme antigo: a data foi mudada
            marcar(c, a);
            return;
        }
        boolean atrasada = agora - a.quando > Regras.TOLERANCIA_MS;
        Agendamento vez = a;
        // Vencimento mensal anda pela data do vencimento (e troca a data no texto), não pela do aviso.
        boolean vencimento = a.origem.startsWith("vence:") && a.repetir == Regras.TODO_MES;
        long depoisDe = Math.max(agora + 60000L, a.quando);
        long proxima = vencimento ? -1 : Regras.proximaOcorrencia(a.base, a.repetir, depoisDe);
        if (vencimento || proxima > 0) {
            // A repetida continua em Pendentes; esta vez vira um item próprio.
            vez = Banco.buscar(c, id);
            vez.id = null;
            vez.repetir = Regras.UMA_VEZ;
            vez.base = vez.quando;
            if (vencimento) Negocio.proximoMes(a, depoisDe);
            else a.quando = proxima;
            Banco.salvar(c, a);
            marcar(c, a);
        }
        vez.situacao = Agendamento.AGUARDANDO;
        vez.detalhe = "";
        Banco.salvar(c, vez);

        if (atrasada) {
            Avisos.pedirToque(c, vez, "Passou do horário. Toque para enviar.");
        } else if (!vez.automatico) {
            Avisos.pedirToque(c, vez, "Está na hora. Toque para abrir a conversa.");
        } else if (!ServicoEnvio.enviar(vez.id)) {
            Avisos.pedirToque(c, vez, "Não consegui enviar sozinho. Toque para enviar.");
        }
    }
}

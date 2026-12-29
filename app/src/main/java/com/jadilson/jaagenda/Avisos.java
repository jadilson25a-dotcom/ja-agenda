package com.jadilson.jaagenda;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

public final class Avisos {
    private static final String CANAL = "envios";

    private Avisos() {}

    private static void mostrar(Context c, String id, String titulo, String texto, PendingIntent toque) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CANAL, "Mensagens agendadas",
                    NotificationManager.IMPORTANCE_HIGH));
            b = new Notification.Builder(c, CANAL);
        } else {
            b = new Notification.Builder(c)
                    .setPriority(Notification.PRIORITY_HIGH)
                    .setDefaults(Notification.DEFAULT_ALL);
        }
        b.setSmallIcon(R.drawable.ic_aviso)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setStyle(new Notification.BigTextStyle().bigText(texto))
                .setContentIntent(toque)
                .setAutoCancel(true);
        nm.notify(id, 1, b.build());
    }

    /** Notificação que, tocada, leva direto para o envio. */
    public static void pedirToque(Context c, Agendamento a, String texto) {
        Intent i = new Intent(c, DisparoActivity.class);
        i.setData(Uri.parse("jaagenda://enviar/" + a.id));
        i.putExtra(Agendador.EXTRA_ID, a.id);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        mostrar(c, a.id, a.nome, texto, pi);
    }

    public static void resultado(Context c, Agendamento a, String texto) {
        PendingIntent pi = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        mostrar(c, a.id, a.nome, texto, pi);
    }

    public static void sumidos(Context c, int quantos) {
        Intent i = new Intent(c, MainActivity.class);
        i.setData(Uri.parse("jaagenda://sumidos"));
        i.putExtra(MainActivity.EXTRA_ABA, MainActivity.CLIENTES);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        mostrar(c, "sumidos", "Clientes sumidos", quantos == 1 ? "1 cliente não aparece há 30 dias ou mais."
                : quantos + " clientes não aparecem há 30 dias ou mais.", pi);
    }

    public static void apagar(Context c, String id) {
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(id, 1);
    }
}

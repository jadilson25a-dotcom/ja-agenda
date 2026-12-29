package com.jadilson.jaagenda;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmeReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Agendador.ACAO_DIARIA.equals(intent.getAction())) {
            Negocio.conferirSumidos(context);
            Agendador.reconciliar(context);  // também marca a próxima conferência
            return;
        }
        String id = intent.getStringExtra(Agendador.EXTRA_ID);
        if (id != null) Agendador.chegouHora(context, id);
    }
}

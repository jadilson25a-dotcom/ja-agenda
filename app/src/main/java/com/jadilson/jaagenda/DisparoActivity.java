package com.jadilson.jaagenda;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * Tela invisível: acende a tela (se não houver senha) e abre a conversa.
 * Também é o destino do toque na notificação e do botão "Enviar agora".
 */
public class DisparoActivity extends Activity {
    private boolean feito;
    private boolean telaApagada;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        telaApagada = !((PowerManager) getSystemService(Context.POWER_SERVICE)).isInteractive();
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && km.isKeyguardLocked()) {
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override
                public void onDismissSucceeded() {
                    seguir();
                }

                @Override
                public void onDismissCancelled() {
                    finish();
                }

                @Override
                public void onDismissError() {
                    seguir();
                }
            });
        } else {
            if (Build.VERSION.SDK_INT < 26) {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
            }
            seguir();
        }
    }

    private void seguir() {
        if (feito) return;
        feito = true;
        // Com a tela apagada, dá um tempo para ela acender antes de abrir a conversa.
        new Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                abrir();
            }
        }, telaApagada ? 1500L : 0L);
    }

    private void abrir() {
        String id = getIntent().getStringExtra(Agendador.EXTRA_ID);
        Agendamento a = id == null ? null : Banco.buscar(this, id);
        if (a == null || a.situacao == Agendamento.ENVIADA) {
            finish();
            return;
        }
        Avisos.apagar(this, a.id);
        if (!WhatsApp.instalado(this, a.pacote)) {
            falhar(a, WhatsApp.nome(a.pacote) + " não está instalado neste celular.");
        } else if (a.automatico && a.situacao == Agendamento.AGUARDANDO && ServicoEnvio.ligado()) {
            // Só toca em enviar sozinho na primeira tentativa, para nunca mandar duas vezes.
            ServicoEnvio.abrirEEnviar(a.id);
        } else {
            try {
                startActivity(WhatsApp.conversa(a));
                Banco.situacao(this, a.id, Agendamento.ABERTA, "");
            } catch (ActivityNotFoundException e) {
                falhar(a, "Não consegui abrir o " + WhatsApp.nome(a.pacote) + ".");
            }
        }
        finish();
    }

    private void falhar(Agendamento a, String motivo) {
        Banco.situacao(this, a.id, Agendamento.FALHOU, motivo);
        Toast.makeText(this, motivo, Toast.LENGTH_LONG).show();
    }
}

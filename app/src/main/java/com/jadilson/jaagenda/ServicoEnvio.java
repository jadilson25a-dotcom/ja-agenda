package com.jadilson.jaagenda;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Toca no botão de enviar. Só age enquanto existe um envio agendado em andamento e só
 * se o campo de texto do WhatsApp tiver exatamente a mensagem marcada.
 */
public class ServicoEnvio extends AccessibilityService {
    private static final long LIMITE_MS = 45000L;
    private static final long CONFIRMA_MS = 8000L;
    private static final long PASSO_MS = 700L;

    private static ServicoEnvio instancia;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<String> fila = new ArrayList<String>();
    private Agendamento atual;
    private long limite;
    private long tocouEm;
    private int vistos;
    private long vistoEm;

    private final Runnable passo = new Runnable() {
        @Override
        public void run() {
            conferir();
        }
    };

    public static boolean ligado() {
        return instancia != null;
    }

    /** Chamado na hora marcada. Devolve false se o serviço não está ligado. */
    public static boolean enviar(String id) {
        final ServicoEnvio s = instancia;
        if (s == null) return false;
        Agendamento a = Banco.buscar(s, id);
        if (a == null) return false;
        KeyguardManager km = (KeyguardManager) s.getSystemService(Context.KEYGUARD_SERVICE);
        PowerManager pm = (PowerManager) s.getSystemService(Context.POWER_SERVICE);
        if (km.isKeyguardLocked() && km.isKeyguardSecure()) {
            // Com senha na tela de bloqueio nenhum app consegue enviar sozinho.
            Avisos.pedirToque(s, a, "Celular bloqueado. Desbloqueie e toque para enviar.");
        } else if (km.isKeyguardLocked() || !pm.isInteractive()) {
            Intent i = new Intent(s, DisparoActivity.class);
            i.setData(Uri.parse("jaagenda://enviar/" + id));
            i.putExtra(Agendador.EXTRA_ID, id);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            s.startActivity(i);
            // Se o Android barrar a tela, o usuário ainda fica sabendo.
            s.vigiar(id);
        } else {
            abrirEEnviar(id);
        }
        return true;
    }

    private void vigiar(final String id) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                Agendamento a = Banco.buscar(ServicoEnvio.this, id);
                boolean naFila = fila.contains(id) || (atual != null && atual.id.equals(id));
                if (a != null && a.situacao == Agendamento.AGUARDANDO && !naFila) {
                    Avisos.pedirToque(ServicoEnvio.this, a, "Não consegui abrir sozinho. Toque para enviar.");
                }
            }
        }, 20000L);
    }

    public static void abrirEEnviar(String id) {
        ServicoEnvio s = instancia;
        if (s == null) return;
        if (s.fila.contains(id) || (s.atual != null && s.atual.id.equals(id))) return;
        s.fila.add(id);
        if (s.atual == null) s.proximo();
    }

    private void proximo() {
        handler.removeCallbacks(passo);
        atual = null;
        while (atual == null && !fila.isEmpty()) {
            Agendamento a = Banco.buscar(this, fila.remove(0));
            if (a != null && a.situacao != Agendamento.ENVIADA) atual = a;
        }
        if (atual == null) return;
        tocouEm = 0;
        vistos = 0;
        limite = SystemClock.elapsedRealtime() + LIMITE_MS;
        try {
            // CLEAR_TASK: fecha uma conversa antiga que esteja aberta, para não tocar em enviar nela.
            startActivity(WhatsApp.conversa(atual).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK));
        } catch (ActivityNotFoundException e) {
            terminar(false, WhatsApp.nome(atual.pacote) + " não está instalado.");
            return;
        }
        handler.postDelayed(passo, 1500L);
    }

    private void conferir() {
        if (atual == null) return;
        handler.removeCallbacks(passo);
        long agora = SystemClock.elapsedRealtime();
        AccessibilityNodeInfo raiz = getRootInActiveWindow();
        if (raiz != null && raiz.getPackageName() != null
                && atual.pacote.contentEquals(raiz.getPackageName())) {
            AccessibilityNodeInfo campo = primeiro(raiz, atual.pacote + ":id/entry");
            if (tocouEm == 0) {
                AccessibilityNodeInfo botao = primeiro(raiz, atual.pacote + ":id/send");
                if (campo != null && botao != null && Regras.textoBate(campo.getText(), atual.mensagem)) {
                    // Só toca depois de ver a mesma coisa duas vezes, com a tela já parada.
                    if (vistos == 0) {
                        vistos = 1;
                        vistoEm = agora;
                    } else if (agora - vistoEm >= PASSO_MS
                            && botao.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        tocouEm = agora;
                    }
                } else {
                    vistos = 0;
                }
            } else if (campo != null && !Regras.textoBate(campo.getText(), atual.mensagem)) {
                terminar(true, "");
                return;
            }
        }
        if (tocouEm > 0 && agora - tocouEm > CONFIRMA_MS) {
            terminar(false, "Toquei em enviar, mas não deu para confirmar. Confira a conversa.");
        } else if (tocouEm == 0 && agora > limite) {
            terminar(false, "Não achei o botão de enviar. Confira a conversa.");
        } else {
            handler.postDelayed(passo, PASSO_MS);
        }
    }

    private static AccessibilityNodeInfo primeiro(AccessibilityNodeInfo raiz, String idDaView) {
        List<AccessibilityNodeInfo> l = raiz.findAccessibilityNodeInfosByViewId(idDaView);
        return l == null || l.isEmpty() ? null : l.get(0);
    }

    private void terminar(boolean ok, String motivo) {
        Agendamento a = atual;
        atual = null;
        handler.removeCallbacks(passo);
        Banco.situacao(this, a.id, ok ? Agendamento.ENVIADA : Agendamento.FALHOU, motivo);
        Avisos.resultado(this, a, ok ? "Mensagem enviada." : motivo);
        if (!fila.isEmpty()) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (atual == null) proximo();
                }
            }, 2000L);
        } else if (ok) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (atual == null) performGlobalAction(GLOBAL_ACTION_HOME);
                }
            }, 1500L);
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instancia = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Fora de um envio agendado os eventos são ignorados.
        if (atual != null) conferir();
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        handler.removeCallbacksAndMessages(null);
        instancia = null;
        return super.onUnbind(intent);
    }
}

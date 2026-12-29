package com.jadilson.jaagenda;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    public static final String EXTRA_ABA = "aba";
    public static final int AGENDA = 0;
    public static final int CLIENTES = 1;
    public static final int MENSAGENS = 2;
    public static final int RESUMO = 3;

    private static final Locale BR = new Locale("pt", "BR");

    private int aba = AGENDA;
    private boolean mostrandoFeitas;
    private final Calendar dia = Calendar.getInstance();
    private final Calendar mes = Calendar.getInstance();
    private String ultimo = "";
    private final Handler handler = new Handler();
    private final Runnable atualizar = new Runnable() {
        @Override
        public void run() {
            if (!retrato().equals(ultimo)) desenhar();
            handler.postDelayed(this, 2000L);
        }
    };

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        setContentView(R.layout.activity_main);
        Telas.ajustar(this, findViewById(R.id.raiz), findViewById(R.id.topo), false);
        aba = getIntent().getIntExtra(EXTRA_ABA, AGENDA);
        if (estado != null) {
            aba = estado.getInt("aba");
            mostrandoFeitas = estado.getBoolean("feitas");
            dia.setTimeInMillis(estado.getLong("dia"));
            mes.setTimeInMillis(estado.getLong("mes"));
        }
        int[] navs = {R.id.navAgenda, R.id.navClientes, R.id.navMensagens, R.id.navResumo};
        for (int i = 0; i < navs.length; i++) {
            final int destino = i;
            findViewById(navs[i]).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    aba = destino;
                    desenhar();
                    ((ScrollView) findViewById(R.id.rolagem)).scrollTo(0, 0);
                }
            });
        }
        findViewById(R.id.nova).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (aba == CLIENTES) {
                    startActivity(new Intent(MainActivity.this, ClienteActivity.class));
                } else if (aba == MENSAGENS) {
                    startActivity(new Intent(MainActivity.this, EditarActivity.class));
                } else {
                    marcar(sugestao(), null);
                }
            }
        });
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else {
            divulgarNaPrimeiraVez();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        aba = intent.getIntExtra(EXTRA_ABA, aba);
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putInt("aba", aba);
        estado.putBoolean("feitas", mostrandoFeitas);
        estado.putLong("dia", dia.getTimeInMillis());
        estado.putLong("mes", mes.getTimeInMillis());
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] permissoes, int[] respostas) {
        super.onRequestPermissionsResult(pedido, permissoes, respostas);
        divulgarNaPrimeiraVez();
    }

    private void divulgarNaPrimeiraVez() {
        SharedPreferences p = getSharedPreferences("app", MODE_PRIVATE);
        if (p.getBoolean("divulgou", false) || acessibilidadeMarcada()) return;
        p.edit().putBoolean("divulgou", true).apply();
        divulgar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Agendador.reconciliar(this);
        desenhar();  // permissões e dados podem ter mudado
        handler.postDelayed(atualizar, 2000L);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(atualizar);
    }

    private boolean acessibilidadeMarcada() {
        String ativos = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (ativos == null) return false;
        ComponentName meu = new ComponentName(this, ServicoEnvio.class);
        for (String s : ativos.split(":")) {
            if (meu.equals(ComponentName.unflattenFromString(s))) return true;
        }
        return false;
    }

    /** Muda quando qualquer coisa na tela mudaria; só então ela é redesenhada. */
    private String retrato() {
        StringBuilder s = new StringBuilder();
        for (Agendamento a : Banco.todos(this)) {
            s.append(a.id).append(':').append(a.situacao).append(':').append(a.quando).append(';');
        }
        for (Horario h : Negocio.horarios(this)) {
            s.append(h.id).append(':').append(h.situacao).append(':').append(h.inicio).append(';');
        }
        for (Cliente c : Negocio.clientes(this)) s.append(c.id).append(c.nome).append(c.vencimento).append(';');
        return s.toString();
    }

    private void desenhar() {
        ultimo = retrato();
        LinearLayout conteudo = (LinearLayout) findViewById(R.id.conteudo);
        conteudo.removeAllViews();

        int[] navs = {R.id.navAgenda, R.id.navClientes, R.id.navMensagens, R.id.navResumo};
        for (int i = 0; i < navs.length; i++) marcarAba((TextView) findViewById(navs[i]),
                ((TextView) findViewById(navs[i])).getText().toString(), i == aba);

        Button nova = (Button) findViewById(R.id.nova);
        findViewById(R.id.rodape).setVisibility(aba == RESUMO ? View.GONE : View.VISIBLE);
        nova.setText(aba == CLIENTES ? "Novo cliente" : aba == MENSAGENS ? "Agendar mensagem" : "Marcar horário");

        LinearLayout avisos = (LinearLayout) findViewById(R.id.avisos);
        if (aba == AGENDA || aba == MENSAGENS) desenharAvisos();
        else avisos.removeAllViews();

        int layout = aba == CLIENTES ? R.layout.secao_clientes : aba == MENSAGENS ? R.layout.secao_mensagens
                : aba == RESUMO ? R.layout.secao_resumo : R.layout.secao_agenda;
        getLayoutInflater().inflate(layout, conteudo, true);
        if (aba == AGENDA) desenharAgenda();
        else if (aba == CLIENTES) desenharClientes();
        else if (aba == MENSAGENS) desenharMensagens();
        else desenharResumo();
    }

    private void marcarAba(TextView v, String texto, boolean escolhida) {
        v.setText(texto);
        v.setTypeface(null, escolhida ? Typeface.BOLD : Typeface.NORMAL);
        v.setAlpha(escolhida ? 1f : 0.55f);
    }

    private void clicar(View v, final Runnable r) {
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View x) {
                r.run();
            }
        });
    }

    private String formatar(String modelo, long quando) {
        return new java.text.SimpleDateFormat(modelo, BR).format(new Date(quando));
    }

    private static boolean mesmoDia(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    // ---------------- agenda ----------------

    /** Começo sugerido no dia escolhido: próxima hora cheia se for hoje, senão 9h. */
    private long sugestao() {
        Calendar c = (Calendar) dia.clone();
        Calendar agora = Calendar.getInstance();
        if (mesmoDia(c, agora)) {
            c.setTimeInMillis(agora.getTimeInMillis());
            c.add(Calendar.HOUR_OF_DAY, 1);
        } else {
            c.set(Calendar.HOUR_OF_DAY, 9);
        }
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private void marcar(long inicio, String clienteId) {
        startActivity(new Intent(this, HorarioActivity.class)
                .putExtra(HorarioActivity.EXTRA_INICIO, inicio)
                .putExtra(HorarioActivity.EXTRA_CLIENTE, clienteId));
    }

    private void andar(Calendar c, int campo, int passo) {
        c.add(campo, passo);
        desenhar();
    }

    private void desenharAgenda() {
        List<Horario> todos = Negocio.horarios(this);
        clicar(findViewById(R.id.anterior), new Runnable() {
            @Override
            public void run() {
                andar(dia, Calendar.DAY_OF_MONTH, -7);
            }
        });
        clicar(findViewById(R.id.proximo), new Runnable() {
            @Override
            public void run() {
                andar(dia, Calendar.DAY_OF_MONTH, 7);
            }
        });
        clicar(findViewById(R.id.hoje), new Runnable() {
            @Override
            public void run() {
                dia.setTimeInMillis(System.currentTimeMillis());
                desenhar();
            }
        });
        ((TextView) findViewById(R.id.periodo)).setText(formatar("MMMM 'de' yyyy", dia.getTimeInMillis()));

        // Faixa da semana, de segunda a domingo, com a quantidade de horários em cada dia.
        Calendar d = (Calendar) dia.clone();
        d.add(Calendar.DAY_OF_MONTH, -((d.get(Calendar.DAY_OF_WEEK) + 5) % 7));
        LinearLayout semana = (LinearLayout) findViewById(R.id.semana);
        for (int i = 0; i < 7; i++) {
            int quantos = 0;
            Calendar x = Calendar.getInstance();
            for (Horario h : todos) {
                x.setTimeInMillis(h.inicio);
                if (h.ocupa() && mesmoDia(x, d)) quantos++;
            }
            TextView v = new TextView(this);
            boolean escolhido = mesmoDia(d, dia);
            v.setText(formatar("EEE", d.getTimeInMillis()).replace(".", "") + "\n" + d.get(Calendar.DAY_OF_MONTH)
                    + "\n" + (quantos == 0 ? " " : "● " + quantos));
            v.setGravity(Gravity.CENTER);
            v.setTextSize(13);
            v.setTextColor(getResources().getColor(escolhido ? android.R.color.white : R.color.texto));
            if (escolhido) v.setBackgroundResource(R.drawable.botao);
            final long quando = d.getTimeInMillis();
            clicar(v, new Runnable() {
                @Override
                public void run() {
                    dia.setTimeInMillis(quando);
                    desenhar();
                }
            });
            semana.addView(v, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1));
            d.add(Calendar.DAY_OF_MONTH, 1);
        }

        List<Horario> doDia = new ArrayList<Horario>();
        Calendar x = Calendar.getInstance();
        for (Horario h : todos) {
            x.setTimeInMillis(h.inicio);
            if (mesmoDia(x, dia)) doDia.add(h);
        }
        ((TextView) findViewById(R.id.tituloDia)).setText(formatar("EEEE, d 'de' MMMM", dia.getTimeInMillis()));
        LinearLayout lista = (LinearLayout) findViewById(R.id.dia);
        long ocupadoAte = 0;
        for (Horario h : doDia) {
            if (h.ocupa()) {
                if (ocupadoAte > 0 && h.inicio - ocupadoAte >= 15 * 60000L) livre(lista, ocupadoAte, h.inicio);
                ocupadoAte = Math.max(ocupadoAte, h.fim());
            }
            View item = getLayoutInflater().inflate(R.layout.item_horario, lista, false);
            preencherHorario(item, h);
            lista.addView(item);
        }
        if (doDia.isEmpty()) {
            TextView vazio = new TextView(this);
            vazio.setText("Dia livre.");
            vazio.setGravity(Gravity.CENTER);
            vazio.setPadding(0, 48, 0, 48);
            vazio.setTextColor(getResources().getColor(R.color.texto_suave));
            lista.addView(vazio);
        }
    }

    private void livre(LinearLayout lista, final long de, long ate) {
        TextView v = (TextView) getLayoutInflater().inflate(R.layout.item_livre, lista, false);
        v.setText("Livre das " + formatar("HH:mm", de) + " às " + formatar("HH:mm", ate) + " · toque para marcar");
        clicar(v, new Runnable() {
            @Override
            public void run() {
                marcar(de, null);
            }
        });
        lista.addView(v);
    }

    private void preencherHorario(View item, final Horario h) {
        long agora = System.currentTimeMillis();
        String[] nomes = {"Marcado", "Confirmou presença", "Atendido", "Faltou", "Cancelado"};
        int[] cores = {R.color.destaque, R.color.primaria, R.color.ok, R.color.erro, R.color.texto_suave};
        int situacao = Math.max(0, Math.min(4, h.situacao));
        item.findViewById(R.id.faixa).setBackgroundColor(getResources().getColor(cores[situacao]));
        ((TextView) item.findViewById(R.id.inicio)).setText(formatar("HH:mm", h.inicio));
        ((TextView) item.findViewById(R.id.fim)).setText(formatar("HH:mm", h.fim()));
        ((TextView) item.findViewById(R.id.nome)).setText(h.nome);
        String detalhe = h.servico;
        if (h.valor > 0) detalhe += (detalhe.isEmpty() ? "" : " · ") + Regras.formatarValor(h.valor);
        TextView d = (TextView) item.findViewById(R.id.detalhe);
        d.setText(detalhe);
        d.setVisibility(detalhe.isEmpty() ? View.GONE : View.VISIBLE);
        ((TextView) item.findViewById(R.id.situacao)).setText(nomes[situacao]
                + (Negocio.temLembrete(this, h.id) ? " · lembrete automático marcado" : ""));

        boolean ativo = h.situacao == Horario.MARCADO || h.situacao == Horario.CONFIRMADO;
        Button lembrete = (Button) item.findViewById(R.id.acao1);
        Button estado = (Button) item.findViewById(R.id.acao2);
        lembrete.setText("Lembrete");
        lembrete.setVisibility(ativo && h.inicio > agora ? View.VISIBLE : View.GONE);
        clicar(lembrete, new Runnable() {
            @Override
            public void run() {
                conversar(h.pacote, h.telefone, Negocio.textoLembrete(h));
            }
        });
        final int proxima = h.inicio <= agora && ativo ? Horario.ATENDIDO
                : h.situacao == Horario.MARCADO ? Horario.CONFIRMADO : -1;
        estado.setVisibility(proxima < 0 ? View.GONE : View.VISIBLE);
        estado.setText(proxima == Horario.ATENDIDO ? "Atendido" : "Confirmou");
        clicar(estado, new Runnable() {
            @Override
            public void run() {
                h.situacao = proxima;
                Negocio.salvarHorario(MainActivity.this, h);
                desenhar();
            }
        });
        clicar(item, new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(MainActivity.this, HorarioActivity.class)
                        .putExtra(Agendador.EXTRA_ID, h.id));
            }
        });
    }

    private void conversar(String pacote, String telefone, String texto) {
        if (!Negocio.abrirConversa(this, pacote, telefone, texto)) {
            Toast.makeText(this, WhatsApp.nome(pacote) + " não está instalado neste celular.",
                    Toast.LENGTH_LONG).show();
        }
    }

    // ---------------- clientes ----------------

    private void desenharClientes() {
        long agora = System.currentTimeMillis();
        List<Cliente> clientes = Negocio.clientes(this);
        List<Cliente> sumidos = Negocio.sumidos(this, agora);
        List<Horario> horarios = Negocio.horarios(this);
        TextView t = (TextView) findViewById(R.id.tituloSumidos);
        t.setText("Sumidos há 30 dias ou mais (" + sumidos.size() + ")");
        t.setVisibility(sumidos.isEmpty() ? View.GONE : View.VISIBLE);
        LinearLayout listaSumidos = (LinearLayout) findViewById(R.id.listaSumidos);
        for (Cliente c : sumidos) cartaoCliente(listaSumidos, c, horarios, true);

        ((TextView) findViewById(R.id.tituloClientes)).setText(clientes.isEmpty()
                ? "Nenhum cliente ainda." : "Todos os clientes (" + clientes.size() + ")");
        LinearLayout lista = (LinearLayout) findViewById(R.id.listaClientes);
        clicar(findViewById(R.id.importar), new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(MainActivity.this, ImportarActivity.class));
            }
        });
        clicar(findViewById(R.id.backup), new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(MainActivity.this, BackupActivity.class));
            }
        });
        for (Cliente c : clientes) cartaoCliente(lista, c, horarios, false);
    }

    private void cartaoCliente(LinearLayout lista, final Cliente c, List<Horario> horarios, final boolean sumido) {
        long agora = System.currentTimeMillis();
        View item = getLayoutInflater().inflate(R.layout.item_cliente, lista, false);
        ((TextView) item.findViewById(R.id.nome)).setText(c.nome);
        Calendar hoje = Calendar.getInstance();
        final boolean aniversario = c.dia == hoje.get(Calendar.DAY_OF_MONTH) && c.mes == hoje.get(Calendar.MONTH) + 1;
        StringBuilder s = new StringBuilder("+" + c.telefone);
        if (aniversario) s.append("\nAniversário hoje!");
        else if (c.dia > 0) s.append(String.format("\nAniversário: %02d/%02d", c.dia, c.mes));
        int[] vence = Lista.lerData(c.vencimento);
        if (vence != null) s.append(Lista.vigente(vence, agora) ? "\nVence: " : "\nVenceu: ").append(Lista.dataBr(vence));
        if (vence != null && !c.valorPlano.isEmpty()) s.append(" · ").append(c.valorPlano);
        long ultima = Negocio.ultimaVisita(horarios, c.id, agora);
        if (ultima > 0) s.append("\nÚltima vez: ").append(formatar("dd/MM/yyyy", ultima));
        if (!c.obs.isEmpty()) s.append("\n").append(c.obs);
        ((TextView) item.findViewById(R.id.detalhe)).setText(s);

        Button chamar = (Button) item.findViewById(R.id.acao1);
        chamar.setText(aniversario ? "Dar parabéns" : "WhatsApp");
        clicar(chamar, new Runnable() {
            @Override
            public void run() {
                String texto = aniversario
                        ? (c.textoParabens.isEmpty() ? Negocio.textoParabens(c.nome) : c.textoParabens)
                        : sumido ? Negocio.textoSumido(c.nome)
                        : "Oi, " + Regras.primeiroNome(c.nome) + "!";
                conversar(c.pacote, c.telefone, texto);
            }
        });
        Button novo = (Button) item.findViewById(R.id.acao2);
        novo.setText("Marcar horário");
        clicar(novo, new Runnable() {
            @Override
            public void run() {
                marcar(sugestao(), c.id);
            }
        });
        Button renovou = (Button) item.findViewById(R.id.renovou);
        renovou.setVisibility(vence == null ? View.GONE : View.VISIBLE);
        clicar(renovou, new Runnable() {
            @Override
            public void run() {
                Renovar.mostrar(MainActivity.this, c, new Runnable() {
                    @Override
                    public void run() {
                        desenhar();
                    }
                });
            }
        });
        clicar(item, new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(MainActivity.this, ClienteActivity.class)
                        .putExtra(Agendador.EXTRA_ID, c.id));
            }
        });
        lista.addView(item);
    }

    // ---------------- resumo ----------------

    private void desenharResumo() {
        clicar(findViewById(R.id.anterior), new Runnable() {
            @Override
            public void run() {
                mes.set(Calendar.DAY_OF_MONTH, 1);
                andar(mes, Calendar.MONTH, -1);
            }
        });
        clicar(findViewById(R.id.proximo), new Runnable() {
            @Override
            public void run() {
                mes.set(Calendar.DAY_OF_MONTH, 1);
                andar(mes, Calendar.MONTH, 1);
            }
        });
        ((TextView) findViewById(R.id.periodo)).setText(formatar("MMMM 'de' yyyy", mes.getTimeInMillis()));
        Negocio.Resumo r = Negocio.resumoDoMes(this, mes.get(Calendar.YEAR), mes.get(Calendar.MONTH),
                System.currentTimeMillis());
        ((TextView) findViewById(R.id.recebido)).setText(Regras.formatarValor(r.recebido));
        StringBuilder s = new StringBuilder();
        s.append("Atendimentos: ").append(r.atendidos);
        s.append("\nRenovações de plano: ").append(r.renovacoes);
        if (r.renovacoes > 0) s.append(" (").append(Regras.formatarValor(r.renovado)).append(")");
        s.append("\nAinda marcado: ").append(Regras.formatarValor(r.previsto));
        s.append("\nFaltas: ").append(r.faltas);
        if (r.aMarcar > 0) {
            s.append("\n\nJá passaram sem baixa: ").append(r.aMarcar)
                    .append(". Toque em Atendido na agenda para o valor entrar.");
        }
        if (r.semValor > 0) {
            s.append("\n\nRenovações sem valor: ").append(r.semValor)
                    .append(". Confira o valor do plano no cliente.");
        }
        if (r.renovacoes == 0) s.append("\n\nCada Renovou no cliente soma aqui.");
        ((TextView) findViewById(R.id.detalhes)).setText(s);
    }

    // ---------------- mensagens ----------------

    private void desenharMensagens() {
        clicar(findViewById(R.id.abaPendentes), new Runnable() {
            @Override
            public void run() {
                mostrandoFeitas = false;
                desenhar();
            }
        });
        clicar(findViewById(R.id.abaFeitas), new Runnable() {
            @Override
            public void run() {
                mostrandoFeitas = true;
                desenhar();
            }
        });
        List<Agendamento> pendentes = new ArrayList<Agendamento>();
        List<Agendamento> feitas = new ArrayList<Agendamento>();
        for (Agendamento a : Banco.todos(this)) {
            if (a.situacao <= Agendamento.AGUARDANDO) pendentes.add(a);
            else feitas.add(a);
        }
        Collections.sort(pendentes, new Comparator<Agendamento>() {
            @Override
            public int compare(Agendamento x, Agendamento y) {
                return Long.compare(x.quando, y.quando);
            }
        });
        Collections.sort(feitas, new Comparator<Agendamento>() {
            @Override
            public int compare(Agendamento x, Agendamento y) {
                return Long.compare(y.quando, x.quando);
            }
        });
        boolean temVencimento = false;
        for (Agendamento a : pendentes) {
            temVencimento |= a.situacao == Agendamento.PENDENTE && a.origem.startsWith("vence:");
        }
        View editarTodos = findViewById(R.id.editarAvisos);
        editarTodos.setVisibility(temVencimento && !mostrandoFeitas ? View.VISIBLE : View.GONE);
        clicar(editarTodos, new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(MainActivity.this, AvisosActivity.class));
            }
        });
        marcarAba((TextView) findViewById(R.id.abaPendentes), "Pendentes (" + pendentes.size() + ")", !mostrandoFeitas);
        marcarAba((TextView) findViewById(R.id.abaFeitas), "Feitas (" + feitas.size() + ")", mostrandoFeitas);

        LinearLayout lista = (LinearLayout) findViewById(R.id.lista);
        List<Agendamento> mostrar = mostrandoFeitas ? feitas : pendentes;
        for (Agendamento a : mostrar) {
            View item = getLayoutInflater().inflate(R.layout.item_mensagem, lista, false);
            preencher(item, a);
            lista.addView(item);
        }
        TextView vazio = (TextView) findViewById(R.id.vazio);
        vazio.setVisibility(mostrar.isEmpty() ? View.VISIBLE : View.GONE);
        vazio.setText(mostrandoFeitas ? "Nada enviado ainda."
                : "Nenhuma mensagem agendada.\nToque em \"Agendar mensagem\".");
    }

    private void preencher(View item, final Agendamento a) {
        ((TextView) item.findViewById(R.id.nome)).setText(a.nome);
        String[] repeticoes = {"", " · toda semana", " · todo mês", " · todo ano"};
        Date d = new Date(a.quando);
        ((TextView) item.findViewById(R.id.quando)).setText(DateFormat.format("dd/MM/yyyy", d) + " às "
                + DateFormat.format("HH:mm", d) + (a.repetir == Regras.TODO_MES && a.meses > 1
                        ? " · a cada " + a.meses + " meses" : repeticoes[Math.max(0, Math.min(3, a.repetir))])
                + " · " + WhatsApp.nome(a.pacote));
        ((TextView) item.findViewById(R.id.texto)).setText(a.mensagem);

        TextView situacao = (TextView) item.findViewById(R.id.situacao);
        Button acao = (Button) item.findViewById(R.id.acao);
        acao.setVisibility(View.VISIBLE);
        int cor = R.color.texto_suave;
        String s;
        switch (a.situacao) {
            case Agendamento.AGUARDANDO:
                s = "Na hora de enviar";
                cor = R.color.erro;
                acao.setText("Enviar agora");
                break;
            case Agendamento.ENVIADA:
                s = "Enviada";
                cor = R.color.ok;
                acao.setText("Excluir");
                break;
            case Agendamento.ABERTA:
                s = "Conversa aberta com o texto pronto";
                acao.setText("Abrir de novo");
                break;
            case Agendamento.FALHOU:
                s = a.detalhe;
                cor = R.color.erro;
                acao.setText("Abrir conversa");
                break;
            default:
                s = a.automatico ? "Vai enviar sozinho" : "Só vai lembrar";
                acao.setVisibility(View.GONE);
        }
        situacao.setText(s);
        situacao.setTextColor(getResources().getColor(cor));

        acao.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (a.situacao == Agendamento.ENVIADA) {
                    confirmarExclusao(a);
                } else {
                    startActivity(new Intent(MainActivity.this, DisparoActivity.class)
                            .putExtra(Agendador.EXTRA_ID, a.id));
                }
            }
        });
        item.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (a.situacao == Agendamento.ENVIADA) return;
                startActivity(new Intent(MainActivity.this, EditarActivity.class)
                        .putExtra(Agendador.EXTRA_ID, a.id));
            }
        });
        item.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                confirmarExclusao(a);
                return true;
            }
        });
    }

    private void confirmarExclusao(final Agendamento a) {
        new AlertDialog.Builder(this)
                .setMessage("Excluir a mensagem para " + a.nome + "?")
                .setPositiveButton("Excluir", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Agendador.desmarcar(MainActivity.this, a.id);
                        Avisos.apagar(MainActivity.this, a.id);
                        Banco.excluir(MainActivity.this, a.id);
                        desenhar();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void desenharAvisos() {
        LinearLayout avisos = (LinearLayout) findViewById(R.id.avisos);
        avisos.removeAllViews();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            aviso(avisos, "Sem notificações o app não consegue te avisar.", "Liberar notificações",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            abrir(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                        }
                    });
        }
        if (!Agendador.podeAlarmeExato(this)) {
            aviso(avisos, "Sem a permissão de alarmes o envio pode atrasar.", "Liberar alarmes",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            abrir(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:" + getPackageName())));
                        }
                    });
        }
        if (!acessibilidadeMarcada()) {
            aviso(avisos, "Envio automático desligado. Por enquanto o app só te lembra na hora.",
                    "Ligar envio automático", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            divulgar();
                        }
                    });
        }
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            aviso(avisos, "A economia de bateria pode atrasar ou travar o envio. Deixe o JA Agenda sem restrição.",
                    "Abrir ajustes de bateria", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:" + getPackageName())));
                        }
                    });
        }
    }

    private void aviso(LinearLayout pai, String texto, String botao, View.OnClickListener acao) {
        View v = getLayoutInflater().inflate(R.layout.item_aviso, pai, false);
        ((TextView) v.findViewById(R.id.avisoTexto)).setText(texto);
        Button b = (Button) v.findViewById(R.id.avisoBotao);
        b.setText(botao);
        b.setOnClickListener(acao);
        pai.addView(v);
    }

    /** Aviso claro e consentimento antes de abrir a Acessibilidade (exigência do Google Play). */
    private void divulgar() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.divulgacao_titulo)
                .setMessage(R.string.divulgacao)
                .setPositiveButton(R.string.concordo, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        abrir(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    }
                })
                .setNegativeButton(R.string.agora_nao, null)
                .show();
    }

    private void abrir(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Abra os ajustes do celular para mudar isso.", Toast.LENGTH_LONG).show();
        }
    }
}

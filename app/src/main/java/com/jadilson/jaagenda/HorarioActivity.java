package com.jadilson.jaagenda;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class HorarioActivity extends Activity {
    public static final String EXTRA_INICIO = "inicio";
    public static final String EXTRA_CLIENTE = "cliente";
    private static final int PEDIDO_CLIENTE = 20;

    static final int[] DURACOES = {15, 30, 45, 60, 90, 120, 180, 240};
    static final int[] LEMBRETES = {0, 60, 180, 1440, 2880};

    private Horario item;
    private final Calendar quando = Calendar.getInstance();
    private List<Cliente> clientes = new ArrayList<Cliente>();
    private String clienteEscolhido = "";

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        setContentView(R.layout.activity_horario);
        Telas.ajustar(this, findViewById(R.id.raiz), findViewById(R.id.conteudo), true);

        String id = getIntent().getStringExtra(Agendador.EXTRA_ID);
        item = id == null ? null : Negocio.horario(this, id);
        final boolean novo = item == null;
        if (novo) {
            item = new Horario();
            item.pacote = Negocio.pacotePadrao(this);
            item.lembreteMin = Negocio.lembretePadrao(this);
            long sugestao = getIntent().getLongExtra(EXTRA_INICIO, 0);
            if (sugestao > 0) {
                quando.setTimeInMillis(sugestao);
            } else {
                quando.add(Calendar.HOUR_OF_DAY, 1);
                quando.set(Calendar.MINUTE, 0);
            }
            String cliente = getIntent().getStringExtra(EXTRA_CLIENTE);
            clienteEscolhido = cliente == null ? "" : cliente;
        } else {
            quando.setTimeInMillis(item.inicio);
            clienteEscolhido = item.clienteId;
        }
        quando.set(Calendar.SECOND, 0);
        quando.set(Calendar.MILLISECOND, 0);
        ((TextView) findViewById(R.id.titulo)).setText(novo ? "Marcar horário" : "Editar horário");

        opcoes(R.id.duracao, new String[]{"15 min", "30 min", "45 min", "1 hora", "1h30", "2 horas",
                "3 horas", "4 horas"});
        opcoes(R.id.lembrete, new String[]{"Sem lembrete automático", "1 hora antes", "3 horas antes",
                "1 dia antes", "2 dias antes"});
        opcoes(R.id.situacao, new String[]{"Marcado", "Confirmou presença", "Atendido", "Faltou", "Cancelado"});
        findViewById(R.id.rotuloSituacao).setVisibility(novo ? View.GONE : View.VISIBLE);
        findViewById(R.id.situacao).setVisibility(novo ? View.GONE : View.VISIBLE);

        if (estado == null) {
            escolher(R.id.duracao, posicao(DURACOES, item.minutos, 3));
            escolher(R.id.lembrete, posicao(LEMBRETES, item.lembreteMin, 0));
            escolher(R.id.situacao, item.situacao);
            campo(R.id.servico).setText(item.servico);
            campo(R.id.valor).setText(item.valor == 0 ? ""
                    : Regras.formatarValor(item.valor).replace("R$ ", ""));
            ((RadioGroup) findViewById(R.id.app)).check(
                    WhatsApp.NORMAL.equals(item.pacote) ? R.id.appNormal : R.id.appBusiness);
        } else {
            quando.setTimeInMillis(estado.getLong("quando"));
            clienteEscolhido = estado.getString("cliente", "");
        }
        listarClientes();
        mostrarData();

        findViewById(R.id.novoCliente).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                guardarEscolha();
                startActivityForResult(new Intent(HorarioActivity.this, ClienteActivity.class), PEDIDO_CLIENTE);
            }
        });
        findViewById(R.id.data).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new DatePickerDialog(HorarioActivity.this, new DatePickerDialog.OnDateSetListener() {
                    @Override
                    public void onDateSet(DatePicker p, int ano, int mes, int dia) {
                        quando.set(ano, mes, dia);
                        mostrarData();
                    }
                }, quando.get(Calendar.YEAR), quando.get(Calendar.MONTH), quando.get(Calendar.DAY_OF_MONTH)).show();
            }
        });
        findViewById(R.id.hora).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new TimePickerDialog(HorarioActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker p, int h, int m) {
                        quando.set(Calendar.HOUR_OF_DAY, h);
                        quando.set(Calendar.MINUTE, m);
                        mostrarData();
                    }
                }, quando.get(Calendar.HOUR_OF_DAY), quando.get(Calendar.MINUTE), true).show();
            }
        });
        findViewById(R.id.salvar).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                salvar();
            }
        });
        Button excluir = (Button) findViewById(R.id.excluir);
        excluir.setVisibility(novo ? View.GONE : View.VISIBLE);
        excluir.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(HorarioActivity.this)
                        .setMessage("Excluir este horário?")
                        .setPositiveButton("Excluir", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                Negocio.excluirHorario(HorarioActivity.this, item.id);
                                finish();
                            }
                        })
                        .setNegativeButton("Cancelar", null)
                        .show();
            }
        });
    }

    private void opcoes(int id, String[] itens) {
        ArrayAdapter<String> a = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, itens);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        ((Spinner) findViewById(id)).setAdapter(a);
    }

    private void escolher(int id, int posicao) {
        ((Spinner) findViewById(id)).setSelection(posicao);
    }

    private int escolhido(int id) {
        return ((Spinner) findViewById(id)).getSelectedItemPosition();
    }

    private static int posicao(int[] valores, int v, int padrao) {
        for (int i = 0; i < valores.length; i++) if (valores[i] == v) return i;
        return padrao;
    }

    private EditText campo(int id) {
        return (EditText) findViewById(id);
    }

    private void listarClientes() {
        clientes = Negocio.clientes(this);
        String[] nomes = new String[clientes.size() + 1];
        nomes[0] = "Escolha o cliente";
        int marcado = 0;
        for (int i = 0; i < clientes.size(); i++) {
            nomes[i + 1] = clientes.get(i).nome;
            if (clientes.get(i).id.equals(clienteEscolhido)) marcado = i + 1;
        }
        opcoes(R.id.cliente, nomes);
        escolher(R.id.cliente, marcado);
    }

    private void guardarEscolha() {
        int i = escolhido(R.id.cliente);
        if (i > 0 && i <= clientes.size()) clienteEscolhido = clientes.get(i - 1).id;
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        guardarEscolha();
        estado.putLong("quando", quando.getTimeInMillis());
        estado.putString("cliente", clienteEscolhido);
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != PEDIDO_CLIENTE || resultado != RESULT_OK || dados == null) return;
        clienteEscolhido = dados.getStringExtra(Agendador.EXTRA_ID);
        listarClientes();
    }

    private void mostrarData() {
        ((Button) findViewById(R.id.data)).setText(DateFormat.format("dd/MM/yyyy", quando));
        ((Button) findViewById(R.id.hora)).setText(DateFormat.format("HH:mm", quando));
    }

    private void salvar() {
        int i = escolhido(R.id.cliente);
        Cliente cliente = i > 0 && i <= clientes.size() ? clientes.get(i - 1) : null;
        // Horário antigo de cliente já excluído continua editável.
        boolean clienteSaiu = item.id != null && Negocio.cliente(this, item.clienteId) == null;
        if (cliente == null && !clienteSaiu) {
            aviso("Escolha o cliente.");
            return;
        }
        long valor = Regras.lerValor(campo(R.id.valor).getText().toString());
        if (valor < 0) {
            aviso("Confira o valor. Ex.: 50,00");
            return;
        }
        Horario h = new Horario();
        h.id = item.id;
        h.clienteId = cliente != null ? cliente.id : item.clienteId;
        h.nome = cliente != null ? cliente.nome : item.nome;
        h.telefone = cliente != null ? cliente.telefone : item.telefone;
        h.inicio = quando.getTimeInMillis();
        h.minutos = DURACOES[escolhido(R.id.duracao)];
        h.servico = campo(R.id.servico).getText().toString().trim();
        h.valor = valor;
        h.situacao = escolhido(R.id.situacao);
        h.lembreteMin = LEMBRETES[escolhido(R.id.lembrete)];
        h.pacote = ((RadioGroup) findViewById(R.id.app)).getCheckedRadioButtonId() == R.id.appNormal
                ? WhatsApp.NORMAL : WhatsApp.BUSINESS;

        Horario outro = Negocio.salvarHorario(this, h);
        if (outro != null) {
            new AlertDialog.Builder(this)
                    .setTitle("Horário ocupado")
                    .setMessage(outro.nome + " está das " + DateFormat.format("HH:mm", outro.inicio) + " às "
                            + DateFormat.format("HH:mm", outro.fim()) + ". Escolha outro horário.")
                    .setPositiveButton("Entendi", null)
                    .show();
            return;
        }
        Negocio.lembrarPacote(this, h.pacote);
        Negocio.lembrarLembrete(this, h.lembreteMin);
        long agora = System.currentTimeMillis();
        boolean curto = h.lembreteMin > 0 && h.inicio > agora && h.inicio - h.lembreteMin * 60000L <= agora
                && !Negocio.temLembrete(this, h.id);
        aviso(curto ? "Salvo. Falta pouco tempo para o lembrete automático: use o botão Lembrete na agenda."
                : "Horário salvo.");
        finish();
    }

    private void aviso(String texto) {
        Toast.makeText(this, texto, Toast.LENGTH_LONG).show();
    }
}

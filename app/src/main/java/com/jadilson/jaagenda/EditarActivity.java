package com.jadilson.jaagenda;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import java.util.Calendar;

public class EditarActivity extends Activity {
    private static final int PEDIDO_CONTATO = 10;

    private Agendamento item;
    private final Calendar quando = Calendar.getInstance();
    private boolean mudouData;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        setContentView(R.layout.activity_editar);
        Telas.ajustar(this, findViewById(R.id.raiz), findViewById(R.id.conteudo), true);

        String id = getIntent().getStringExtra(Agendador.EXTRA_ID);
        item = id == null ? null : Banco.buscar(this, id);
        final boolean nova = item == null;
        if (nova) {
            item = new Agendamento();
            item.pacote = Negocio.pacotePadrao(this);
            quando.add(Calendar.MINUTE, 10);
            mudouData = true;
        } else {
            quando.setTimeInMillis(item.quando);
        }
        quando.set(Calendar.SECOND, 0);
        quando.set(Calendar.MILLISECOND, 0);

        ((TextView) findViewById(R.id.titulo)).setText(nova ? "Nova mensagem" : "Editar mensagem");

        Spinner repetir = (Spinner) findViewById(R.id.repetir);
        ArrayAdapter<String> opcoes = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item,
                new String[]{"Não repetir", "Toda semana", "Todo mês", "Todo ano (aniversário)"});
        opcoes.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        repetir.setAdapter(opcoes);

        Switch automatico = (Switch) findViewById(R.id.automatico);
        automatico.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean marcado) {
                explicar(marcado);
            }
        });

        // Numa rotação de tela o Android restaura o que foi digitado.
        if (estado == null) {
            ((EditText) findViewById(R.id.nome)).setText(item.nome);
            ((EditText) findViewById(R.id.telefone)).setText(item.telefone.isEmpty() ? "" : "+" + item.telefone);
            ((EditText) findViewById(R.id.mensagem)).setText(item.mensagem);
            ((RadioGroup) findViewById(R.id.app)).check(
                    WhatsApp.NORMAL.equals(item.pacote) ? R.id.appNormal : R.id.appBusiness);
            repetir.setSelection(item.repetir);
            automatico.setChecked(item.automatico);
        } else {
            quando.setTimeInMillis(estado.getLong("quando"));
            mudouData = estado.getBoolean("mudouData");
        }
        explicar(automatico.isChecked());
        mostrarData();

        findViewById(R.id.contato).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_PICK,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI), PEDIDO_CONTATO);
                } catch (ActivityNotFoundException e) {
                    aviso("Não achei o app de contatos. Digite o número.");
                }
            }
        });
        findViewById(R.id.data).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new DatePickerDialog(EditarActivity.this, new DatePickerDialog.OnDateSetListener() {
                    @Override
                    public void onDateSet(DatePicker p, int ano, int mes, int dia) {
                        quando.set(ano, mes, dia);
                        mudouData = true;
                        mostrarData();
                    }
                }, quando.get(Calendar.YEAR), quando.get(Calendar.MONTH), quando.get(Calendar.DAY_OF_MONTH)).show();
            }
        });
        findViewById(R.id.hora).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new TimePickerDialog(EditarActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker p, int h, int m) {
                        quando.set(Calendar.HOUR_OF_DAY, h);
                        quando.set(Calendar.MINUTE, m);
                        mudouData = true;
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
        excluir.setVisibility(nova ? View.GONE : View.VISIBLE);
        excluir.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(EditarActivity.this)
                        .setMessage("Excluir esta mensagem?")
                        .setPositiveButton("Excluir", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                Agendador.desmarcar(EditarActivity.this, item.id);
                                Avisos.apagar(EditarActivity.this, item.id);
                                Banco.excluir(EditarActivity.this, item.id);
                                finish();
                            }
                        })
                        .setNegativeButton("Cancelar", null)
                        .show();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putLong("quando", quando.getTimeInMillis());
        estado.putBoolean("mudouData", mudouData);
    }

    private void explicar(boolean automatico) {
        ((TextView) findViewById(R.id.explica)).setText(automatico
                ? "Precisa do envio automático ligado. Na hora, o celular tem que estar desbloqueado ou sem senha; bloqueado com senha, você recebe um aviso para tocar."
                : "Na hora você recebe um aviso. Ao tocar, a conversa abre com o texto pronto e você envia.");
    }

    private void mostrarData() {
        ((Button) findViewById(R.id.data)).setText(DateFormat.format("dd/MM/yyyy", quando));
        ((Button) findViewById(R.id.hora)).setText(DateFormat.format("HH:mm", quando));
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != PEDIDO_CONTATO || resultado != RESULT_OK || dados == null) return;
        Uri uri = dados.getData();
        if (uri == null) return;
        Cursor c = getContentResolver().query(uri, new String[]{
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER}, null, null, null);
        if (c == null) return;
        try {
            if (c.moveToFirst()) {
                ((EditText) findViewById(R.id.nome)).setText(c.getString(0));
                ((EditText) findViewById(R.id.telefone)).setText(c.getString(1));
            }
        } finally {
            c.close();
        }
    }

    private void salvar() {
        String nome = ((EditText) findViewById(R.id.nome)).getText().toString().trim();
        String telefone = Regras.normalizarTelefone(
                ((EditText) findViewById(R.id.telefone)).getText().toString());
        String mensagem = ((EditText) findViewById(R.id.mensagem)).getText().toString().trim();
        if (telefone == null) {
            aviso("Confira o telefone: DDD + número.");
            return;
        }
        if (mensagem.isEmpty()) {
            aviso("Escreva a mensagem.");
            return;
        }
        long t = quando.getTimeInMillis();
        boolean jaPassou = t <= System.currentTimeMillis();
        // Numa repetida, mexer só no texto não muda a data.
        boolean precisaDataFutura = mudouData || item.situacao != Agendamento.PENDENTE;
        if (jaPassou && precisaDataFutura) {
            aviso("Escolha uma data e hora no futuro.");
            return;
        }
        item.nome = nome.isEmpty() ? "+" + telefone : nome;
        item.telefone = telefone;
        item.mensagem = mensagem;
        item.pacote = ((RadioGroup) findViewById(R.id.app)).getCheckedRadioButtonId() == R.id.appNormal
                ? WhatsApp.NORMAL : WhatsApp.BUSINESS;
        int repetir = ((Spinner) findViewById(R.id.repetir)).getSelectedItemPosition();
        if (mudouData || repetir != item.repetir) item.base = t;
        item.repetir = repetir;
        item.quando = t;
        item.automatico = ((Switch) findViewById(R.id.automatico)).isChecked();
        item.situacao = Agendamento.PENDENTE;
        item.detalhe = "";
        Negocio.lembrarPacote(this, item.pacote);
        Banco.salvar(this, item);
        Avisos.apagar(this, item.id);
        Agendador.marcar(this, item);
        aviso("Agendada.");
        finish();
    }

    private void aviso(String texto) {
        Toast.makeText(this, texto, Toast.LENGTH_SHORT).show();
    }
}

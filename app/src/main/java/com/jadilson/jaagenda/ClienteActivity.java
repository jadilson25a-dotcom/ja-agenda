package com.jadilson.jaagenda;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

public class ClienteActivity extends Activity {
    private static final int PEDIDO_CONTATO = 10;
    private static final String[] MESES = {"Mês", "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
            "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"};

    private Cliente item;
    private int hora, minuto;  // horário do parabéns

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        setContentView(R.layout.activity_cliente);
        Telas.ajustar(this, findViewById(R.id.raiz), findViewById(R.id.conteudo), true);

        String id = getIntent().getStringExtra(Agendador.EXTRA_ID);
        item = id == null ? null : Negocio.cliente(this, id);
        final boolean novo = item == null;
        if (novo) {
            item = new Cliente();
            item.pacote = Negocio.pacotePadrao(this);
        }
        ((TextView) findViewById(R.id.titulo)).setText(novo ? "Novo cliente" : "Cliente");

        // A posição escolhida já é o número: 0 = não informado.
        String[] dias = new String[32];
        dias[0] = "Dia";
        for (int d = 1; d <= 31; d++) dias[d] = String.valueOf(d);
        lista(R.id.aniversarioDia, dias);
        lista(R.id.aniversarioMes, MESES);

        hora = estado == null ? item.horaParabens : estado.getInt("hora", item.horaParabens);
        minuto = estado == null ? item.minutoParabens : estado.getInt("minuto", item.minutoParabens);
        mostrarHora();
        findViewById(R.id.horaParabens).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new TimePickerDialog(ClienteActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker p, int h, int m) {
                        hora = h;
                        minuto = m;
                        mostrarHora();
                    }
                }, hora, minuto, true).show();
            }
        });

        if (estado == null) {
            campo(R.id.nome).setText(item.nome);
            campo(R.id.telefone).setText(item.telefone.isEmpty() ? "" : "+" + item.telefone);
            escolha(R.id.aniversarioDia).setSelection(item.dia);
            escolha(R.id.aniversarioMes).setSelection(item.mes);
            campo(R.id.obs).setText(item.obs);
            campo(R.id.textoParabens).setText(item.textoParabens);
            ((Switch) findViewById(R.id.parabens)).setChecked(item.parabens);
            ((RadioGroup) findViewById(R.id.app)).check(
                    WhatsApp.NORMAL.equals(item.pacote) ? R.id.appNormal : R.id.appBusiness);
        }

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
                new AlertDialog.Builder(ClienteActivity.this)
                        .setMessage("Excluir " + item.nome + ", os horários futuros e os parabéns automáticos?")
                        .setPositiveButton("Excluir", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                Negocio.excluirCliente(ClienteActivity.this, item.id);
                                finish();
                            }
                        })
                        .setNegativeButton("Cancelar", null)
                        .show();
            }
        });
    }

    private Spinner escolha(int id) {
        return (Spinner) findViewById(id);
    }

    private void lista(int id, String[] itens) {
        ArrayAdapter<String> opcoes = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, itens);
        opcoes.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        escolha(id).setAdapter(opcoes);
    }

    private void mostrarHora() {
        ((Button) findViewById(R.id.horaParabens))
                .setText(String.format("Horário do parabéns: %02d:%02d", hora, minuto));
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putInt("hora", hora);
        estado.putInt("minuto", minuto);
    }

    private EditText campo(int id) {
        return (EditText) findViewById(id);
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
                campo(R.id.nome).setText(c.getString(0));
                campo(R.id.telefone).setText(c.getString(1));
            }
        } finally {
            c.close();
        }
    }

    private void salvar() {
        String nome = campo(R.id.nome).getText().toString().trim();
        String telefone = Regras.normalizarTelefone(campo(R.id.telefone).getText().toString());
        int dia = escolha(R.id.aniversarioDia).getSelectedItemPosition();
        int mes = escolha(R.id.aniversarioMes).getSelectedItemPosition();
        boolean parabens = ((Switch) findViewById(R.id.parabens)).isChecked();
        if (nome.isEmpty()) {
            aviso("Escreva o nome.");
            return;
        }
        if (telefone == null) {
            aviso("Confira o telefone: DDD + número.");
            return;
        }
        if ((dia == 0) != (mes == 0)) {
            aviso("Escolha o dia e o mês do aniversário.");
            return;
        }
        int[] data = dia == 0 ? new int[]{0, 0} : Regras.lerAniversario(dia + "/" + mes);
        if (data == null) {
            aviso(MESES[mes] + " não tem dia " + dia + ".");
            return;
        }
        if (parabens && data[0] == 0) {
            aviso("Para mandar parabéns, preencha o aniversário.");
            return;
        }
        item.nome = nome;
        item.telefone = telefone;
        item.dia = data[0];
        item.mes = data[1];
        item.obs = campo(R.id.obs).getText().toString().trim();
        item.parabens = parabens;
        item.horaParabens = hora;
        item.minutoParabens = minuto;
        item.textoParabens = campo(R.id.textoParabens).getText().toString().trim();
        item.pacote = ((RadioGroup) findViewById(R.id.app)).getCheckedRadioButtonId() == R.id.appNormal
                ? WhatsApp.NORMAL : WhatsApp.BUSINESS;
        Negocio.lembrarPacote(this, item.pacote);
        Negocio.salvarCliente(this, item);
        setResult(RESULT_OK, new Intent().putExtra(Agendador.EXTRA_ID, item.id));
        aviso("Cliente salvo.");
        finish();
    }

    private void aviso(String texto) {
        Toast.makeText(this, texto, Toast.LENGTH_SHORT).show();
    }
}

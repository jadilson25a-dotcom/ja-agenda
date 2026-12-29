package com.jadilson.jaagenda;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import java.util.Locale;

/** Troca o texto e o horário de todos os avisos de vencimento de uma vez. */
public class AvisosActivity extends Activity {
    private int hora, minuto;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        setContentView(R.layout.activity_avisos);
        Telas.ajustar(this, findViewById(R.id.raiz), findViewById(R.id.conteudo), true);
        hora = estado == null ? Negocio.horaAviso(this) : estado.getInt("hora");
        minuto = estado == null ? Negocio.minutoAviso(this) : estado.getInt("minuto");
        if (estado == null) {
            modelo().setText(Negocio.modeloVencimento(this));
            pix().setText(Negocio.chavePix(this));
        }
        findViewById(R.id.hora).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new TimePickerDialog(AvisosActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker p, int h, int m) {
                        hora = h;
                        minuto = m;
                        mostrar();
                    }
                }, hora, minuto, true).show();
            }
        });
        TextWatcher aoDigitar = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                mostrar();
            }
        };
        modelo().addTextChangedListener(aoDigitar);
        pix().addTextChangedListener(aoDigitar);
        findViewById(R.id.mudar).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmar();
            }
        });
        mostrar();
    }

    @Override
    protected void onRestoreInstanceState(Bundle estado) {
        super.onRestoreInstanceState(estado);
        mostrar();
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putInt("hora", hora);
        estado.putInt("minuto", minuto);
    }

    private EditText modelo() {
        return (EditText) findViewById(R.id.modelo);
    }

    private EditText pix() {
        return (EditText) findViewById(R.id.pix);
    }

    private String texto() {
        return modelo().getText().toString().trim();
    }

    private String chave() {
        return pix().getText().toString().trim();
    }

    private Negocio.Mudanca planejar() {
        return Negocio.planejarMudanca(this, texto(), chave(), hora, minuto, System.currentTimeMillis());
    }

    private void mostrar() {
        ((Button) findViewById(R.id.hora)).setText(String.format(Locale.US, "%02d:%02d", hora, minuto));
        TextView previa = (TextView) findViewById(R.id.previa);
        Button mudar = (Button) findViewById(R.id.mudar);
        mudar.setVisibility(View.GONE);
        if (texto().isEmpty()) {
            previa.setText("Escreva a mensagem.");
            return;
        }
        if (texto().contains("{pix}") && chave().isEmpty()) {
            previa.setText("Preencha a chave Pix.");
            return;
        }
        Negocio.Mudanca m = planejar();
        if (m.avisos.isEmpty()) {
            previa.setText("Não há aviso de vencimento pendente.");
            return;
        }
        Agendamento a = m.avisos.get(0);
        StringBuilder s = new StringBuilder();
        if (m.textoProprio > 0) {
            s.append(m.textoProprio == 1 ? "1 aviso foi escrito na mão: o texto dele fica, só o horário muda.\n\n"
                    : m.textoProprio + " avisos foram escritos na mão: o texto deles fica, só o horário muda.\n\n");
        }
        s.append("Se o horário de hoje já passou, o aviso sai no dia seguinte.\n\nO primeiro, para ")
                .append(a.nome).append(" em ").append(DateFormat.format("dd/MM 'às' HH:mm", a.quando))
                .append(":\n").append(a.mensagem);
        previa.setText(s);
        mudar.setText(m.avisos.size() == 1 ? "Mudar 1 aviso" : "Mudar " + m.avisos.size() + " avisos");
        mudar.setVisibility(View.VISIBLE);
    }

    private void confirmar() {
        final int quantos = planejar().avisos.size();
        new AlertDialog.Builder(this)
                .setMessage("Mudar o texto e o horário de " + quantos + (quantos == 1 ? " aviso?" : " avisos?"))
                .setPositiveButton("Mudar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Negocio.mudarAvisos(AvisosActivity.this, texto(), chave(), hora, minuto,
                                System.currentTimeMillis());
                        Toast.makeText(AvisosActivity.this, "Avisos atualizados.", Toast.LENGTH_LONG).show();
                        finish();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }
}

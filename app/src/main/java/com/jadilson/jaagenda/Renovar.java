package com.jadilson.jaagenda;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.view.View;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

/** A janelinha do botão "Renovou": 1, 3 ou 6 meses (ou outra data) e o valor do plano. */
final class Renovar {
    private Renovar() {}

    static AlertDialog mostrar(final Activity tela, final Cliente x, final Runnable depois) {
        final org.json.JSONObject hoje = Negocio.pagamentoDeHoje(tela, x.id, System.currentTimeMillis());
        if (hoje == null) return escolher(tela, x, Negocio.SOMAR_SE_AVANCA, depois);
        // Segundo toque no mesmo dia: pergunta, para não contar o mesmo dinheiro duas vezes.
        AlertDialog pergunta = new AlertDialog.Builder(tela)
                .setTitle(x.nome + " já renovou hoje")
                .setMessage("Anotei " + Regras.formatarValor(hoje.optLong("centavos"))
                        + " hoje. Quer corrigir esse ou é outro pagamento?")
                .setPositiveButton("Corrigir", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Cliente antes = x;
                        if (Lista.lerData(hoje.optString("de")) != null) {
                            try {
                                antes = Cliente.deJson(x.paraJson());
                                antes.vencimento = hoje.optString("de");
                            } catch (org.json.JSONException e) {
                                antes = x;
                            }
                        }
                        escolher(tela, antes, Negocio.CORRIGIR_HOJE, depois);
                    }
                })
                .setNeutralButton("Outro", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        escolher(tela, x, Negocio.SOMAR, depois);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .create();
        pergunta.show();
        return pergunta;
    }

    private static AlertDialog escolher(final Activity tela, final Cliente x, final int modo, final Runnable depois) {
        final View v = tela.getLayoutInflater().inflate(R.layout.dialog_renovar, null);
        final RadioGroup planos = (RadioGroup) v.findViewById(R.id.planos);
        final int[] ids = {R.id.plano1, R.id.plano3, R.id.plano6};
        final int[] meses = {1, 3, 6};
        final long agora = System.currentTimeMillis();
        for (int i = 0; i < ids.length; i++) {
            ((RadioButton) v.findViewById(ids[i])).setText(meses[i] + (meses[i] == 1 ? " mês" : " meses")
                    + ": vence " + Lista.dataBr(Negocio.novoVencimento(x, meses[i], agora)));
        }
        planos.check(x.plano >= 6 ? R.id.plano6 : x.plano >= 3 ? R.id.plano3 : R.id.plano1);
        final EditText valor = (EditText) v.findViewById(R.id.valor);
        valor.setText(x.valorPlano.startsWith("R$ ") ? x.valorPlano.substring(3) : x.valorPlano);

        final int[][] outra = {null};
        v.findViewById(R.id.planoData).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View b) {
                int[] d = outra[0] != null ? outra[0] : Negocio.novoVencimento(x, x.plano, agora);
                new DatePickerDialog(tela, new DatePickerDialog.OnDateSetListener() {
                    @Override
                    public void onDateSet(DatePicker p, int ano, int mes, int dia) {
                        outra[0] = new int[]{ano, mes + 1, dia};
                        ((RadioButton) v.findViewById(R.id.planoData)).setText("Outra data: " + Lista.dataBr(outra[0]));
                    }
                }, d[0], d[1] - 1, d[2]).show();
            }
        });

        final AlertDialog janela = new AlertDialog.Builder(tela)
                .setTitle(x.nome + " renovou")
                .setView(v)
                .setPositiveButton("Salvar", null)
                .setNegativeButton("Cancelar", null)
                .create();
        janela.show();
        // Só fecha quando der certo.
        janela.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View b) {
                int plano = x.plano;
                int[] data = null;
                for (int i = 0; i < ids.length; i++) {
                    if (planos.getCheckedRadioButtonId() == ids[i]) {
                        plano = meses[i];
                        data = Negocio.novoVencimento(x, plano, System.currentTimeMillis());
                    }
                }
                if (data == null) data = outra[0];
                if (data == null) {
                    Toast.makeText(tela, "Escolha a data.", Toast.LENGTH_SHORT).show();
                    return;
                }
                String erro = Negocio.renovar(tela, x.id, plano, data, valor.getText().toString(),
                        System.currentTimeMillis(), modo);
                if (erro != null) {
                    Toast.makeText(tela, erro, Toast.LENGTH_LONG).show();
                    return;
                }
                int[] antes = Lista.lerData(x.vencimento);
                String resumo = modo == Negocio.CORRIGIR_HOJE ? "Corrigi o pagamento de hoje."
                        : modo == Negocio.SOMAR || antes == null
                        || Lista.chaveData(data).compareTo(Lista.chaveData(antes)) > 0
                        ? "Somei no Resumo." : "Nada somado no Resumo.";
                Toast.makeText(tela, "Vence " + Lista.dataBr(data) + ". " + resumo, Toast.LENGTH_LONG).show();
                janela.dismiss();
                depois.run();
            }
        });
        return janela;
    }
}
